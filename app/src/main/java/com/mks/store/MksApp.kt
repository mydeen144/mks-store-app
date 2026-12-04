package com.mks.store

import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map

import kotlinx.coroutines.flow.distinctUntilChanged

import android.app.Application
import com.mks.store.data.AppDatabase
import com.mks.store.data.Repo
import com.mks.store.security.Secure

const val CRASH_FILE = "last_crash.txt"

class MksApp : Application() {
    lateinit var db: AppDatabase
        private set

    /**
     * One live list of items for the whole app (cache): every screen reads this instead of
     * running its own query. Stays warm for 30 s after the last screen stops using it.
     */
    /** All extra units, grouped by item (small table, kept warm like [products]). */
    val units: kotlinx.coroutines.flow.StateFlow<Map<Long, List<com.mks.store.data.ProductUnit>>> by lazy {
        db.dao().observeUnits().map { l -> l.groupBy { it.productId } }
            .stateIn(appScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(30_000), emptyMap())
    }

    val products: kotlinx.coroutines.flow.StateFlow<List<com.mks.store.data.Product>> by lazy {
        db.dao().observeProducts()
            .distinctUntilChanged()
            .stateIn(appScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(30_000), emptyList())
    }
    lateinit var repo: Repo
        private set
    lateinit var secure: Secure
        private set
    /** For work that should finish even if the screen is closed (daily export). */
    val appScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // If the app ever closes by itself, keep the reason so it can be sent and fixed.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            try {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                val info = packageManager.getPackageInfo(packageName, 0)
                java.io.File(filesDir, CRASH_FILE).writeText(
                    "MKS Store build ${info.versionName} · Android ${android.os.Build.VERSION.RELEASE} · ${android.os.Build.MODEL}\n" +
                        java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.ENGLISH).format(java.util.Date()) + "\n\n" + sw.toString().take(6000)
                )
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, e)
        }
        db = AppDatabase.build(this)
        repo = Repo(db, this)
        // Day In / Day Out / leave changed: move the next reminder alarm to match
        db.invalidationTracker.addObserver(object : androidx.room.InvalidationTracker.Observer("day_close") {
            override fun onInvalidated(tables: Set<String>) { com.mks.store.work.Reminders.schedule(this@MksApp) }
        })
        secure = Secure(this)
    }
}

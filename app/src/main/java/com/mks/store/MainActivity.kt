package com.mks.store

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mks.store.ui.AppRoot

class MainActivity : ComponentActivity() {

    private var locked by mutableStateOf(true)
    /** "dayin" / "dayout" when opened from a reminder */
    private var openTarget by mutableStateOf<String?>(null)
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as MksApp
        // PIN is optional: no PIN set = the app opens straight away
        locked = app.secure.hasPin()
        openTarget = intent?.getStringExtra(com.mks.store.work.Reminders.EXTRA_OPEN)
        com.mks.store.work.Reminders.schedule(this)
        setContent {
            AppRoot(app = app, locked = locked, onUnlock = { locked = false }, openTarget = openTarget, onOpened = { openTarget = null })
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(com.mks.store.work.Reminders.EXTRA_OPEN)?.let { openTarget = it }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // Lock again if the app was in the background for more than 2 minutes.
        val app = application as MksApp
        if (app.secure.hasPin() && stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt > 120_000) locked = true
    }
}

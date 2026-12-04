package com.mks.store.work

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.mks.store.MainActivity
import com.mks.store.MksApp
import com.mks.store.R
import com.mks.store.domain.Days
import com.mks.store.domain.Festivals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Day In from 6:00 and Day Out from 22:30, again every 30 minutes until done, stopping at midnight.
 * Nothing on a leave day. A festival note once in the morning. Works offline (AlarmManager).
 */
object Reminders {
    const val CHANNEL = "mks_day"
    const val EXTRA_OPEN = "open"
    const val OPEN_DAY_IN = "dayin"
    const val OPEN_DAY_OUT = "dayout"
    private const val ID_DAY_IN = 601
    private const val ID_DAY_OUT = 602
    private const val ID_FEST = 603
    private const val ID_LOW = 604

    /** "சர்க்கரை, பருப்பு 20%-க்கு கீழ வந்துடுச்சு" */
    fun lowStock(ctx: Context, names: List<String>, pct: Int, ta: Boolean) {
        if (names.isEmpty()) return
        val list = names.take(5).joinToString(", ") + if (names.size > 5) " +${names.size - 5}" else ""
        notify(
            ctx, ID_LOW,
            if (ta) "Stock குறைவு ($pct%-க்கு கீழ)" else "Low stock (below $pct%)",
            if (ta) "$list — வாங்க list-ல சேர்ந்திருக்கு." else "$list — added to the buy list.",
            OPEN_DAY_IN
        )
    }

    private const val DAY_IN_MIN = 6 * 60
    private const val DAY_OUT_MIN = 22 * 60 + 30

    /**
     * Sets only the next alarm that can matter (saves battery):
     * 6:00 → every 30 min only while Day In is missing → 22:30 and every 30 min only while the day is open
     * → 23:25 night save if not done → 6:00 next morning. Leave days and test mode: next morning only / nothing.
     */
    fun schedule(ctx: Context) {
        val app = ctx.applicationContext as? MksApp ?: return
        app.appScope.launch { runCatching { scheduleNow(ctx) } }
    }

    suspend fun scheduleNow(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (com.mks.store.TestMode.on(ctx)) { am.cancel(pi); return }
        val dao = (ctx.applicationContext as MksApp).db.dao()
        val (today, _) = Days.today()
        val row = dao.dayClose(today)
        val exported = dao.setting("export_day") == today.toString()
        val now = Calendar.getInstance()
        val mins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val nextSlot = (mins / 30 + 1) * 30
        val save = 23 * 60 + 25
        val last = 23 * 60 + 30

        val target: Int? = when {
            mins < DAY_IN_MIN -> DAY_IN_MIN
            row?.leave == true -> null
            row == null -> nextSlot.takeIf { it <= last }
            row.closedAt == null -> if (mins < DAY_OUT_MIN) DAY_OUT_MIN else nextSlot.takeIf { it <= last }
            else -> null
        }.let { t -> if (!exported && row?.leave != true && mins < save && (t == null || t > save)) save else t }

        val next = now.clone() as Calendar
        next.set(Calendar.SECOND, 0); next.set(Calendar.MILLISECOND, 0)
        if (target == null) {
            next.add(Calendar.DAY_OF_YEAR, 1); next.set(Calendar.HOUR_OF_DAY, 6); next.set(Calendar.MINUTE, 0)
        } else {
            next.set(Calendar.HOUR_OF_DAY, target / 60); next.set(Calendar.MINUTE, target % 60)
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
    }

    fun clear(ctx: Context, which: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.cancel(if (which == OPEN_DAY_IN) ID_DAY_IN else ID_DAY_OUT)
    }

    private fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Day In / Day Out", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    private fun notify(ctx: Context, id: Int, title: String, text: String, open: String) {
        channel(ctx)
        val tap = PendingIntent.getActivity(
            ctx, id, Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OPEN, open)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build()
        try { ctx.getSystemService(NotificationManager::class.java)?.notify(id, n) } catch (_: SecurityException) { }
    }

    /** Runs on each alarm: decides what (if anything) to show, then sets the next alarm. */
    suspend fun check(ctx: Context) {
        if (com.mks.store.TestMode.on(ctx)) return
        val app = ctx.applicationContext as MksApp
        val dao = app.db.dao()
        val ta = dao.setting("lang") != "en"
        fun t(a: String, b: String) = if (ta) a else b
        val (today, tomorrow) = Days.today()
        val now = Calendar.getInstance()
        val mins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val row = dao.dayClose(today)
        if (row?.leave == true) return

        // Morning: festival, low stock and Day In go out as ONE notification
        val morning = ArrayList<String>()
        if (mins >= DAY_IN_MIN && dao.setting("fest_note") != today.toString()) {
            val soon = Festivals.between(today, Days.addDays(tomorrow, 1)) +
                dao.specialDays(today, Days.addDays(tomorrow, 1)).map { Festivals.Special(it.day, it.title, it.title, it.items, it.items) }
            val f = soon.firstOrNull()
            if (f != null) {
                val whenTxt = if (f.day == today) t("இன்று", "Today") else t("நாளை", "Tomorrow")
                morning += "🎉 $whenTxt ${if (ta) f.ta else f.en}: " + t("அதிகம் போகும்: ", "sells more: ") + (if (ta) f.itemsTa else f.itemsEn)
            }
            dao.putSetting(com.mks.store.data.Setting("fest_note", today.toString()))
            // morning: what is low
            val pct = dao.setting("low_pct")?.toIntOrNull() ?: com.mks.store.domain.StockLevel.DEFAULT_PCT
            val low = dao.products().filter { com.mks.store.domain.StockLevel.isLow(it.currentStock, it.minStock, it.fullStock, pct) }
            val names = low.map { if (ta) it.nameTa.ifBlank { it.nameEn } else it.nameEn.ifBlank { it.nameTa } }
            // expiry: expired or within 3 days
            val todayStart = today
            val exp = dao.products().filter { it.expiryDay > 0 && it.currentStock > 0 && it.expiryDay <= Days.addDays(todayStart, 3) }
            if (exp.isNotEmpty()) morning += "⏰ " + t("காலாவதி: ", "Expiry: ") + exp.take(5).joinToString(", ") { if (ta) it.nameTa.ifBlank { it.nameEn } else it.nameEn.ifBlank { it.nameTa } }
            if (names.isNotEmpty()) morning += "📦 " + t("Stock குறைவு: ", "Low stock: ") + names.take(5).joinToString(", ") + if (names.size > 5) " +${names.size - 5}" else ""
            if (row != null && morning.isNotEmpty()) notify(ctx, ID_FEST, t("இன்றைய குறிப்பு", "Today's note"), morning.joinToString("\n"), OPEN_DAY_IN)
        }

        // A Drive copy that waited for WiFi / charging
        try { com.mks.store.security.DailyExport.uploadPending(app) } catch (_: Exception) { }

        // Last slot of the day: save the day even if Day Out was missed
        if (mins >= 23 * 60 + 25 && dao.setting("export_day") != today.toString()) {
            try { com.mks.store.security.DailyExport.run(app, today, ta) } catch (_: Exception) { }
        }

        val dayInDone = row != null
        if (mins >= DAY_IN_MIN && !dayInDone) {
            val ask = t("கடை திறந்தாச்சா? கல்லா பணத்தை எண்ணி Day In பண்ணுங்க.", "Shop open? Count the drawer and do Day In.")
            notify(ctx, ID_DAY_IN, t("Day In பண்ணுங்க", "Time for Day In"), (morning + ask).joinToString("\n"), OPEN_DAY_IN)
        } else if (mins >= DAY_OUT_MIN && dayInDone && row?.closedAt == null) {
            notify(ctx, ID_DAY_OUT, t("Day Out பண்ணுங்க", "Time for Day Out"), t("இன்றைய கணக்கை பார்த்து, கல்லா எண்ணி Day Out பண்ணுங்க.", "Check today's accounts, count the drawer and do Day Out."), OPEN_DAY_OUT)
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { Reminders.check(context) } catch (_: Exception) { } finally {
                try { Reminders.scheduleNow(context) } catch (_: Exception) { }
                pending.finish()
            }
        }
    }
}

/** After the phone restarts, alarms are gone: set them again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Reminders.schedule(context)
    }
}

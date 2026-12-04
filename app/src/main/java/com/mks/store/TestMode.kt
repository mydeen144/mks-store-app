package com.mks.store

import android.content.Context

/**
 * Test mode: the app opens a separate practice database, so trial bills never touch the real accounts.
 * Kept outside the database (it decides which database to open).
 */
object TestMode {
    private const val PREFS = "mks_mode"
    fun on(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("test", false)
    fun set(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("test", on).commit()
    }
}

/**
 * Settings that belong to the phone, not to one database: the printer and the Drive link.
 * Kept the same in test mode and real mode.
 */
object SharedSettings {
    private const val PREFS = "mks_shared"
    val KEYS = setOf("printer_mac", "printer_name", "auto_print", "drive_on", "drive_email")
    fun get(ctx: Context, k: String): String? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(k, null)
    fun put(ctx: Context, k: String, v: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(k, v).apply()
    }
    /** The phone's value wins over the database's (older installs only have the database value). */
    fun merge(ctx: Context, db: Map<String, String>): Map<String, String> {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val out = HashMap(db)
        for (k in KEYS) p.getString(k, null)?.let { out[k] = it }
        return out
    }
}

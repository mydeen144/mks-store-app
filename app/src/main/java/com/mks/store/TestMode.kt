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

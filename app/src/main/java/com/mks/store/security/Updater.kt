package com.mks.store.security

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Auto update from the public GitHub release.
 * Every GitHub build is tagged "build-N" and the app's versionCode is N,
 * so a bigger N means a newer app.
 */
object Updater {
    private const val LATEST = "https://api.github.com/repos/mydeen144/mks-store-app/releases/latest"

    data class Update(val build: Long, val apkUrl: String)

    /** Pulls "build-N" and the .apk link out of GitHub's answer. Pure, so it is unit tested. */
    fun parseRelease(json: String): Update? {
        val build = Regex("\"tag_name\"\\s*:\\s*\"build-(\\d+)\"").find(json)?.groupValues?.get(1)?.toLongOrNull() ?: return null
        val url = Regex("\"browser_download_url\"\\s*:\\s*\"(https://[^\"]+\\.apk)\"").find(json)?.groupValues?.get(1) ?: return null
        return Update(build, url)
    }

    fun currentBuild(context: Context): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }

    /** Returns the update when GitHub has a newer build, null otherwise (or when offline). */
    suspend fun check(context: Context): Update? = withContext(Dispatchers.IO) {
        try {
            val c = (URL(LATEST).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MKS-Store-App")
            }
            try {
                if (c.responseCode != 200) return@withContext null
                val body = c.inputStream.bufferedReader().use { it.readText() }
                val u = parseRelease(body) ?: return@withContext null
                if (u.build > currentBuild(context)) u else null
            } finally {
                c.disconnect()
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Opens the APK link in the browser. Chrome downloads it and the owner taps it to install.
     * (The app does not install by itself: that permission makes Play Protect block the app.)
     */
    fun openDownload(context: Context, u: Update): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.apkUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) {
        false
    }
}

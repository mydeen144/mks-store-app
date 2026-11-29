package com.mks.store.security

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Auto update from the public GitHub release.
 * Every GitHub build is tagged "build-N" and the app's versionCode is N,
 * so a bigger N means a newer app. Android always asks the owner to tap "Update" once.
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

    /** Downloads the APK into the app's cache. [onProgress] gets 0..100. */
    suspend fun download(context: Context, u: Update, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = File(dir, "MKS-Store-${u.build}.apk")
        var url = URL(u.apkUrl)
        var c = url.openConnection() as HttpURLConnection
        // GitHub sends the file from another https host; follow up to 5 hops
        var hops = 0
        while (true) {
            c.instanceFollowRedirects = false
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.setRequestProperty("User-Agent", "MKS-Store-App")
            val code = c.responseCode
            if (code in 300..399 && hops < 5) {
                val loc = c.getHeaderField("Location") ?: break
                c.disconnect()
                url = URL(url, loc)
                if (url.protocol != "https") throw IllegalStateException("Insecure download")
                c = url.openConnection() as HttpURLConnection
                hops++
            } else break
        }
        try {
            if (c.responseCode != 200) throw IllegalStateException("Download failed: ${c.responseCode}")
            val total = c.contentLengthLong
            c.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    var done = 0L
                    var last = -1
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val p = (done * 100 / total).toInt()
                            if (p != last) { last = p; withContext(Dispatchers.Main) { onProgress(p) } }
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        out
    }

    /** True when Android lets this app install updates; otherwise opens the setting for it. */
    fun ensureInstallAllowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 26) return true
        if (context.packageManager.canRequestPackageInstalls()) return true
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { context.startActivity(i) } catch (e: Exception) { }
        return false
    }

    /** Opens Android's installer for the downloaded APK. */
    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(i)
    }
}

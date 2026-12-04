package com.mks.store.security

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.mks.store.MksApp
import com.mks.store.data.AppDatabase
import com.mks.store.data.Setting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume

/**
 * Google Drive, "drive.file" access only: the app sees just the files it made itself,
 * all kept in one "MKS Store" folder in the owner's Drive.
 */
object Drive {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.file"
    private const val FOLDER = "MKS Store"

    sealed interface Auth {
        data class Token(val value: String) : Auth
        /** The person has to say yes once: launch this. */
        data class NeedsUser(val sender: IntentSender) : Auth
        data class Failed(val reason: String) : Auth
    }

    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(SCOPE))).build()

    suspend fun authorize(ctx: Context): Auth = suspendCancellableCoroutine { cont ->
        Identity.getAuthorizationClient(ctx).authorize(request())
            .addOnSuccessListener { r: AuthorizationResult ->
                val pi = r.pendingIntent
                when {
                    r.hasResolution() && pi != null -> cont.resume(Auth.NeedsUser(pi.intentSender))
                    r.accessToken != null -> cont.resume(Auth.Token(r.accessToken!!))
                    else -> cont.resume(Auth.Failed("no token"))
                }
            }
            .addOnFailureListener { e -> cont.resume(Auth.Failed(e.message ?: e.javaClass.simpleName)) }
    }

    /** Which Gmail the Drive link is on (asked from Drive itself). */
    suspend fun email(token: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val (code, body) = http("GET", "https://www.googleapis.com/drive/v3/about?fields=user(emailAddress)", token)
            if (code in 200..299) JSONObject(String(body)).optJSONObject("user")?.optString("emailAddress")?.takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    /**
     * Unlink: Google forgets the yes-answer (so the next link asks for an account again)
     * and the phone drops its saved token. Files already in Drive stay there.
     */
    suspend fun unlink(ctx: Context) {
        val client = Identity.getAuthorizationClient(ctx)
        val r: AuthorizationResult? = suspendCancellableCoroutine { cont ->
            client.authorize(request())
                .addOnSuccessListener { cont.resume(it) }
                .addOnFailureListener { cont.resume(null) }
        }
        val token = r?.accessToken ?: return
        val account = runCatching { r.toGoogleSignInAccount()?.account }.getOrNull()
        if (account != null) {
            // Google's own way: forget the yes-answer for this app on this account
            suspendCancellableCoroutine<Unit> { cont ->
                client.revokeAccess(
                    com.google.android.gms.auth.api.identity.RevokeAccessRequest.builder()
                        .setAccount(account).setScopes(listOf(Scope(SCOPE))).build()
                ).addOnCompleteListener { cont.resume(Unit) }
            }
        }
        withContext(Dispatchers.IO) { runCatching { com.google.android.gms.auth.GoogleAuthUtil.clearToken(ctx, token) } }
    }

    /** After the person said yes in Google's window. */
    fun tokenFromResult(activity: Activity, data: android.content.Intent?): String? = try {
        Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data).accessToken
    } catch (e: Exception) { null }

    // ---------------- REST ----------------

    private fun http(method: String, url: String, token: String, body: ByteArray? = null, contentType: String? = null): Pair<Int, ByteArray> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = if (method == "PATCH") "POST" else method
        if (method == "PATCH") c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        c.connectTimeout = 20_000; c.readTimeout = 60_000
        c.setRequestProperty("Authorization", "Bearer $token")
        if (body != null) {
            c.doOutput = true
            if (contentType != null) c.setRequestProperty("Content-Type", contentType)
            c.outputStream.use { it.write(body) }
        }
        val code = c.responseCode
        val bytes = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
        c.disconnect()
        return code to bytes
    }

    private fun q(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun findId(token: String, query: String): String? {
        val (code, body) = http("GET", "https://www.googleapis.com/drive/v3/files?fields=files(id,name)&orderBy=name%20desc&q=" + q(query), token)
        if (code !in 200..299) throw DriveError(code, "Drive find", body)
        val files = JSONObject(String(body)).optJSONArray("files") ?: return null
        return if (files.length() > 0) files.getJSONObject(0).getString("id") else null
    }

    /** A Drive error with its HTTP code, so the owner sees what went wrong. */
    class DriveError(val code: Int, what: String, body: ByteArray) :
        IllegalStateException("$what $code" + runCatching {
            JSONObject(String(body)).optJSONObject("error")?.optString("message")?.take(120)?.let { ": $it" }.orEmpty()
        }.getOrDefault(""))

    /** Makes (or finds) the "MKS Store" folder; returns its id. */
    suspend fun ensureFolder(app: MksApp, token: String): String = withContext(Dispatchers.IO) { folderId(app, token) }

    /**
     * Runs a Drive job; if Google says the saved token is old (401), drops it,
     * gets a fresh one quietly and tries once more.
     */
    suspend fun <T> withToken(ctx: Context, token: String, job: suspend (String) -> T): T = try {
        job(token)
    } catch (e: DriveError) {
        if (e.code != 401) throw e
        withContext(Dispatchers.IO) { runCatching { com.google.android.gms.auth.GoogleAuthUtil.clearToken(ctx, token) } }
        val fresh = authorize(ctx) as? Auth.Token ?: throw IllegalStateException("sign in again")
        job(fresh.value)
    }

    private fun folderId(app: MksApp, token: String): String {
        findId(token, "name='$FOLDER' and mimeType='application/vnd.google-apps.folder' and trashed=false")?.let { return it }
        val meta = JSONObject().put("name", FOLDER).put("mimeType", "application/vnd.google-apps.folder").toString().toByteArray()
        val (code, body) = http("POST", "https://www.googleapis.com/drive/v3/files?fields=id", token, meta, "application/json; charset=UTF-8")
        if (code !in 200..299) throw DriveError(code, "Drive folder", body)
        return JSONObject(String(body)).getString("id")
    }

    /** Puts a file in the folder; a file with the same name is replaced. */
    private fun upload(token: String, folder: String, name: String, mime: String, data: ByteArray) {
        val existing = findId(token, "name='${name.replace("'", "\\'")}' and '$folder' in parents and trashed=false")
        if (existing != null) {
            val (code, b) = http("PATCH", "https://www.googleapis.com/upload/drive/v3/files/$existing?uploadType=media", token, data, mime)
            if (code !in 200..299) throw DriveError(code, "Drive update", b)
            return
        }
        val boundary = "mks" + System.nanoTime()
        val meta = JSONObject().put("name", name).put("parents", org.json.JSONArray().put(folder)).toString()
        val out = ByteArrayOutputStream()
        out.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n--$boundary\r\nContent-Type: $mime\r\n\r\n".toByteArray())
        out.write(data)
        out.write("\r\n--$boundary--\r\n".toByteArray())
        val (code, b) = http("POST", "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart", token, out.toByteArray(), "multipart/related; boundary=$boundary")
        if (code !in 200..299) throw DriveError(code, "Drive upload", b)
    }

    data class Remote(val id: String, val name: String)

    suspend fun listBackups(app: MksApp, token: String): List<Remote> = withContext(Dispatchers.IO) {
        val folder = folderId(app, token)
        val (code, body) = http("GET", "https://www.googleapis.com/drive/v3/files?fields=files(id,name)&orderBy=name%20desc&pageSize=60&q=" +
            q("'$folder' in parents and name contains 'MKS_backup_' and trashed=false"), token)
        if (code !in 200..299) throw IllegalStateException("Drive $code")
        val files = JSONObject(String(body)).optJSONArray("files") ?: return@withContext emptyList()
        (0 until files.length()).map { files.getJSONObject(it).let { o -> Remote(o.getString("id"), o.getString("name")) } }
    }

    suspend fun download(token: String, id: String): ByteArray = withContext(Dispatchers.IO) {
        val (code, body) = http("GET", "https://www.googleapis.com/drive/v3/files/$id?alt=media", token)
        if (code !in 200..299) throw IllegalStateException("Drive $code")
        body
    }

    suspend fun uploadAll(app: MksApp, token: String, files: List<Triple<String, String, ByteArray>>) = withContext(Dispatchers.IO) {
        val folder = folderId(app, token)
        for ((name, mime, data) in files) upload(token, folder, name, mime, data)
    }
}

/**
 * Every night (after Day Out, or at 23:30 if it was missed) the day is saved in two safe places:
 * the phone's Documents/MKS Store folder (stays even if the app is removed) and the Drive folder.
 * Saved: the locked full backup, the day's PDF report and an Excel (CSV) sheet.
 */
fun driveOn(ctx: Context) = com.mks.store.SharedSettings.get(ctx, "drive_on") == "1" ||
    (com.mks.store.SharedSettings.get(ctx, "drive_on") == null && runCatching {
        kotlinx.coroutines.runBlocking { (ctx.applicationContext as MksApp).db.dao().setting("drive_on") } == "1"
    }.getOrDefault(false))

object DailyExport {
    /** WiFi (or any unmetered network) or charging: the radio cost of an upload is small then. */
    fun goodTimeToUpload(ctx: Context): Boolean {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val unmetered = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
        val bm = ctx.getSystemService(android.os.BatteryManager::class.java)
        return unmetered || bm?.isCharging == true
    }

    /** A Drive upload that waited for WiFi / charging: do it now if the time is right. */
    suspend fun uploadPending(app: MksApp) {
        val day = app.db.dao().setting("drive_pending")?.toLongOrNull() ?: return
        if (!goodTimeToUpload(app)) return
        run(app, day, app.db.dao().setting("lang") != "en", force = true)
    }

    suspend fun run(app: MksApp, day: Long, ta: Boolean, counted: Long? = null, force: Boolean = false): String? = withContext(Dispatchers.IO) {
        if (com.mks.store.TestMode.on(app)) return@withContext null
        val dao = app.db.dao()
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ENGLISH).format(java.util.Date(day))
        val files = ArrayList<Triple<String, String, ByteArray>>()
        var problem: String? = null
        // each piece on its own: one failing must not stop the others (or the Drive folder)
        try {
            val settings = dao.observeSettings().first().associate { it.k to it.v }
            val s = com.mks.store.ui.AppSettings.from(com.mks.store.SharedSettings.merge(app, settings))
            val report = com.mks.store.ui.collectDayReport(app, day)
            try {
                val pdf = com.mks.store.ui.DayReportPdf.write(app, com.mks.store.ui.shopInfo(s), report, counted, ta)
                files.add(Triple("MKS_report_$date.pdf", "application/pdf", pdf.readBytes()))
            } catch (e: Exception) { problem = "pdf: " + e.javaClass.simpleName }
            files.add(Triple("MKS_sheet_$date.csv", "text/csv", com.mks.store.ui.DayCsv.make(report, ta).toByteArray(Charsets.UTF_8)))
        } catch (e: Exception) { problem = "report: " + e.javaClass.simpleName }
        try {
            val pwd = app.secure.backupPassword()
            if (pwd != null) {
                app.db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
                val enc = Backup.encrypt(app.getDatabasePath(AppDatabase.fileName(app)).readBytes(), pwd)
                files.add(Triple("MKS_backup_$date.mksb", "application/octet-stream", enc))
            } else problem = "no backup password"
        } catch (e: Exception) { problem = "backup: " + e.javaClass.simpleName }
        // 1. phone folder
        try { for ((n, m, b) in files) savePhone(app, n, m, b) } catch (e: Exception) { if (problem == null) problem = "phone: " + e.javaClass.simpleName }
        // 2. Drive
        if (driveOn(app) && !force && !goodTimeToUpload(app)) {
            // on mobile data and not charging: keep it for WiFi / charging (phone copy is already saved)
            dao.putSetting(Setting("drive_pending", day.toString()))
        } else if (driveOn(app)) {
            when (val a = Drive.authorize(app)) {
                is Drive.Auth.Token -> try {
                    Drive.withToken(app, a.value) { tok -> Drive.uploadAll(app, tok, files) }
                    dao.putSetting(Setting("drive_pending", ""))
                } catch (e: Exception) { problem = "drive: " + (e.message ?: e.javaClass.simpleName) }
                is Drive.Auth.NeedsUser -> problem = "drive: sign in again"
                is Drive.Auth.Failed -> problem = "drive: " + a.reason
            }
        }
        dao.putSetting(Setting("export_day", day.toString()))
        dao.putSetting(Setting("export_at", System.currentTimeMillis().toString()))
        dao.putSetting(Setting("export_error", problem ?: ""))
        problem
    }

    /** Documents/MKS Store on the phone. Android 10+: no permission needed for the app's own files. */
    private fun savePhone(ctx: Context, name: String, mime: String, data: ByteArray) {
        if (Build.VERSION.SDK_INT >= 29) {
            val rel = Environment.DIRECTORY_DOCUMENTS + "/MKS Store/"
            val cr = ctx.contentResolver
            val col = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            cr.query(col, arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?", arrayOf(rel, name), null)?.use { c ->
                while (c.moveToNext()) cr.delete(android.content.ContentUris.withAppendedId(col, c.getLong(0)), null, null)
            }
            val uri = cr.insert(col, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
            }) ?: throw IllegalStateException("no uri")
            cr.openOutputStream(uri, "w")?.use { it.write(data) } ?: throw IllegalStateException("no stream")
        } else {
            val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "MKS Store").apply { mkdirs() }
            File(dir, name).writeBytes(data)
        }
    }
}

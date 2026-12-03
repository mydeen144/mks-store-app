package com.mks.store.security

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mks.store.MksApp
import com.mks.store.data.AppDatabase
import com.mks.store.data.Setting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : Exception("Wrong password")

/**
 * Backup file = "MKSB1" + salt(16) + iv(12) + AES-256-GCM(database file).
 * Key comes from the backup password with PBKDF2 (150k rounds).
 * The file is saved wherever the user picks (Google Drive appears in the picker) — no internet permission needed.
 */
object Backup {
    private val MAGIC = "MKSB1".toByteArray(Charsets.US_ASCII)
    private const val ITER = 150_000
    private val SQLITE_HEADER = "SQLite format 3".toByteArray(Charsets.US_ASCII)

    fun encrypt(plain: ByteArray, password: String): ByteArray {
        val salt = Crypto.randomBytes(16)
        val key = SecretKeySpec(Crypto.pbkdf2(password, salt, ITER), "AES")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        val iv = c.iv
        val ct = c.doFinal(plain)
        return MAGIC + salt + iv + ct
    }

    fun decrypt(data: ByteArray, password: String): ByteArray {
        if (data.size < MAGIC.size + 16 + 12 + 16) throw IllegalArgumentException("Not a backup file")
        if (!data.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) throw IllegalArgumentException("Not a backup file")
        var p = MAGIC.size
        val salt = data.copyOfRange(p, p + 16); p += 16
        val iv = data.copyOfRange(p, p + 12); p += 12
        val key = SecretKeySpec(Crypto.pbkdf2(password, salt, ITER), "AES")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return try {
            c.doFinal(data, p, data.size - p)
        } catch (e: javax.crypto.AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    suspend fun export(app: MksApp, uri: Uri, password: String) = withContext(Dispatchers.IO) {
        app.db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val bytes = app.getDatabasePath(AppDatabase.fileName(app)).readBytes()
        val enc = encrypt(bytes, password)
        val out = try {
            app.contentResolver.openOutputStream(uri, "wt")
        } catch (e: Exception) {
            app.contentResolver.openOutputStream(uri, "w")
        } ?: throw IllegalStateException("Cannot open backup file")
        out.use { it.write(enc) }
    }

    fun looksLikeDatabase(plain: ByteArray): Boolean =
        plain.size >= SQLITE_HEADER.size && plain.copyOfRange(0, SQLITE_HEADER.size).contentEquals(SQLITE_HEADER)

    /** Replaces the database with the backup. Caller must restart the app afterwards. */
    suspend fun restore(app: MksApp, uri: Uri, password: String) = withContext(Dispatchers.IO) {
        val data = app.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Cannot read file")
        val plain = decrypt(data, password)
        if (!looksLikeDatabase(plain)) throw IllegalArgumentException("Bad backup")
        replaceDatabase(app, plain)
    }

    /** Puts [plain] (a whole database file) in place of the current one. Restart the app afterwards. */
    suspend fun replaceDatabase(app: MksApp, plain: ByteArray) = withContext(Dispatchers.IO) {
        val dbFile = app.getDatabasePath(AppDatabase.fileName(app))
        val tmp = File(dbFile.parentFile, "restore.tmp")
        tmp.writeBytes(plain)
        app.db.close()
        File(dbFile.path + "-wal").delete()
        File(dbFile.path + "-shm").delete()
        if (!tmp.renameTo(dbFile)) {
            dbFile.writeBytes(plain)
            tmp.delete()
        }
    }

    /** Runs once a day when the app is opened, if a backup place and password were set. */
    suspend fun autoBackup(app: MksApp) {
        if (com.mks.store.TestMode.on(app)) return
        val dao = app.db.dao()
        val uriText = dao.setting("backup_uri")?.takeIf { it.isNotBlank() } ?: return
        val last = dao.setting("last_backup")?.toLongOrNull() ?: 0L
        if (System.currentTimeMillis() - last < 20L * 60 * 60 * 1000) return
        val pwd = app.secure.backupPassword() ?: return
        try {
            export(app, Uri.parse(uriText), pwd)
            dao.putSetting(Setting("last_backup", System.currentTimeMillis().toString()))
            dao.putSetting(Setting("backup_error", ""))
        } catch (e: Exception) {
            dao.putSetting(Setting("backup_error", e.javaClass.simpleName))
        }
    }

    fun restartApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

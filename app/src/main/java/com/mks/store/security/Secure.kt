package com.mks.store.security

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

object Crypto {
    private val random = SecureRandom()

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }

    fun pbkdf2(secret: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, iterations, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
}

/**
 * PIN (hashed with PBKDF2 + salt, never stored in plain text), fingerprint flag,
 * failed-attempt lockout, and the backup password (encrypted with an Android Keystore key).
 */
class Secure(context: Context) {
    private val prefs = context.getSharedPreferences("secure", Context.MODE_PRIVATE)

    fun hasPin(): Boolean = prefs.contains("pin_hash")

    fun setPin(pin: String) {
        val salt = Crypto.randomBytes(16)
        val hash = Crypto.pbkdf2(pin, salt, PIN_ITER)
        prefs.edit()
            .putString("pin_salt", Crypto.b64(salt))
            .putString("pin_hash", Crypto.b64(hash))
            .putInt("fails", 0)
            .apply()
    }

    /** Turns the PIN lock off. Fingerprint needs a PIN, so it goes off too. */
    fun clearPin() {
        prefs.edit().remove("pin_hash").remove("pin_salt").putInt("fails", 0).putBoolean("bio", false).apply()
    }

    /** Slow on purpose; call from a background thread. */
    fun checkPin(pin: String): Boolean {
        val salt = prefs.getString("pin_salt", null) ?: return false
        val hash = prefs.getString("pin_hash", null) ?: return false
        val ok = MessageDigest.isEqual(Crypto.pbkdf2(pin, Crypto.unb64(salt), PIN_ITER), Crypto.unb64(hash))
        if (ok) {
            prefs.edit().putInt("fails", 0).apply()
        } else {
            val f = prefs.getInt("fails", 0) + 1
            val e = prefs.edit().putInt("fails", f)
            if (f % 5 == 0) e.putLong("lock_until", System.currentTimeMillis() + 30_000L * (f / 5))
            e.apply()
        }
        return ok
    }

    /** Milliseconds left before PIN can be tried again. */
    fun lockRemaining(): Long = (prefs.getLong("lock_until", 0) - System.currentTimeMillis()).coerceAtLeast(0)

    var bioEnabled: Boolean
        get() = prefs.getBoolean("bio", false)
        set(v) {
            prefs.edit().putBoolean("bio", v).apply()
        }

    fun setBackupPassword(pwd: String) {
        val key = keystoreKey()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        val ct = c.doFinal(pwd.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("bk_iv", Crypto.b64(c.iv)).putString("bk_ct", Crypto.b64(ct)).apply()
    }

    fun backupPassword(): String? {
        val iv = prefs.getString("bk_iv", null) ?: return null
        val ct = prefs.getString("bk_ct", null) ?: return null
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, Crypto.unb64(iv)))
            String(c.doFinal(Crypto.unb64(ct)), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    companion object {
        private const val PIN_ITER = 60_000
        private const val ALIAS = "mks_backup_key"
    }
}

object Bio {
    fun available(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val bm = context.getSystemService(BiometricManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= 30) {
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        }
    }

    fun authenticate(activity: Activity, title: String, cancel: String, onSuccess: () -> Unit) {
        if (Build.VERSION.SDK_INT < 29) return
        val executor = activity.mainExecutor
        val prompt = BiometricPrompt.Builder(activity)
            .setTitle(title)
            .setNegativeButton(cancel, executor) { _, _ -> }
            .build()
        prompt.authenticate(CancellationSignal(), executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                onSuccess()
            }
        })
    }
}

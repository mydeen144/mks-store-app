package com.mks.store.security

import com.mks.store.MksApp
import com.mks.store.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Moves all shop data to another phone over the same Wi-Fi or hotspot. No internet, no server.
 *
 * The giving phone shows a QR: "MKSH1|ip|port|key". The key is random and used once.
 * The taking phone proves it has the key (HMAC), then gets the database encrypted with
 * AES-256-GCM under that key. Anyone without the QR gets nothing.
 */
object Handover {
    private const val TAG = "MKSH1"
    private const val MAX_BYTES = 300 * 1024 * 1024

    data class Offer(val ip: String, val port: Int, val key: ByteArray)

    fun offerText(o: Offer) = "$TAG|${o.ip}|${o.port}|${Crypto.b64(o.key)}"

    fun parse(text: String?): Offer? {
        val p = text?.trim()?.split('|') ?: return null
        if (p.size != 4 || p[0] != TAG) return null
        val port = p[2].toIntOrNull() ?: return null
        val key = try { Crypto.unb64(p[3]) } catch (e: Exception) { return null }
        if (key.size != 32 || port !in 1..65535) return null
        return Offer(p[1], port, key)
    }

    /** This phone's address on the Wi-Fi / hotspot, or null when not connected to one. */
    fun localIp(): String? {
        val found = ArrayList<Pair<String, String>>() // interface name, ip
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (a in ni.inetAddresses) {
                    if (a is Inet4Address && a.isSiteLocalAddress) found.add(ni.name to (a.hostAddress ?: continue))
                }
            }
        } catch (e: Exception) { return null }
        // Wi-Fi and hotspot interfaces first; mobile data (rmnet) last
        return found.sortedBy { (n, _) ->
            when {
                n.startsWith("wlan") || n.startsWith("swlan") || n.startsWith("ap") -> 0
                n.startsWith("rmnet") || n.startsWith("ccmni") -> 2
                else -> 1
            }
        }.firstOrNull()?.second
    }

    private fun hello(key: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal("$TAG-hello".toByteArray())
    }

    /** The giving side. One phone, one time, then it closes. */
    class Sender(private val app: MksApp) {
        private var server: ServerSocket? = null
        @Volatile var closed = false
            private set

        fun open(): Offer? {
            val ip = localIp() ?: return null
            val s = ServerSocket()
            s.reuseAddress = true
            s.bind(InetSocketAddress(0))
            s.soTimeout = 10 * 60 * 1000 // give up after 10 minutes
            server = s
            return Offer(ip, s.localPort, Crypto.randomBytes(32))
        }

        /** Waits for the other phone and sends. Returns true when the other phone confirmed it got everything. */
        suspend fun serve(offer: Offer): Boolean = withContext(Dispatchers.IO) {
            val s = server ?: return@withContext false
            try {
                while (!closed) {
                    val sock = try { s.accept() } catch (e: Exception) { return@withContext false }
                    sock.use { c ->
                        c.soTimeout = 30_000
                        val input = DataInputStream(c.getInputStream())
                        val out = DataOutputStream(c.getOutputStream())
                        val token = ByteArray(32)
                        try { input.readFully(token) } catch (e: Exception) { return@use }
                        if (!MessageDigest.isEqual(token, hello(offer.key))) return@use // wrong phone: ignore and keep waiting
                        app.db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
                        val plain = app.getDatabasePath(AppDatabase.fileName(app)).readBytes()
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(offer.key, "AES"))
                        val ct = cipher.doFinal(plain)
                        out.write(cipher.iv)
                        out.writeInt(ct.size)
                        out.write(ct)
                        out.flush()
                        if (input.read() == 1) return@withContext true
                    }
                }
                false
            } finally {
                close()
            }
        }

        fun close() {
            closed = true
            try { server?.close() } catch (e: Exception) { }
        }
    }

    /** The taking side: gets the data and checks it. Does not replace anything yet. */
    suspend fun receive(offer: Offer): ByteArray = withContext(Dispatchers.IO) {
        Socket().use { c ->
            c.connect(InetSocketAddress(offer.ip, offer.port), 10_000)
            c.soTimeout = 60_000
            val out = DataOutputStream(c.getOutputStream())
            val input = DataInputStream(c.getInputStream())
            out.write(hello(offer.key)); out.flush()
            val iv = ByteArray(12)
            input.readFully(iv)
            val n = input.readInt()
            if (n <= 16 || n > MAX_BYTES) throw IllegalStateException("Bad size")
            val ct = ByteArray(n)
            input.readFully(ct)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(offer.key, "AES"), GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(ct)
            if (!Backup.looksLikeDatabase(plain)) throw IllegalStateException("Bad data")
            out.write(1); out.flush()
            plain
        }
    }

    /** Remembered across the restart so the new phone forgets the old phone's backup place. */
    fun markReceived(app: MksApp) =
        app.getSharedPreferences("handover", android.content.Context.MODE_PRIVATE).edit().putBoolean("received", true).commit()

    fun takeReceived(app: MksApp): Boolean {
        val p = app.getSharedPreferences("handover", android.content.Context.MODE_PRIVATE)
        val r = p.getBoolean("received", false)
        if (r) p.edit().remove("received").apply()
        return r
    }
}

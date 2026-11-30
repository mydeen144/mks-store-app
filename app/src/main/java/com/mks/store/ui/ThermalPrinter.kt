package com.mks.store.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

/**
 * Prints straight to a paired Bluetooth thermal bill printer (58 mm / 80 mm, ESC/POS).
 * Tamil cannot be printed as printer text, so the whole bill goes as a black-and-white picture.
 */
object ThermalPrinter {
    private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    data class Device(val name: String, val address: String)

    /** Dots across the paper. */
    fun dots(paper: String?): Int = if (paper == "80") 576 else 384

    fun needsPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 31 && ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun paired(ctx: Context): List<Device> {
        if (needsPermission(ctx)) return emptyList()
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return adapter.bondedDevices.orEmpty().map { Device(it.name ?: it.address, it.address) }.sortedBy { it.name }
    }

    fun bluetoothOn(ctx: Context): Boolean = ctx.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    /** ESC/POS: reset, the picture in bands, feed, cut (printers without a cutter ignore it). */
    fun escPos(src: Bitmap): ByteArray {
        val w = src.width
        val h = src.height
        val bytesPerRow = (w + 7) / 8
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x1B, 0x40)) // init
        out.write(byteArrayOf(0x1B, 0x61, 0x01)) // centre
        val band = 128
        var top = 0
        while (top < h) {
            val rows = minOf(band, h - top)
            out.write(byteArrayOf(0x1D, 0x76, 0x30, 0x00, (bytesPerRow and 0xFF).toByte(), (bytesPerRow shr 8).toByte(), (rows and 0xFF).toByte(), (rows shr 8).toByte()))
            for (y in top until top + rows) {
                for (bx in 0 until bytesPerRow) {
                    var b = 0
                    for (bit in 0 until 8) {
                        val x = bx * 8 + bit
                        if (x < w) {
                            val p = px[y * w + x]
                            val lum = ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
                            if (lum < 150) b = b or (0x80 shr bit)
                        }
                    }
                    out.write(b)
                }
            }
            top += rows
        }
        out.write(byteArrayOf(0x1B, 0x64, 0x04)) // feed 4 lines
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00)) // cut
        return out.toByteArray()
    }

    @SuppressLint("MissingPermission")
    suspend fun print(ctx: Context, address: String, bmp: Bitmap) = withContext(Dispatchers.IO) {
        val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: throw IllegalStateException("No Bluetooth")
        val dev = adapter.getRemoteDevice(address)
        val data = escPos(bmp)
        val sock = dev.createRfcommSocketToServiceRecord(SPP)
        try {
            sock.connect()
            val os = sock.outputStream
            var i = 0
            while (i < data.size) { // small chunks: cheap printers have tiny buffers
                val n = minOf(1024, data.size - i)
                os.write(data, i, n); os.flush()
                i += n
                delay(15)
            }
            delay(800)
        } finally {
            try { sock.close() } catch (_: Exception) { }
        }
    }
}

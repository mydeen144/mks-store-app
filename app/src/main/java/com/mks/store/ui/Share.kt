package com.mks.store.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as ACanvas
import android.graphics.Paint
import android.graphics.Path as APath
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.provider.ContactsContract
import android.text.TextUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Print
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.core.content.FileProvider
import androidx.print.PrintHelper
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.mks.store.data.Bill
import com.mks.store.data.BillItem
import com.mks.store.data.EntryMode
import com.mks.store.data.Party
import com.mks.store.domain.Fmt
import com.mks.store.domain.Upi
import java.io.File
import java.io.FileOutputStream

// ---------------- QR ----------------

fun qrMatrix(text: String): BitMatrix =
    QRCodeWriter().encode(
        text, BarcodeFormat.QR_CODE, 0, 0,
        mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8")
    )

/** A QR code drawn with plain squares: sharp at any size, no image files. */
@Composable
fun QrCode(text: String, size: Dp, modifier: Modifier = Modifier) {
    val m = remember(text) { qrMatrix(text) }
    Canvas(modifier.size(size)) {
        drawRect(Color.White)
        val cell = this.size.width / m.width
        for (y in 0 until m.height) for (x in 0 until m.width) {
            if (m[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

// ---------------- Bill picture ----------------

data class ShopInfo(val name: String, val phone: String, val address: String, val upiId: String)

fun shopInfo(s: AppSettings) = ShopInfo(
    name = s.shopName,
    phone = s.raw["shop_phone"].orEmpty(),
    address = s.raw["shop_address"].orEmpty(),
    upiId = s.raw["upi_id"].orEmpty()
)

object BillImage {
    /**
     * Traditional thermal receipt, pure black on white (thermal paper prints no colour or grey).
     * [width] = printer dots: 384 for 58 mm paper, 576 for 80 mm. Everything scales with it.
     */
    fun render(shop: ShopInfo, bill: Bill, items: List<BillItem>, party: Party?, ta: Boolean, balanceDue: Long? = null, width: Int = 576): Bitmap {
        fun t(a: String, b: String) = if (ta) a else b
        val W = width
        val k = W / 384f
        val pad = 10f * k
        val right = W - pad
        val black = 0xFF000000.toInt()
        fun paint(size: Float, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size * k; color = black; textAlign = align
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
        val body = paint(21f)
        val bodyB = paint(21f, true)
        val bodyR = paint(21f, align = Paint.Align.RIGHT)
        val bodyBR = paint(21f, true, Paint.Align.RIGHT)
        val small = paint(18f)
        val smallC = paint(18f, align = Paint.Align.CENTER)
        val lineH = 30f * k

        fun money(p: Long) = "₹" + Fmt.plainRupees(p)
        val due = if (bill.creditPaise > 0) (balanceDue ?: bill.creditPaise) else 0L
        val qrText = if (due > 0 && Upi.valid(shop.upiId)) Upi.link(shop.upiId, shop.name, due, "Bill ${bill.id}") else null

        val bmp = Bitmap.createBitmap(W, ((1100 + items.size * 90 + (if (qrText != null) 330 else 0)) * k).toInt(), Bitmap.Config.ARGB_8888)
        val c = ACanvas(bmp)
        c.drawColor(0xFFFFFFFF.toInt())
        var y = 8f * k

        fun dashed() {
            val p = Paint().apply { color = black; strokeWidth = 2f * k }
            var x = pad
            while (x < right) { c.drawLine(x, y, minOf(x + 8f * k, right), y, p); x += 13f * k }
        }
        fun double() {
            val p = Paint().apply { color = black; strokeWidth = 2.5f * k }
            c.drawLine(pad, y - 3f * k, right, y - 3f * k, p); c.drawLine(pad, y + 3f * k, right, y + 3f * k, p)
        }
        fun lr(l: String, r: String, lp: Paint = body, rp: Paint = bodyR) {
            y += lineH; c.drawText(l, pad, y, lp); c.drawText(r, right, y, rp)
        }
        /** text with a small black icon in front, centred as a group */
        fun iconCentered(icon: Int, text: String, p: Paint) {
            y += lineH
            val iw = p.textSize * 0.95f
            val tw = p.measureText(text)
            val x0 = (W - iw - 6f * k - tw) / 2
            drawIcon(c, icon, x0, y - p.textSize * 0.82f, iw)
            c.drawText(text, x0 + iw + 6f * k, y, Paint(p).apply { textAlign = Paint.Align.LEFT })
        }
        fun iconLeft(icon: Int, text: String, x: Float, p: Paint) {
            val iw = p.textSize * 0.95f
            drawIcon(c, icon, x, y - p.textSize * 0.82f, iw)
            c.drawText(text, x + iw + 6f * k, y, p)
        }

        // ---- shop header
        drawAwningMono(c, (W - 200f * k) / 2, y, 200f * k)
        y += 54f * k + 34f * k
        c.drawText(if (shop.name.equals("MKS Store", true)) "MKS STORE" else shop.name.uppercase(), W / 2f, y, paint(34f, true, Paint.Align.CENTER).apply { letterSpacing = 0.1f })
        if (shop.address.isNotBlank()) iconCentered(ICON_PIN, ellipsize(shop.address, small, W - 2 * pad - 30f * k), small)
        if (shop.phone.isNotBlank()) iconCentered(ICON_PHONE, shop.phone, small)
        y += 16f * k; dashed()

        // ---- bill no, date, customer
        y += lineH
        iconLeft(ICON_BILL, t("பில் #", "Bill #") + bill.id, pad, bodyB)
        c.drawText(java.text.SimpleDateFormat("dd-MM-yyyy", java.util.Locale.ENGLISH).format(java.util.Date(bill.createdAt)), right, y, bodyR)
        y += lineH
        if (party != null) iconLeft(ICON_USER, ellipsize(party.name, body, W * 0.55f), pad, body)
        c.drawText(Fmt.time(bill.createdAt), right, y, bodyR)
        y += 14f * k; dashed()

        // ---- items: one line each — name · qty · amount
        val qtyX = right - 120f * k
        y += lineH
        c.drawText(t("பொருள்", "Item"), pad, y, bodyB)
        c.drawText(t("அளவு", "Qty"), qtyX, y, Paint(bodyB).apply { textAlign = Paint.Align.RIGHT })
        c.drawText(t("தொகை", "Amt"), right, y, bodyBR)
        y += 12f * k; dashed()
        val qtyP = Paint(body).apply { textAlign = Paint.Align.RIGHT }
        for (i in items) {
            y += lineH + 4f * k
            val q = Fmt.qty(i.qty, i.unitType)
            c.drawText(ellipsize(i.productName, body, qtyX - qtyP.measureText(q) - pad - 10f * k), pad, y, body)
            c.drawText(q, qtyX, y, qtyP)
            c.drawText(Fmt.plainRupees(i.amountPaise), right, y, bodyR)
        }
        y += 16f * k; dashed()

        // ---- totals (only the lines that matter)
        if (bill.discountPaise > 0 || bill.roundOffPaise != 0L) lr(t("பொருள் மொத்தம்", "Items total"), money(bill.subtotalPaise))
        if (bill.discountPaise > 0) lr(t("தள்ளுபடி", "Discount"), "-" + money(bill.discountPaise))
        if (bill.roundOffPaise != 0L) lr("Round off", (if (bill.roundOffPaise > 0) "+" else "") + money(bill.roundOffPaise))
        y += 16f * k; double()
        y += 40f * k
        c.drawText(t("மொத்தம்", "TOTAL"), pad, y, paint(28f, true))
        c.drawText(money(bill.totalPaise), right, y, paint(30f, true, Paint.Align.RIGHT))
        y += 18f * k; double()

        val how = when {
            bill.receivedPaise == 0L -> ""
            bill.upiPaise > 0 -> " (UPI)"
            else -> t(" (ரொக்கம்)", " (Cash)")
        }
        y += 6f * k
        if (bill.fromVaravuPaise > 0) lr(t("வரவில் கழித்தது", "From your வரவு"), "-" + money(bill.fromVaravuPaise))
        if (bill.receivedPaise > 0 || bill.fromVaravuPaise == 0L) lr(t("கொடுத்தது", "Paid") + how, money(bill.receivedPaise))
        if (bill.changePaise > 0) {
            if (bill.keptPaise > 0) lr(t("வரவில் வைத்தது", "Kept for you"), money(bill.keptPaise), bodyB, bodyBR)
            else lr(t("மீதி கொடுத்தது", "Change"), money(bill.changePaise))
        }
        if (balanceDue != null && balanceDue < 0) lr(t("உங்கள் வரவு", "Your வரவு"), money(-balanceDue), bodyB, bodyBR)
        if (bill.creditPaise > 0) {
            lr(t("இந்த பில் பாக்கி", "Balance (this bill)"), money(bill.creditPaise), bodyB, bodyBR)
            if (balanceDue != null && balanceDue != bill.creditPaise) lr(t("மொத்த பாக்கி", "Total due"), money(balanceDue), bodyB, bodyBR)
        }
        y += 14f * k; dashed()

        // ---- pay QR for what is due
        if (qrText != null) {
            y += 14f * k
            val m = qrMatrix(qrText)
            val size = 230f * k
            val x0 = (W - size) / 2
            val q = size / m.width
            val bp = Paint().apply { color = black }
            for (yy in 0 until m.height) for (xx in 0 until m.width) if (m[xx, yy]) {
                c.drawRect(x0 + xx * q, y + yy * q, x0 + (xx + 1) * q + 0.5f, y + (yy + 1) * q + 0.5f, bp)
            }
            y += size
            iconCentered(ICON_SCAN, t("Scan பண்ணி ", "Scan to pay ") + money(due), bodyB)
            y += lineH - 6f * k
            c.drawText("UPI: " + shop.upiId, W / 2f, y, smallC)
            y += 14f * k; dashed()
        }

        // ---- footer
        y += lineH + 6f * k
        c.drawText("★ " + t("நன்றி! மீண்டும் வருக", "Thank you! Visit again") + " ★", W / 2f, y, paint(21f, true, Paint.Align.CENTER))
        y += 24f * k

        val out = Bitmap.createBitmap(bmp, 0, 0, W, minOf(y.toInt(), bmp.height))
        if (out !== bmp) bmp.recycle()
        return out
    }

    private const val ICON_PIN = 0
    private const val ICON_PHONE = 1
    private const val ICON_USER = 2
    private const val ICON_BILL = 3
    private const val ICON_SCAN = 4

    /** Solid black icons, thick enough to survive a thermal print head. */
    private fun drawIcon(c: ACanvas, icon: Int, x: Float, y: Float, s: Float) {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt(); style = Paint.Style.STROKE; strokeWidth = s * 0.13f }
        when (icon) {
            ICON_PIN -> {
                val cx = x + s / 2; val r = s * 0.34f
                c.drawPath(APath().apply {
                    moveTo(cx, y + s); lineTo(cx - r * 0.95f, y + r * 1.4f); lineTo(cx + r * 0.95f, y + r * 1.4f); close()
                }, fill)
                c.drawCircle(cx, y + r * 1.05f, r, fill)
                c.drawCircle(cx, y + r * 1.05f, r * 0.42f, white)
            }
            ICON_PHONE -> {
                c.drawRoundRect(RectF(x + s * 0.22f, y, x + s * 0.78f, y + s), s * 0.12f, s * 0.12f, fill)
                c.drawRect(x + s * 0.30f, y + s * 0.12f, x + s * 0.70f, y + s * 0.78f, white)
                c.drawCircle(x + s / 2, y + s * 0.89f, s * 0.05f, white)
            }
            ICON_USER -> {
                c.drawCircle(x + s / 2, y + s * 0.28f, s * 0.24f, fill)
                c.drawPath(APath().apply {
                    moveTo(x + s * 0.08f, y + s); quadTo(x + s / 2, y + s * 0.38f, x + s * 0.92f, y + s); close()
                }, fill)
            }
            ICON_BILL -> {
                c.drawRect(x + s * 0.15f, y, x + s * 0.85f, y + s, fill)
                for (i in 0..2) c.drawRect(x + s * 0.28f, y + s * (0.2f + i * 0.24f), x + s * 0.72f, y + s * (0.3f + i * 0.24f), white)
            }
            ICON_SCAN -> {
                val l = s * 0.32f
                for ((cx, cy) in listOf(x to y, x + s to y, x to y + s, x + s to y + s)) {
                    val dx = if (cx == x) l else -l
                    val dy = if (cy == y) l else -l
                    c.drawLine(cx, cy, cx + dx, cy, stroke); c.drawLine(cx, cy, cx, cy + dy, stroke)
                }
                c.drawRect(x + s * 0.3f, y + s * 0.3f, x + s * 0.7f, y + s * 0.7f, fill)
            }
        }
    }

    /** The awning in black and white: solid black stripes and outlined white ones. */
    private fun drawAwningMono(c: ACanvas, x: Float, y: Float, w: Float) {
        val k = w / 260f
        c.save(); c.translate(x, y); c.scale(k, k)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt() }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF000000.toInt(); style = Paint.Style.STROKE; strokeWidth = 4f }
        c.drawPath(APath().apply { moveTo(10f, 8f); lineTo(250f, 8f); lineTo(244f, 22f); lineTo(16f, 22f); close() }, fill)
        for (i in 0 until 6) {
            val x0 = 16f + i * 38f
            val p = APath().apply {
                moveTo(x0, 22f); lineTo(x0 + 38f, 22f); lineTo(x0 + 38f, 44f)
                arcTo(RectF(x0, 25f, x0 + 38f, 63f), 0f, 180f, false); close()
            }
            if (i % 2 == 0) c.drawPath(p, fill) else c.drawPath(p, line)
        }
        c.restore()
    }

    /** 1-bit black / white, the way a thermal head prints it. */
    fun toMono(src: Bitmap): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val p = px[i]
            val lum = ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            px[i] = if (lum < 150) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Breaks a name into at most [maxLines] lines that fit [width]; the last line gets "…" if needed. */
    private fun wrap(text: String, p: Paint, width: Float, maxLines: Int): List<String> {
        if (p.measureText(text) <= width) return listOf(text)
        val words = text.split(' ')
        val lines = ArrayList<String>()
        var cur = ""
        for (w in words) {
            val next = if (cur.isEmpty()) w else "$cur $w"
            if (p.measureText(next) <= width || cur.isEmpty()) cur = next
            else { lines.add(cur); cur = w }
        }
        if (cur.isNotEmpty()) lines.add(cur)
        if (lines.size > maxLines) {
            val keep = lines.take(maxLines - 1).toMutableList()
            keep.add(lines.drop(maxLines - 1).joinToString(" "))
            return keep.map { ellipsize(it, p, width) }
        }
        return lines.map { ellipsize(it, p, width) }
    }

    private fun ellipsize(s: String, p: Paint, w: Float): String = TextUtils.ellipsize(s, android.text.TextPaint(p), w, TextUtils.TruncateAt.END).toString()

    private fun dashed(c: ACanvas, x1: Float, y: Float, x2: Float) {
        val p = Paint().apply { color = 0xFFB0B8C4.toInt(); strokeWidth = 2f }
        var x = x1
        while (x < x2) { c.drawLine(x, y, minOf(x + 10f, x2), y, p); x += 18f }
    }

    /** Same awning as the logo, in a 260 x 70 box scaled to [w]. */
    internal fun drawAwning(c: ACanvas, x: Float, y: Float, w: Float) {
        val k = w / 260f
        c.save(); c.translate(x, y); c.scale(k, k)
        val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF0B57D0.toInt() }
        val blue = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A73E8.toInt() }
        val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A73E8.toInt(); style = Paint.Style.STROKE; strokeWidth = 2f }
        c.drawPath(APath().apply { moveTo(10f, 8f); lineTo(250f, 8f); lineTo(244f, 22f); lineTo(16f, 22f); close() }, dark)
        for (i in 0 until 6) {
            val x0 = 16f + i * 38f
            val p = APath().apply {
                moveTo(x0, 22f); lineTo(x0 + 38f, 22f); lineTo(x0 + 38f, 44f)
                arcTo(RectF(x0, 25f, x0 + 38f, 63f), 0f, 180f, false); close()
            }
            if (i % 2 == 0) c.drawPath(p, blue) else { c.drawPath(p, white); c.drawPath(p, line) }
        }
        c.restore()
    }

    internal fun save(ctx: Context, bmp: Bitmap, name: String): Uri {
        val dir = File(ctx.cacheDir, "bills").apply { mkdirs() }
        // keep the folder small
        dir.listFiles()?.sortedBy { it.lastModified() }?.dropLast(10)?.forEach { it.delete() }
        val f = File(dir, "$name.png")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }

    /** Opens WhatsApp straight to the customer's chat when we have their number, else the share menu. */
    fun share(ctx: Context, bmp: Bitmap, billId: Long, phone: String?, caption: String) =
        shareImage(ctx, bmp, "MKS_bill_$billId", phone, caption)

    fun shareImage(ctx: Context, bmp: Bitmap, fileName: String, phone: String?, caption: String) {
        val uri = save(ctx, bmp, fileName)
        val base = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val digits = phone?.filter { it.isDigit() }.orEmpty()
        if (digits.length >= 10) {
            val number = if (digits.length == 10) "91$digits" else digits
            for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
                try {
                    ctx.startActivity(Intent(base).setPackage(pkg).putExtra("jid", "$number@s.whatsapp.net"))
                    return
                } catch (e: Exception) { }
            }
        }
        ctx.startActivity(Intent.createChooser(base, null))
    }

    /** The phone's own print screen: works with Wi-Fi printers and Bluetooth bill-printer apps, or Save as PDF. */
    fun print(ctx: Context, bmp: Bitmap, billId: Long) {
        PrintHelper(ctx).apply { scaleMode = PrintHelper.SCALE_MODE_FIT }.printBitmap("MKS bill $billId", bmp)
    }
}

// ---------------- Contacts ----------------

/**
 * Opens the phone's contact list to pick ONE number. No contacts permission is needed:
 * the app only sees the person that was picked.
 */
private class PickPhone : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit) =
        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = if (resultCode == android.app.Activity.RESULT_OK) intent?.data else null
}

@Composable
fun rememberContactPicker(onPicked: (name: String, phone: String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(PickPhone()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            ctx.contentResolver.query(
                uri,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0).orEmpty()
                    var phone = c.getString(1).orEmpty().filter { it.isDigit() || it == '+' }
                    if (phone.startsWith("+91")) phone = phone.drop(3)
                    else if (phone.startsWith("91") && phone.length == 12) phone = phone.drop(2)
                    else if (phone.startsWith("0") && phone.length == 11) phone = phone.drop(1)
                    onPicked(name, phone)
                }
            }
        } catch (e: Exception) { }
    }
    return { try { launcher.launch(Unit) } catch (e: Exception) { } }
}

// ---------------- Bill share / print buttons ----------------

suspend fun makeBillPicture(app: com.mks.store.MksApp, s: AppSettings, billId: Long, ta: Boolean, width: Int = 576): Pair<Bitmap, Party?>? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val dao = app.db.dao()
        val b = dao.bill(billId) ?: return@withContext null
        val items = dao.billItems(billId)
        val party = b.partyId?.let { dao.party(it) }
        val due = party?.let { dao.balance(it.id) }
        BillImage.render(shopInfo(s), b, items, party, ta, due, width) to party
    }

/** "Send bill" and "Print" side by side. */
@Composable
fun BillActions(app: com.mks.store.MksApp, s: AppSettings, billId: Long, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val t = LocalTx.current
    val mk = LocalMk.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val askBt = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    androidx.compose.foundation.layout.Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        PillButton(
            t("Bill அனுப்பு", "Send bill"),
            onClick = {
                scope.launch {
                    val r = makeBillPicture(app, s, billId, t.ta) ?: return@launch
                    try {
                        BillImage.share(ctx, r.first, billId, r.second?.phone, s.shopName + " · " + t("பில் #", "Bill #") + billId)
                    } catch (e: Exception) {
                        android.widget.Toast.makeText(ctx, t("அனுப்ப முடியல", "Could not share"), android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            },
            icon = Icons.AutoMirrored.Filled.Send,
            color = mk.successBg, textColor = mk.successText, height = 52.dp, fontSize = 15, modifier = Modifier.weight(1f)
        )
        PillButton(
            "Print",
            onClick = {
                val printer = s.raw["printer_mac"].orEmpty()
                if (printer.isNotBlank() && ThermalPrinter.needsPermission(ctx)) { askBt.launch(android.Manifest.permission.BLUETOOTH_CONNECT); return@PillButton }
                scope.launch {
                    if (printer.isNotBlank()) {
                        val r = makeBillPicture(app, s, billId, t.ta, ThermalPrinter.dots(s.raw["paper"])) ?: return@launch
                        android.widget.Toast.makeText(ctx, t("Print ஆகுது…", "Printing…"), android.widget.Toast.LENGTH_SHORT).show()
                        try { ThermalPrinter.print(ctx, printer, r.first) } catch (e: Exception) {
                            android.widget.Toast.makeText(ctx, t("Printer கிடைக்கல. Printer on-ஆ, Bluetooth on-ஆ பாருங்க", "Printer not reachable. Check printer and Bluetooth are on"), android.widget.Toast.LENGTH_LONG).show()
                        }
                    } else {
                        val r = makeBillPicture(app, s, billId, t.ta) ?: return@launch
                        try { BillImage.print(ctx, BillImage.toMono(r.first), billId) } catch (e: Exception) {
                            android.widget.Toast.makeText(ctx, t("Print முடியல", "Could not print"), android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            icon = Icons.Filled.Print,
            color = mk.card2, textColor = mk.text, height = 52.dp, fontSize = 15, modifier = Modifier.weight(1f)
        )
    }
}


// ---------------- Credit reminder with pay QR ----------------

object Reminder {
    /** A small card: shop, "Saji · due ₹323", and a QR that opens GPay / PhonePe with ₹323 filled in. */
    fun render(shop: ShopInfo, name: String, balance: Long, ta: Boolean): Bitmap {
        fun t(a: String, b: String) = if (ta) a else b
        val w = 576
        val qrText = Upi.link(shop.upiId, shop.name, balance, t("பாக்கி", "Due") + " " + name)
        val bmp = Bitmap.createBitmap(w, 820, Bitmap.Config.ARGB_8888)
        val c = ACanvas(bmp)
        c.drawColor(0xFFFFFFFF.toInt())
        BillImage.drawAwning(c, (w - 300f) / 2, 24f, 300f)
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 44f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; color = 0xFF111827.toInt(); letterSpacing = 0.06f }
        val mid = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 26f; textAlign = Paint.Align.CENTER; color = 0xFF5F6B7A.toInt() }
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 56f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; color = 0xFFB45309.toInt() }
        var y = 24f + 82f + 46f
        c.drawText(if (shop.name.equals("MKS Store", true)) "MKS STORE" else shop.name.uppercase(), w / 2f, y, title)
        y += 50f
        c.drawText(name + " · " + t("உங்க பாக்கி", "your balance"), w / 2f, y, mid)
        y += 66f
        c.drawText(Fmt.rupees(balance), w / 2f, y, big)
        y += 24f
        val m = qrMatrix(qrText)
        val size = 330f
        val x0 = (w - size) / 2
        val cell = size / m.width
        val black = Paint().apply { color = 0xFF000000.toInt() }
        for (yy in 0 until m.height) for (xx in 0 until m.width) if (m[xx, yy]) {
            c.drawRect(x0 + xx * cell, y + yy * cell, x0 + (xx + 1) * cell + 0.5f, y + (yy + 1) * cell + 0.5f, black)
        }
        y += size + 40f
        c.drawText(t("GPay / PhonePe-ல scan பண்ணி கட்டுங்க", "Scan with GPay / PhonePe to pay"), w / 2f, y, mid)
        y += 34f
        c.drawText("UPI: " + shop.upiId, w / 2f, y, Paint(mid).apply { textSize = 22f })
        y += 30f
        val out = Bitmap.createBitmap(bmp, 0, 0, w, minOf(y.toInt(), bmp.height))
        if (out !== bmp) bmp.recycle()
        return out
    }

    /**
     * Opens the customer's WhatsApp chat with the message, plus the pay QR picture when a UPI ID is set.
     * Returns false when WhatsApp could not be opened.
     */
    fun send(ctx: Context, s: AppSettings, party: Party, balance: Long, message: String, ta: Boolean): Boolean {
        val shop = shopInfo(s)
        if (balance <= 0 || !Upi.valid(shop.upiId)) return com.mks.store.ui.screens.openWhatsApp(ctx, party.phone, message)
        return try {
            val bmp = render(shop, party.name, balance, ta)
            BillImage.shareImage(ctx, bmp, "MKS_due_${party.id}", party.phone, message + "\nUPI: " + shop.upiId)
            true
        } catch (e: Exception) {
            com.mks.store.ui.screens.openWhatsApp(ctx, party.phone, message)
        }
    }
}

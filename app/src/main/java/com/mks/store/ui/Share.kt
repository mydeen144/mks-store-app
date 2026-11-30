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
    /** 576 px wide: sharp on WhatsApp, and prints edge to edge on 58 mm / 80 mm bill printers. */
    private const val W = 576

    fun render(shop: ShopInfo, bill: Bill, items: List<BillItem>, party: Party?, ta: Boolean, balanceDue: Long? = null): Bitmap {
        fun t(a: String, b: String) = if (ta) a else b
        val pad = 28f
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 24f; color = 0xFF111827.toInt() }
        val small = Paint(body).apply { textSize = 20f; color = 0xFF5F6B7A.toInt() }
        val bold = Paint(body).apply { typeface = Typeface.DEFAULT_BOLD }
        val big = Paint(bold).apply { textSize = 34f }
        val title = Paint(bold).apply { textSize = 44f; textAlign = Paint.Align.CENTER; letterSpacing = 0.06f }
        val center = Paint(small).apply { textAlign = Paint.Align.CENTER }
        val right = Paint(body).apply { textAlign = Paint.Align.RIGHT }
        val rightBold = Paint(bold).apply { textAlign = Paint.Align.RIGHT }
        val rightBig = Paint(big).apply { textAlign = Paint.Align.RIGHT }

        val due = if (bill.creditPaise > 0) (balanceDue ?: bill.creditPaise) else 0L
        val qrText = if (due > 0 && Upi.valid(shop.upiId)) Upi.link(shop.upiId, shop.name, due, "Bill ${bill.id}") else null

        // generous height; cropped to what was drawn at the end
        val h = 400f + 60f * 6 + items.size * 62f + (if (qrText != null) 300f else 0f) + 200f
        val bmp = Bitmap.createBitmap(W, h.toInt(), Bitmap.Config.ARGB_8888)
        val c = ACanvas(bmp)
        c.drawColor(0xFFFFFFFF.toInt())
        var y = 20f

        // awning
        drawAwning(c, (W - 300f) / 2, y, 300f)
        y += 82f + 4f
        c.drawText("MKS STORE".takeIf { shop.name.equals("MKS Store", true) } ?: shop.name.uppercase(), W / 2f, y + 34f, title)
        y += 52f
        if (shop.address.isNotBlank()) { c.drawText(ellipsize(shop.address, center, W - 2 * pad), W / 2f, y + 20f, center); y += 28f }
        if (shop.phone.isNotBlank()) { c.drawText("☎ " + shop.phone, W / 2f, y + 20f, center); y += 28f }
        y += 14f
        dashed(c, pad, y, W - pad); y += 24f
        c.drawText(t("பில் #", "Bill #") + bill.id, pad, y + 22f, bold)
        c.drawText(Fmt.dateTime(bill.createdAt), W - pad, y + 22f, Paint(small).apply { textAlign = Paint.Align.RIGHT })
        y += 30f
        if (party != null) { c.drawText(t("வாடிக்கையாளர்: ", "Customer: ") + party.name, pad, y + 22f, small); y += 30f }
        y += 6f
        dashed(c, pad, y, W - pad); y += 14f

        // items
        for (i in items) {
            c.drawText(ellipsize(i.productName, body, W - 2 * pad - 140f), pad, y + 26f, body)
            c.drawText(Fmt.rupees(i.amountPaise), W - pad, y + 26f, rightBold)
            val detail = Fmt.qty(i.qty, i.unitType) + " × " + Fmt.rupees(i.sellRatePaise) + Fmt.rateUnit(i.unitType) +
                if (i.entryMode == EntryMode.AMOUNT) t("  (தொகைக்கு)", "  (by amount)") else ""
            c.drawText(detail, pad, y + 52f, small)
            y += 62f
        }
        y += 6f
        dashed(c, pad, y, W - pad); y += 14f

        fun row(label: String, value: String, p: Paint = body, rp: Paint = right) {
            c.drawText(label, pad, y + 28f, p); c.drawText(value, W - pad, y + 28f, rp); y += 40f
        }
        if (bill.roundOffPaise != 0L) row(t("Round off", "Round off"), Fmt.rupees(bill.roundOffPaise))
        c.drawText(t("மொத்தம்", "Total"), pad, y + 34f, big); c.drawText(Fmt.rupees(bill.totalPaise), W - pad, y + 34f, rightBig); y += 50f
        row(t("கொடுத்தது", "Paid") + if (bill.upiPaise > 0) " (UPI)" else "", Fmt.rupees(bill.receivedPaise))
        if (bill.creditPaise > 0) {
            row(t("பாக்கி", "Balance"), Fmt.rupees(bill.creditPaise), bold, Paint(rightBold).apply { color = 0xFFB45309.toInt() })
            if (balanceDue != null && balanceDue != bill.creditPaise) row(t("மொத்த பாக்கி", "Total due"), Fmt.rupees(balanceDue), bold, rightBold)
        } else if (bill.changePaise > 0) row(t("திருப்பி கொடுத்தது", "Change"), Fmt.rupees(bill.changePaise))

        if (qrText != null) {
            y += 10f
            val m = qrMatrix(qrText)
            val size = 230f
            val x0 = (W - size) / 2
            val cell = size / m.width
            val black = Paint().apply { color = 0xFF000000.toInt() }
            for (yy in 0 until m.height) for (xx in 0 until m.width) if (m[xx, yy]) {
                c.drawRect(x0 + xx * cell, y + yy * cell, x0 + (xx + 1) * cell + 0.5f, y + (yy + 1) * cell + 0.5f, black)
            }
            y += size + 8f
            c.drawText(t("GPay / PhonePe-ல scan பண்ணி ", "Scan with GPay / PhonePe to pay ") + Fmt.rupees(due), W / 2f, y + 22f, center)
            y += 52f
        }
        y += 10f
        c.drawText(t("நன்றி! மீண்டும் வருக", "Thank you! Visit again"), W / 2f, y + 26f, Paint(center).apply { textSize = 22f; color = 0xFF1A73E8.toInt(); typeface = Typeface.DEFAULT_BOLD })
        y += 50f
        val out = Bitmap.createBitmap(bmp, 0, 0, W, minOf(y.toInt(), bmp.height))
        if (out !== bmp) bmp.recycle()
        return out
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

suspend fun makeBillPicture(app: com.mks.store.MksApp, s: AppSettings, billId: Long, ta: Boolean): Pair<Bitmap, Party?>? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val dao = app.db.dao()
        val b = dao.bill(billId) ?: return@withContext null
        val items = dao.billItems(billId)
        val party = b.partyId?.let { dao.party(it) }
        val due = party?.let { dao.balance(it.id) }
        BillImage.render(shopInfo(s), b, items, party, ta, due) to party
    }

/** "Send bill" and "Print" side by side. */
@Composable
fun BillActions(app: com.mks.store.MksApp, s: AppSettings, billId: Long, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val t = LocalTx.current
    val mk = LocalMk.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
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
                scope.launch {
                    val r = makeBillPicture(app, s, billId, t.ta) ?: return@launch
                    try { BillImage.print(ctx, r.first, billId) } catch (e: Exception) {
                        android.widget.Toast.makeText(ctx, t("Print முடியல", "Could not print"), android.widget.Toast.LENGTH_SHORT).show()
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

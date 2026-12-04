package com.mks.store.ui

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.mks.store.MksApp
import com.mks.store.data.BillStatus
import com.mks.store.data.Expense
import com.mks.store.data.ItemStat
import com.mks.store.data.LedgerRow
import com.mks.store.data.LedgerType
import com.mks.store.data.MoveType
import com.mks.store.data.PartyType
import com.mks.store.data.Product
import com.mks.store.data.UnitType
import com.mks.store.domain.Accounts
import com.mks.store.domain.Aging
import com.mks.store.domain.Days
import com.mks.store.domain.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Everything about one shop day, A to Z. Built from the database; the screen and the PDF both use it. */
data class DayReport(
    val day: Long,
    val sales: Long, val bills: Int, val cash: Long, val upi: Long, val discount: Long, val returns: Long,
    val roundOff: Long, val margin: Long, val homeUse: Long, val waste: Long, val expenses: Long, val profit: Long,
    val creditGiven: Long, val collected: Long, val purchases: Long, val purchasePaid: Long, val supplierPaid: Long,
    val opening: Long, val openedAt: Long?, val expected: Long, val openTimes: String = "",
    val items: List<ItemStat>,
    val ledger: List<LedgerRow>,
    val dueCustomers: List<Due>, val dueSuppliers: List<Due>,
    val expenseList: List<Expense>,
    val wasteList: List<Out>, val homeList: List<Out>,
    val purchaseList: List<PurchaseRow>,
    val toBuy: List<BuyLine>,
    /** வரவு: change kept / advances today, given back today, used in bills today, and who still has some */
    val varavuKept: Long = 0, val varavuBack: Long = 0, val varavuUsed: Long = 0,
    val varavuList: List<Due> = emptyList(),
    /** owner's own money put in (+) / taken out (−) of the drawer */
    val ownMoney: Long = 0,
    /** drawer parts: cash only */
    val collectedCash: Long = 0, val supplierPaidCash: Long = 0, val expensesCash: Long = 0, val varavuCash: Long = 0
) {
    data class Due(val name: String, val amount: Long, val days: Int)
    data class Out(val name: String, val qty: String, val value: Long)
    data class PurchaseRow(val supplier: String, val total: Long, val paid: Long, val at: Long)
    /** [suggest] in base units (g / ml / pcs) */
    data class BuyLine(val product: Product, val soldToday: Long, val stock: Long, val suggest: Long, val outOfStock: Boolean)
}

/** Items to buy tomorrow: what ran out or will not last another day like today, plus low-stock alerts. */
fun buyList(products: List<Product>, soldToday: Map<Long, Long>, pct: Int = com.mks.store.domain.StockLevel.DEFAULT_PCT): List<DayReport.BuyLine> =
    products.mapNotNull { p ->
        val sold = soldToday[p.id] ?: 0L
        val low = com.mks.store.domain.StockLevel.isLow(p.currentStock, p.minStock, p.fullStock, pct)
        val runsOut = sold > 0 && p.currentStock < sold
        if (!low && !runsOut && !(sold > 0 && p.currentStock <= 0)) return@mapNotNull null
        val target = maxOf(sold, p.minStock * 2, if (low) p.fullStock else 0L)
        val need = (target - maxOf(p.currentStock, 0L)).coerceAtLeast(if (p.unitType == UnitType.PIECE) 1L else 500L)
        DayReport.BuyLine(p, sold, p.currentStock, need, p.currentStock <= 0)
    }.sortedWith(compareByDescending<DayReport.BuyLine> { it.outOfStock }.thenByDescending { it.soldToday })

suspend fun collectDayReport(app: MksApp, day: Long): DayReport = withContext(Dispatchers.IO) {
    val dao = app.db.dao()
    val s = day
    val e = Days.addDays(day, 1)
    val sales = dao.observeSales(s, e).first()
    val billMoney = dao.observeCashSales(s, e).first()
    val upi = dao.observeUpiSales(s, e).first()
    val discount = dao.observeDiscount(s, e).first()
    val margin = dao.observeItemMargin(s, e).first()
    val roundOff = dao.observeRoundOff(s, e).first()
    val homeUse = dao.observeHomeUse(s, e).first()
    val waste = dao.observeWaste(s, e).first()
    val expenses = dao.observeExpenseTotal(s, e).first()
    val collected = dao.observePayments(PartyType.CUSTOMER, s, e).first()
    val collectedCash = dao.observePaymentsCash(PartyType.CUSTOMER, s, e).first()
    val supplierPaidCash = dao.observePaymentsCash(PartyType.SUPPLIER, s, e).first()
    val expensesCash = dao.observeExpenseCash(s, e).first()
    val ownMoney = dao.observeCashMoveSum(s, e).first()
    val varavuNet = dao.observeVaravuCash(PartyType.CUSTOMER, s, e).first() - dao.observeVaravuCash(PartyType.SUPPLIER, s, e).first()
    val varavuKept = -dao.observeLedgerSum(PartyType.CUSTOMER, listOf(LedgerType.ADVANCE, LedgerType.ADVANCE_UPI), s, e).first()
    val varavuBack = dao.observeLedgerSum(PartyType.CUSTOMER, listOf(LedgerType.REFUND), s, e).first()
    val varavuUsed = dao.observeLedgerSum(PartyType.CUSTOMER, listOf(LedgerType.USE), s, e).first()
    val varavuList = dao.observePartyBalances(PartyType.CUSTOMER).first().filter { it.balance < 0 }
        .map { DayReport.Due(it.party.name, -it.balance, 0) }.sortedByDescending { it.amount }
    val supplierPaid = dao.observePayments(PartyType.SUPPLIER, s, e).first()
    val purchasePaid = dao.observePurchasePaid(s, e).first()
    val purchases = dao.observePurchases(s, e).first()
    val creditGiven = dao.observeCreditGiven(s, e).first()
    val billsList = dao.observeBills(s, e).first()
    val returns = -billsList.filter { it.status == BillStatus.RETURN }.sumOf { it.totalPaise }
    val dc = dao.dayClose(day)
    val opening = dc?.openingPaise ?: dao.lastClosedBefore(day)?.countedPaise?.coerceAtLeast(0) ?: 0L
    val products = dao.allProducts()
    val byId = products.associateBy { it.id }
    val items = dao.observeItemStats(s, e).first().sortedByDescending { it.sales }

    suspend fun dues(type: String): List<DayReport.Due> {
        val all = dao.observeLedgerOfType(type).first()
        val balances = dao.observePartyBalances(type).first()
        val now = Days.addDays(day, 1) - 1
        return balances.filter { it.balance > 0 }.map { pb ->
            val since = Aging.oldestUnpaidAt(all.filter { it.partyId == pb.party.id }.map { Aging.Move(it.createdAt, it.amountPaise) })
            DayReport.Due(pb.party.name, pb.balance, since?.let { Aging.days(it, now) } ?: 0)
        }.sortedByDescending { it.days }
    }
    suspend fun outs(type: String) = dao.observeMovesOfType(type, s, e).first().map { m ->
        val p = byId[m.productId]
        DayReport.Out(p?.nameTa?.ifBlank { p.nameEn } ?: "—", Fmt.qty(-m.qtyChange, p?.unitType ?: UnitType.WEIGHT), m.valuePaise)
    }
    val purchaseRows = dao.purchasesBetween(s, e).map { pu ->
        DayReport.PurchaseRow(pu.partyId?.let { dao.party(it)?.name } ?: "—", pu.totalPaise, pu.paidPaise, pu.createdAt)
    }
    val soldQty = items.associate { it.productId to it.qty }

    DayReport(
        day = day, sales = sales, bills = dao.observeBillCount(s, e).first(), cash = billMoney - upi, upi = upi,
        discount = discount, returns = returns, roundOff = roundOff, margin = margin, homeUse = homeUse, waste = waste,
        expenses = expenses, profit = Accounts.profit(margin, roundOff, discount, homeUse, waste, expenses),
        creditGiven = creditGiven, collected = collected, purchases = purchases, purchasePaid = purchasePaid, supplierPaid = supplierPaid,
        opening = opening, openedAt = dc?.createdAt,
        openTimes = dc?.let { com.mks.store.ui.screens.sessionsText(it) } ?: "",
        // drawer: only cash; UPI payments / expenses and the owner's own money in-out handled apart
        expected = Accounts.expectedCash(opening, billMoney, upi, collectedCash, purchasePaid, supplierPaidCash, expensesCash, varavuNet + ownMoney),
        ownMoney = ownMoney, collectedCash = collectedCash, supplierPaidCash = supplierPaidCash, expensesCash = expensesCash, varavuCash = varavuNet,
        varavuKept = varavuKept, varavuBack = varavuBack, varavuUsed = varavuUsed, varavuList = varavuList,
        items = items, ledger = dao.ledgerRows(s, e),
        dueCustomers = dues(PartyType.CUSTOMER), dueSuppliers = dues(PartyType.SUPPLIER),
        expenseList = dao.observeExpenses(s, e).first(),
        wasteList = outs(MoveType.WASTE), homeList = outs(MoveType.HOME_USE),
        purchaseList = purchaseRows,
        toBuy = buyList(products.filter { it.isActive }, soldQty, dao.setting("low_pct")?.toIntOrNull() ?: com.mks.store.domain.StockLevel.DEFAULT_PCT)
    )
}

// ---------------------------------------------------------------- PDF

object DayReportPdf {
    private const val PW = 595 // A4 in points
    private const val PH = 842
    private const val M = 36f

    /** Writes the A-to-Z report for the day as a PDF in the app cache and returns the file. */
    fun write(ctx: Context, shop: ShopInfo, r: DayReport, counted: Long?, ta: Boolean): File {
        fun t(a: String, b: String) = if (ta) a else b
        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var c: android.graphics.Canvas? = null
        var y = 0f
        val black = 0xFF000000.toInt()
        val grey = 0xFF555555.toInt()
        fun paint(size: Float, bold: Boolean = false, color: Int = black, align: Paint.Align = Paint.Align.LEFT) =
            Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; textAlign = align; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
        val body = paint(10.5f)
        val bodyB = paint(10.5f, true)
        val small = paint(9f, color = grey)
        val line = Paint().apply { color = 0xFFBBBBBB.toInt(); strokeWidth = 0.6f }

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PW, PH, pageNo).create())
            c = page!!.canvas
            y = M
            c!!.drawText(shop.name + " · " + t("தினசரி கணக்கு", "Day report") + " · " + Fmt.date(r.day), M, y, small)
            c!!.drawText(t("பக்கம் ", "Page ") + pageNo, PW - M, y, paint(9f, color = grey, align = Paint.Align.RIGHT))
            y += 18f
        }
        fun need(h: Float) { if (y + h > PH - M) newPage() }
        fun heading(text: String) {
            need(40f); y += 14f
            c!!.drawText(text, M, y, paint(13f, true)); y += 6f
            c!!.drawLine(M, y, PW - M, y, Paint().apply { color = black; strokeWidth = 1.2f }); y += 14f
        }
        /** columns: (x, align) */
        fun row(cells: List<String>, xs: List<Float>, bold: Boolean = false) {
            need(16f)
            for ((i, txt) in cells.withIndex()) {
                val x = xs[i]
                val p = Paint(if (bold) bodyB else body).apply { textAlign = if (i == 0) Paint.Align.LEFT else Paint.Align.RIGHT }
                val maxW = if (i == 0) (xs.getOrNull(1) ?: (PW - M)) - x - 70f else 200f
                val s = if (i == 0 && p.measureText(txt) > maxW) android.text.TextUtils.ellipsize(txt, android.text.TextPaint(p), maxW, android.text.TextUtils.TruncateAt.END).toString() else txt
                c!!.drawText(s, x, y, p)
            }
            y += 15f
        }
        fun rule() { c!!.drawLine(M, y - 10f, PW - M, y - 10f, line) }
        fun kv(k: String, v: String, bold: Boolean = false) = row(listOf(k, v), listOf(M, PW - M), bold)

        newPage()
        // Title
        c!!.drawText(shop.name.uppercase(), M, y + 14f, paint(22f, true)); y += 34f
        c!!.drawText(t("தினசரி கணக்கு — A to Z", "Day report — A to Z") + " · " + Fmt.date(r.day), M, y, paint(12f, true)); y += 16f
        val openTxt = if (r.openTimes.isNotBlank()) t("திறந்த நேரம் ", "Open ") + r.openTimes else t("Day In பண்ணல", "No Day In")
        c!!.drawText(openTxt + " · " + t("அனுப்பியது ", "Made ") + Fmt.dateTime(System.currentTimeMillis()), M, y, small); y += 8f

        heading(t("1. சுருக்கம்", "1. Summary"))
        kv(t("விற்பனை", "Sales") + " (" + t("${r.bills} பில்", "${r.bills} bills") + ")", Fmt.rupees(r.sales), true)
        kv(t("ரொக்கம்", "Cash"), Fmt.rupees(r.cash))
        kv("UPI", Fmt.rupees(r.upi))
        if (r.discount > 0) kv(t("தள்ளுபடி", "Discounts"), "− " + Fmt.rupees(r.discount))
        if (r.returns > 0) kv(t("திரும்ப வந்தது", "Returns"), "− " + Fmt.rupees(r.returns))
        kv(t("கடன் போனது", "Credit given"), Fmt.rupees(r.creditGiven))
        kv(t("கடன் வசூல்", "Credit collected"), Fmt.rupees(r.collected))
        kv(t("சரக்கு வாங்கினது", "Purchases"), Fmt.rupees(r.purchases))
        if (r.varavuKept != 0L) kv(t("வரவு வச்சது (சில்லறை / முன்பணம்)", "Kept as வரவு (change / advance)"), Fmt.rupees(r.varavuKept))
        if (r.varavuUsed != 0L) kv(t("வரவு பில்லில் கழித்தது", "வரவு used in bills"), Fmt.rupees(r.varavuUsed))
        if (r.varavuBack != 0L) kv(t("வரவு திருப்பி கொடுத்தது", "வரவு given back"), Fmt.rupees(r.varavuBack))

        heading(t("2. லாபம்", "2. Profit"))
        kv(t("பொருள் லாபம் (விலை − வாங்கின விலை)", "Item margin (price − cost)"), Fmt.rupees(r.margin))
        if (r.roundOff != 0L) kv("Round off", Fmt.rupees(r.roundOff))
        if (r.discount > 0) kv(t("− தள்ளுபடி", "− Discounts"), Fmt.rupees(r.discount))
        kv(t("− வீட்டுக்கு", "− Home use"), Fmt.rupees(r.homeUse))
        kv(t("− வீணானது", "− Spoiled"), Fmt.rupees(r.waste))
        kv(t("− கடை செலவு", "− Shop expenses"), Fmt.rupees(r.expenses))
        kv(t("நிகர லாபம்", "Net profit"), Fmt.rupees(r.profit), true)

        heading(t("3. கல்லா (ரொக்கம்)", "3. Cash drawer"))
        kv(t("Day In-ல இருந்தது", "At Day In"), Fmt.rupees(r.opening))
        kv(t("+ பில் ரொக்கம்", "+ Cash from bills"), Fmt.rupees(r.cash))
        kv(t("+ கடன் வசூல் (ரொக்கம்)", "+ Credit collected (cash)"), Fmt.rupees(r.collectedCash))
        kv(t("− சரக்குக்கு கொடுத்தது (ரொக்கம்)", "− Paid for stock (cash)"), Fmt.rupees(r.purchasePaid + r.supplierPaidCash))
        kv(t("− செலவு (ரொக்கம்)", "− Expenses (cash)"), Fmt.rupees(r.expensesCash))
        if (r.varavuCash != 0L) kv(t("± சில்லறை வரவு", "± வரவு cash"), (if (r.varavuCash > 0) "+ " else "− ") + Fmt.rupees(kotlin.math.abs(r.varavuCash)))
        if (r.ownMoney != 0L) kv(t("± சொந்த பணம் (எடுத்தது / போட்டது)", "± Owner's money in / out"), (if (r.ownMoney > 0) "+ " else "− ") + Fmt.rupees(kotlin.math.abs(r.ownMoney)))
        kv(t("இருக்கணும்", "Should be"), Fmt.rupees(r.expected), true)
        if (counted != null) {
            kv(t("எண்ணியது (Day Out)", "Counted (Day Out)"), Fmt.rupees(counted), true)
            val d = counted - r.expected
            kv(t("வித்தியாசம்", "Difference"), if (d == 0L) t("சரி ✓", "OK ✓") else (if (d < 0) t("குறைவு ", "Short ") else t("கூடுதல் ", "Extra ")) + Fmt.rupees(kotlin.math.abs(d)), true)
        }

        if (r.varavuList.isNotEmpty()) {
            heading(t("நாம கொடுக்க வேண்டிய வரவு", "வரவு we hold for customers"))
            for (d in r.varavuList) kv(d.name, Fmt.rupees(d.amount))
            kv(t("மொத்தம்", "Total"), Fmt.rupees(r.varavuList.sumOf { it.amount }), true)
        }

        heading(t("4. ஒவ்வொரு பொருளும்", "4. Item by item"))
        val xs = listOf(M, 300f, 370f, 470f, PW - M)
        row(listOf(t("பொருள்", "Item"), t("பில்", "Bills"), t("அளவு", "Qty"), t("விற்பனை", "Sales"), t("லாபம்", "Profit")), xs, true)
        y += 2f; rule()
        if (r.items.isEmpty()) row(listOf(t("இன்று விற்பனை இல்ல", "No sales today")), listOf(M))
        for (it in r.items) row(listOf(it.name, "${it.bills}", Fmt.qty(it.qty, it.unitType), Fmt.rupees(it.sales), Fmt.rupees(it.margin)), xs)
        y += 2f; rule()
        row(listOf(t("மொத்தம்", "Total"), "", "", Fmt.rupees(r.items.sumOf { it.sales }), Fmt.rupees(r.items.sumOf { it.margin })), xs, true)

        heading(t("5. இன்றைய கடன் வரவு / செலவு", "5. Credit book today"))
        if (r.ledger.isEmpty()) row(listOf(t("இன்று கடன் entry இல்ல", "No credit entries today")), listOf(M))
        val lx = listOf(M, 330f, 440f, PW - M)
        for (l in r.ledger) {
            val what = when (l.type) {
                LedgerType.PAYMENT -> if (l.partyType == PartyType.CUSTOMER) t("பணம் வந்தது", "Paid us") else t("Supplier-க்கு கொடுத்தது", "Paid supplier")
                LedgerType.CANCEL -> t("Cancel / திரும்ப", "Cancel / return")
                LedgerType.OPENING -> t("பழைய கடன் சேர்த்தது", "Old due added")
                else -> if (l.partyType == PartyType.CUSTOMER) t("கடன் பில்", "Credit bill") else t("கடன் சரக்கு", "Credit purchase")
            }
            row(listOf(l.name + " · " + what, Fmt.time(l.createdAt), "", (if (l.amount > 0) "+ " else "− ") + Fmt.rupees(kotlin.math.abs(l.amount))), lx)
        }

        heading(t("6. நமக்கு வர வேண்டிய கடன் (மொத்தம் ", "6. Customers who owe us (total ") + Fmt.rupees(r.dueCustomers.sumOf { it.amount }) + ")")
        if (r.dueCustomers.isEmpty()) row(listOf(t("யாரும் இல்ல", "No one")), listOf(M))
        for (d in r.dueCustomers) row(listOf(d.name, t("${d.days} நாள்", "${d.days} days"), Fmt.rupees(d.amount)), listOf(M, 440f, PW - M))

        heading(t("7. நாம் கொடுக்க வேண்டியது (மொத்தம் ", "7. We owe suppliers (total ") + Fmt.rupees(r.dueSuppliers.sumOf { it.amount }) + ")")
        if (r.dueSuppliers.isEmpty()) row(listOf(t("இல்ல", "Nothing")), listOf(M))
        for (d in r.dueSuppliers) row(listOf(d.name, t("${d.days} நாள்", "${d.days} days"), Fmt.rupees(d.amount)), listOf(M, 440f, PW - M))

        heading(t("8. சரக்கு வாங்கினது", "8. Stock bought"))
        if (r.purchaseList.isEmpty()) row(listOf(t("இன்று வாங்கல", "None today")), listOf(M))
        for (p in r.purchaseList) row(listOf(p.supplier + " · " + Fmt.time(p.at), t("கொடுத்தது ", "paid ") + Fmt.rupees(p.paid), Fmt.rupees(p.total)), listOf(M, 440f, PW - M))

        heading(t("9. செலவு, வீணானது, வீட்டுக்கு", "9. Expenses, spoiled, home use"))
        for (x in r.expenseList) row(listOf(t("செலவு · ", "Expense · ") + x.category.lowercase() + (if (x.note.isNotBlank()) " · " + x.note else ""), Fmt.rupees(x.amountPaise)), listOf(M, PW - M))
        for (w in r.wasteList) row(listOf(t("வீணானது · ", "Spoiled · ") + w.name + " " + w.qty, Fmt.rupees(w.value)), listOf(M, PW - M))
        for (h in r.homeList) row(listOf(t("வீட்டுக்கு · ", "Home · ") + h.name + " " + h.qty, Fmt.rupees(h.value)), listOf(M, PW - M))
        if (r.expenseList.isEmpty() && r.wasteList.isEmpty() && r.homeList.isEmpty()) row(listOf(t("இல்ல", "None")), listOf(M))

        heading(t("10. நாளைக்கு வாங்க வேண்டியது", "10. To buy tomorrow"))
        if (r.toBuy.isEmpty()) row(listOf(t("எதுவும் இல்ல", "Nothing needed")), listOf(M))
        val bx = listOf(M, 330f, 440f, PW - M)
        if (r.toBuy.isNotEmpty()) { row(listOf(t("பொருள்", "Item"), t("இன்று வித்தது", "Sold today"), t("இருப்பு", "In stock"), t("வாங்க", "Buy")), bx, true); y += 2f; rule() }
        for (b in r.toBuy) row(
            listOf((if (b.outOfStock) "● " else "") + (b.product.nameTa.ifBlank { b.product.nameEn }), Fmt.qty(b.soldToday, b.product.unitType),
                Fmt.qty(b.stock, b.product.unitType), Fmt.qty(b.suggest, b.product.unitType)), bx
        )
        if (r.toBuy.any { it.outOfStock }) row(listOf("● = " + t("காலி ஆயிடுச்சு", "out of stock")), listOf(M))

        page?.let { doc.finishPage(it) }
        val dir = File(ctx.cacheDir, "bills").apply { mkdirs() }
        val f = File(dir, "MKS_report_" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ENGLISH).format(java.util.Date(r.day)) + ".pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }

    private fun uri(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    /** To the owner's WhatsApp number (from Settings); falls back to the share menu. */
    fun sendWhatsApp(ctx: Context, f: File, ownerPhone: String, caption: String) {
        val base = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri(ctx, f))
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val digits = ownerPhone.filter { it.isDigit() }
        if (digits.length >= 10) {
            val number = if (digits.length == 10) "91$digits" else digits
            for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
                try { ctx.startActivity(Intent(base).setPackage(pkg).putExtra("jid", "$number@s.whatsapp.net")); return } catch (_: Exception) { }
            }
        }
        ctx.startActivity(Intent.createChooser(base, null))
    }

    /** Opens the mail app with the owner's address, subject and the PDF attached. */
    fun sendMail(ctx: Context, f: File, email: String, subject: String, body: String) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            if (email.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(email.trim()))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            putExtra(Intent.EXTRA_STREAM, uri(ctx, f))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try { ctx.startActivity(Intent(i).setPackage("com.google.android.gm")) } catch (_: Exception) { ctx.startActivity(Intent.createChooser(i, null)) }
    }
}

// ---------------------------------------------------------------- Excel (CSV) and simple list PDF

object DayCsv {
    private fun cell(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    private fun rs(p: Long) = Fmt.plainRupees(p)

    /** One sheet that opens in Excel / Google Sheets, Tamil included (UTF-8 with BOM). */
    fun make(r: DayReport, ta: Boolean): String {
        fun t(a: String, b: String) = if (ta) a else b
        val sb = StringBuilder("﻿")
        fun row(vararg c: String) { sb.append(c.joinToString(",") { cell(it) }).append("\r\n") }
        row(t("தேதி", "Date"), Fmt.date(r.day))
        row(t("விற்பனை", "Sales"), rs(r.sales)); row(t("பில்", "Bills"), "${r.bills}")
        row(t("ரொக்கம்", "Cash"), rs(r.cash)); row("UPI", rs(r.upi))
        row(t("நிகர லாபம்", "Net profit"), rs(r.profit))
        row(t("கல்லா இருக்கணும்", "Drawer should be"), rs(r.expected))
        row()
        row(t("பொருள்", "Item"), t("பில்", "Bills"), t("அளவு", "Qty"), t("விற்பனை", "Sales"), t("லாபம்", "Profit"))
        for (i in r.items) row(i.name, "${i.bills}", Fmt.qty(i.qty, i.unitType), rs(i.sales), rs(i.margin))
        row()
        row(t("கடன் entry", "Credit entry"), t("யார்", "Who"), t("நேரம்", "Time"), t("தொகை", "Amount"))
        for (l in r.ledger) row(l.type, l.name, Fmt.time(l.createdAt), rs(l.amount))
        row()
        row(t("வர வேண்டியது", "To receive"), t("நாள்", "Days"), t("தொகை", "Amount"))
        for (d in r.dueCustomers) row(d.name, "${d.days}", rs(d.amount))
        row()
        row(t("கொடுக்க வேண்டியது", "To pay"), t("நாள்", "Days"), t("தொகை", "Amount"))
        for (d in r.dueSuppliers) row(d.name, "${d.days}", rs(d.amount))
        row()
        row(t("செலவு", "Expense"), t("குறிப்பு", "Note"), t("தொகை", "Amount"))
        for (x in r.expenseList) row(x.category, x.note, rs(x.amountPaise))
        for (w in r.wasteList) row(t("வீணானது", "Spoiled"), w.name + " " + w.qty, rs(w.value))
        for (h in r.homeList) row(t("வீட்டுக்கு", "Home use"), h.name + " " + h.qty, rs(h.value))
        row()
        row(t("நாளைக்கு வாங்க", "To buy"), t("வித்தது", "Sold"), t("இருப்பு", "Stock"), t("வாங்க", "Buy"))
        for (b in r.toBuy) row(b.product.nameTa.ifBlank { b.product.nameEn }, Fmt.qty(b.soldToday, b.product.unitType), Fmt.qty(b.stock, b.product.unitType), Fmt.qty(b.suggest, b.product.unitType))
        return sb.toString()
    }
}

object ListPdf {
    /** A one-column A4 PDF from plain text lines (first line is the title). */
    fun write(ctx: Context, name: String, text: String): File {
        val doc = PdfDocument()
        val lines = text.lines()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 16f; typeface = Typeface.DEFAULT_BOLD }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 12f }
        for ((i, l) in lines.withIndex()) {
            if (page == null || y > 800f) {
                page?.let { doc.finishPage(it) }
                page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNo).create())
                y = 48f
            }
            page!!.canvas.drawText(l, 40f, y, if (i == 0) title else body)
            y += if (i == 0) 30f else 20f
        }
        page?.let { doc.finishPage(it) }
        val f = File(File(ctx.cacheDir, "bills").apply { mkdirs() }, "$name.pdf")
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }

    fun share(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
    }
}

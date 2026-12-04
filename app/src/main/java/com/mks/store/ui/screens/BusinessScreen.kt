package com.mks.store.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.MoveType
import com.mks.store.data.PartyType
import com.mks.store.data.UnitType
import com.mks.store.domain.Accounts
import com.mks.store.domain.Fmt
import com.mks.store.domain.PriceEngine
import com.mks.store.domain.Pricing
import com.mks.store.ui.AppSettings
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Segmented
import kotlinx.coroutines.flow.first

/**
 * The business at a glance, from the shop's own records only:
 * profit and loss for a month, stock value, what sells and what sits, groups, suppliers, and plain-language notes.
 * When there is too little data it says so instead of guessing.
 */
@Composable
fun BusinessScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    var which by remember { mutableStateOf(0) } // 0 this month, 1 last month

    data class Data(
        val label: String, val sales: Long, val cogs: Long, val gross: Long, val roundOff: Long, val discount: Long,
        val waste: Long, val home: Long, val expenses: Long, val net: Long, val bills: Int,
        val stockValue: Long, val dead: List<Pair<String, Long>>, val fast: List<Pair<String, Long>>,
        val cats: List<com.mks.store.data.CatProfit>, val suppliers: List<Triple<String, Long, Long>>,
        val notes: List<String>, val purchases: Long, val creditGiven: Long, val collected: Long
    )

    val d by produceState(initialValue = null as Data?, which) {
        val dao = app.db.dao()
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            if (which == 1) add(java.util.Calendar.MONTH, -1)
        }
        val s0 = cal.timeInMillis
        cal.add(java.util.Calendar.MONTH, 1)
        val e0 = cal.timeInMillis
        val prev = java.util.Calendar.getInstance().apply { timeInMillis = s0; add(java.util.Calendar.MONTH, -1) }.timeInMillis
        val label = java.text.SimpleDateFormat("MMMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(s0))

        val stats = dao.observeItemStats(s0, e0).first()
        val itemSales = stats.sumOf { it.sales }
        val margin = dao.observeItemMargin(s0, e0).first()
        val roundOff = dao.observeRoundOff(s0, e0).first()
        val discount = dao.observeDiscount(s0, e0).first()
        val waste = dao.observeWaste(s0, e0).first()
        val home = dao.observeHomeUse(s0, e0).first()
        val expenses = dao.observeExpenseTotal(s0, e0).first()
        val prevExpenses = dao.observeExpenseTotal(prev, s0).first()
        val sales = dao.observeSales(s0, e0).first()
        val bills = dao.observeBillCount(s0, e0).first()
        val purchases = dao.observePurchases(s0, e0).first()
        val creditGiven = dao.observeCreditGiven(s0, e0).first()
        val collected = dao.observePayments(PartyType.CUSTOMER, s0, e0).first()

        val products = app.products.value.ifEmpty { dao.products() }
        val stockValue = products.filter { it.currentStock > 0 }.sumOf { Pricing.amountFor(it.costPaise, it.currentStock, it.unitType) }
        // last 30 days of selling, for dead / fast stock
        val since = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
        val sold30 = dao.moveSums(since).filter { it.type == MoveType.SALE }.associate { it.productId to -it.qty }
        val dead = products.filter { it.currentStock > 0 && (sold30[it.id] ?: 0L) <= 0L }
            .map { displayName(it, t.ta) to Pricing.amountFor(it.costPaise, it.currentStock, it.unitType) }
            .filter { it.second > 0 }.sortedByDescending { it.second }
        val stats30 = dao.observeItemStats(since, Long.MAX_VALUE).first()
        val fast = stats30.sortedByDescending { it.sales }.take(5).map { it.name to it.sales }

        val parties = dao.observeParties(PartyType.SUPPLIER).first().associateBy { it.id }
        val dues = dao.observePartyBalances(PartyType.SUPPLIER).first().associate { it.party.id to it.balance }
        val suppliers = dao.supplierSums(s0, e0).map { Triple(parties[it.partyId]?.name ?: "—", it.total, dues[it.partyId] ?: 0L) }.sortedByDescending { it.second }

        // plain notes, only from data that is really there
        val notes = ArrayList<String>()
        if (bills < 20) notes += t("இந்த மாதம் பில் குறைவு ($bills). இன்னும் data சேர்ந்ததும் தெளிவா சொல்ல முடியும்.", "Few bills this month ($bills). Notes get clearer as data builds up.")
        else {
            val rules = app.repo.priceRules()
            val byId = products.associateBy { it.id }
            val lowFast = stats30.sortedByDescending { it.sales }.take(15).filter { st ->
                val p = byId[st.productId] ?: return@filter false
                val rule = rules[p.category] ?: PriceEngine.defaultFor(p.category)
                st.sales > 0 && st.margin * 10_000 / st.sales < rule.minBp
            }.map { it.name }
            if (lowFast.isNotEmpty()) notes += t("நல்லா விக்குது, ஆனா லாபம் குறைவு: ", "Sells well but low profit: ") + lowFast.take(5).joinToString(", ") + t(" → விலை ஆலோசனை பாருங்க", " → see Price advice")
        }
        val deadValue = dead.sumOf { it.second }
        if (deadValue > 0) notes += t("30 நாளா விக்காத சரக்குல ${Fmt.rupees(deadValue)} மாட்டியிருக்கு (${dead.size} பொருள்). வாங்குறதை குறைங்க.", "${Fmt.rupees(deadValue)} is stuck in stock not sold for 30 days (${dead.size} items). Buy less of these.")
        if (prevExpenses > 0 && expenses > prevExpenses * 12 / 10 && which == 1) notes += t("செலவு போன மாசத்தை விட ${(expenses - prevExpenses) * 100 / prevExpenses}% கூடியிருக்கு.", "Expenses are up ${(expenses - prevExpenses) * 100 / prevExpenses}% on the month before.")
        if (creditGiven > 0 && creditGiven > collected * 12 / 10) notes += t("கடன் கொடுத்தது (${Fmt.rupees(creditGiven)}) வசூலை (${Fmt.rupees(collected)}) விட அதிகம். கடன் கூடிட்டு வருது.", "Credit given (${Fmt.rupees(creditGiven)}) is more than collected (${Fmt.rupees(collected)}). Credit is growing.")
        val waste100 = if (sales > 0) waste * 100 / sales else 0
        if (waste100 >= 3) notes += t("வீணானது விற்பனையில $waste100%. காய்/பழம் வாங்குற அளவை பாருங்க.", "Spoiled stock is $waste100% of sales. Check how much fresh stock you buy.")

        val net = Accounts.profit(margin, roundOff, discount, home, waste, expenses)
        value = Data(label, sales, itemSales - margin, margin + roundOff - discount, roundOff, discount, waste, home, expenses, net, bills,
            stockValue, dead.take(8), fast, dao.categoryProfit(s0, e0), suppliers, notes, purchases, creditGiven, collected)
    }

    Column(Modifier.fillMaxSize()) {
        Header(t("வியாபார நிலை", "Business status"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Segmented(listOf(t("இந்த மாதம்", "This month"), t("போன மாதம்", "Last month")), which, { which = it })
            val x = d
            if (x == null) { Label(t("கணக்கு போடுது…", "Working it out…")); return@Column }

            // 1. Profit and loss
            MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(20.dp)) {
                Text(t("லாப நஷ்டம் · ", "Profit & loss · ") + x.label, color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Line(t("விற்பனை (${x.bills} பில்)", "Sales (${x.bills} bills)"), x.sales)
                Line(t("− விற்ற சரக்கின் அடக்கம்", "− Cost of goods sold"), x.cogs)
                Line(t("= மொத்த லாபம்", "= Gross profit"), x.gross, bold = true)
                Line(t("− வீணானது", "− Spoiled"), x.waste)
                Line(t("− வீட்டுக்கு", "− Taken home"), x.home)
                Line(t("− கடை செலவு", "− Shop expenses"), x.expenses)
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = mk.line)
                Line(t("= நிகர லாபம்", "= Net profit"), x.net, bold = true, color = if (x.net >= 0) mk.successText else mk.dangerText)
                Spacer(Modifier.height(6.dp))
                Label(t("சரக்கு வாங்கின பணம் செலவுல சேராது; விற்ற பொருளோட அடக்கம் மட்டும் கழியும். கடன் விற்பனை விற்பனையில சேரும், ஆனா கையில பணம் இல்ல.",
                    "Money paid for stock is not an expense; only the cost of what was sold is taken off. Credit sales count as sales but are not cash yet."))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton("PDF", onClick = {
                        val f = com.mks.store.ui.ListPdf.write(ctx, "MKS_PnL_${x.label.replace(' ', '_')}", pnlText(s, x.label, x.sales, x.cogs, x.gross, x.waste, x.home, x.expenses, x.net, x.bills, x.purchases, x.creditGiven, x.collected, t.ta))
                        com.mks.store.ui.ListPdf.share(ctx, f)
                    }, height = 46.dp, fontSize = 15, modifier = Modifier.weight(1f))
                    PillButton("CSV / Excel", onClick = {
                        val csv = "﻿" + listOf(
                            "Month" to x.label, "Sales" to Fmt.plainRupees(x.sales), "Cost of goods sold" to Fmt.plainRupees(x.cogs),
                            "Gross profit" to Fmt.plainRupees(x.gross), "Spoiled" to Fmt.plainRupees(x.waste), "Taken home" to Fmt.plainRupees(x.home),
                            "Expenses" to Fmt.plainRupees(x.expenses), "Net profit" to Fmt.plainRupees(x.net), "Bills" to x.bills.toString(),
                            "Purchases" to Fmt.plainRupees(x.purchases), "Credit given" to Fmt.plainRupees(x.creditGiven), "Credit collected" to Fmt.plainRupees(x.collected)
                        ).joinToString("\n") { "\"${it.first}\",\"${it.second}\"" } + "\n\n\"Group\",\"Sales\",\"Profit\"\n" +
                            x.cats.joinToString("\n") { "\"${it.category.ifBlank { "Others" }}\",\"${Fmt.plainRupees(it.sales)}\",\"${Fmt.plainRupees(it.margin)}\"" }
                        val dir = java.io.File(ctx.cacheDir, "bills").apply { mkdirs() }
                        val f = java.io.File(dir, "MKS_PnL_${x.label.replace(' ', '_')}.csv").apply { writeText(csv) }
                        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                        ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/csv")
                            .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                    }, color = mk.card2, textColor = mk.text, height = 46.dp, fontSize = 15, modifier = Modifier.weight(1f))
                }
            }

            // 2. Notes
            if (x.notes.isNotEmpty()) MkCard(Modifier.fillMaxWidth(), color = mk.primaryBg, padding = 16.dp, shape = RoundedCornerShape(20.dp)) {
                Text("💡 " + t("கவனிக்க", "Worth a look"), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                for (n in x.notes) Text("• $n", color = mk.text, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
            }

            // 3. Stock
            MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(20.dp)) {
                Text(t("Stock மதிப்பு (அடக்க விலையில)", "Stock value (at cost)"), color = mk.sub, fontSize = 15.sp)
                Text(Fmt.rupees(x.stockValue), color = mk.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                if (x.fast.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(t("வேகமா விக்குது (30 நாள்)", "Selling fast (30 days)"), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    for ((n, v) in x.fast) Line(n, v)
                }
                if (x.dead.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(t("30 நாளா விக்கல (சரக்கு மதிப்பு)", "Not sold in 30 days (stock value)"), color = mk.warningText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    for ((n, v) in x.dead) Line(n, v)
                }
            }

            // 4. Groups
            if (x.cats.isNotEmpty()) MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(20.dp)) {
                Text(t("வகை வாரி லாபம்", "Profit by group"), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                for (c in x.cats) {
                    val pct = if (c.sales > 0) c.margin * 100 / c.sales else 0
                    Line(c.category.ifBlank { t("மற்றவை", "Others") } + " · $pct%", c.margin)
                }
            }

            // 5. Suppliers
            MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(20.dp)) {
                Text(t("Supplier report", "Supplier report"), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Label(t("இந்த மாதம் வாங்கினது · இப்போ பாக்கி", "Bought this period · due now"))
                if (x.suppliers.isEmpty()) Label(t("Supplier பெயரோட சரக்கு இல்ல", "No purchases with a supplier"))
                for ((n, bought, due) in x.suppliers) {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Text(n, color = mk.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(Fmt.rupees(bought), color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("  ·  " + (if (due > 0) t("பாக்கி ", "due ") + Fmt.rupees(due) else "✓"), color = if (due > 0) mk.dangerText else mk.successText, fontSize = 14.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun Line(label: String, value: Long, bold: Boolean = false, color: Color? = null) {
    val mk = LocalMk.current
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Text(label, color = mk.text, fontSize = 15.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(Fmt.rupees(value), color = color ?: mk.text, fontSize = if (bold) 17.sp else 15.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

private fun pnlText(
    s: AppSettings, label: String, sales: Long, cogs: Long, gross: Long, waste: Long, home: Long, expenses: Long, net: Long,
    bills: Int, purchases: Long, creditGiven: Long, collected: Long, ta: Boolean
): String {
    fun t(a: String, b: String) = if (ta) a else b
    fun l(a: String, v: Long) = "$a   ${Fmt.rupees(v)}"
    return listOf(
        s.shopName + " — " + t("லாப நஷ்ட அறிக்கை", "Profit & loss") + " — " + label, "",
        l(t("விற்பனை ($bills பில்)", "Sales ($bills bills)"), sales),
        l(t("− விற்ற சரக்கின் அடக்கம்", "− Cost of goods sold"), cogs),
        l(t("= மொத்த லாபம் (round off, தள்ளுபடி சேர்த்து)", "= Gross profit (after round-off, discount)"), gross),
        l(t("− வீணானது", "− Spoiled"), waste),
        l(t("− வீட்டுக்கு", "− Taken home"), home),
        l(t("− கடை செலவு", "− Shop expenses"), expenses),
        l(t("= நிகர லாபம்", "= Net profit"), net), "",
        t("பணப் புழக்கம் (லாபம் இல்ல)", "Cash movement (not profit)"),
        l(t("சரக்கு வாங்கினது", "Stock bought"), purchases),
        l(t("கடன் கொடுத்தது", "Credit given"), creditGiven),
        l(t("கடன் வசூல்", "Credit collected"), collected), "",
        t("சரக்கு வாங்கின பணம் செலவுல சேர்க்கப்படல; விற்ற பொருளோட அடக்கம் மட்டும் கழிக்கப்பட்டது.", "Stock purchases are not expenses; only the cost of goods sold is deducted.")
    ).joinToString("\n")
}

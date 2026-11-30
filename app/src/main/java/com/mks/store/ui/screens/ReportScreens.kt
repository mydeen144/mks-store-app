package com.mks.store.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.mks.store.ui.AppSettings
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.Bill
import com.mks.store.data.BillItem
import com.mks.store.data.BillStatus
import com.mks.store.data.BillTotal
import com.mks.store.data.EntryMode
import com.mks.store.data.Party
import com.mks.store.data.PartyType
import com.mks.store.domain.Days
import com.mks.store.domain.Fmt
import com.mks.store.ui.BottomNav
import com.mks.store.ui.DialogTitle
import com.mks.store.ui.EmptyState
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkDialog
import com.mks.store.ui.MoneyCounter
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import com.mks.store.ui.Segmented
import com.mks.store.ui.Tab
import com.mks.store.ui.rememberFlow
import kotlinx.coroutines.launch
import java.util.Calendar

private fun rangeFor(i: Int): Pair<Long, Long> = when (i) {
    1 -> Days.week()
    2 -> Days.month()
    else -> Days.today()
}

@Composable
fun ReportsScreen(app: MksApp, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val dao = app.db.dao()
    var period by remember { mutableStateOf(0) }
    val (start, end) = remember(period) { rangeFor(period) }

    val sales by rememberFlow(start, end, initial = 0L) { dao.observeSales(start, end) }
    val count by rememberFlow(start, end, initial = 0) { dao.observeBillCount(start, end) }
    val cost by rememberFlow(start, end, initial = 0L) { dao.observeItemCost(start, end) }
    val margin by rememberFlow(start, end, initial = 0L) { dao.observeItemMargin(start, end) }
    val roundOff by rememberFlow(start, end, initial = 0L) { dao.observeRoundOff(start, end) }
    val homeUse by rememberFlow(start, end, initial = 0L) { dao.observeHomeUse(start, end) }
    val creditGiven by rememberFlow(start, end, initial = 0L) { dao.observeCreditGiven(start, end) }
    val collected by rememberFlow(start, end, initial = 0L) { dao.observePayments(PartyType.CUSTOMER, start, end) }
    val paidSuppliers by rememberFlow(start, end, initial = 0L) { dao.observePayments(PartyType.SUPPLIER, start, end) }
    val purchases by rememberFlow(start, end, initial = 0L) { dao.observePurchases(start, end) }
    val cashSales by rememberFlow(start, end, initial = 0L) { dao.observeCashSales(start, end) }
    val upi by rememberFlow(start, end, initial = 0L) { dao.observeUpiSales(start, end) }
    val stats by rememberFlow(start, end, initial = emptyList<com.mks.store.data.ItemStat>()) { dao.observeItemStats(start, end) }
    val periodTotals by rememberFlow(start, end, initial = emptyList<BillTotal>()) { dao.observeBillTotals(start, end) }

    val week = remember { Days.week() }
    val weekTotals by rememberFlow(initial = emptyList<BillTotal>()) { dao.observeBillTotals(week.first, week.second) }

    val discount by rememberFlow(start, end, initial = 0L) { dao.observeDiscount(start, end) }
    val waste by rememberFlow(start, end, initial = 0L) { dao.observeWaste(start, end) }
    val expenses by rememberFlow(start, end, initial = 0L) { dao.observeExpenseTotal(start, end) }
    val profit = com.mks.store.domain.Accounts.profit(margin, roundOff, discount, homeUse, waste, expenses)
    val ctx = androidx.compose.ui.platform.LocalContext.current

    Column(Modifier.fillMaxSize()) {
        Header(t("Report", "Reports"))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Segmented(listOf(t("இன்று", "Today"), t("7 நாள்", "7 days"), t("இந்த மாதம்", "This month")), period, { period = it })
            Spacer(Modifier.height(12.dp))
            MkCard(Modifier.fillMaxWidth(), padding = 20.dp, shape = RoundedCornerShape(32.dp)) {
                Label(t("லாபம்", "Profit"))
                MoneyCounter(profit, TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold), if (profit >= 0) mk.successText else mk.dangerText)
                Label(t("விற்பனை ", "Sales ") + Fmt.rupees(sales) + " · " + t("$count பில்", "$count bills"))
                Spacer(Modifier.height(14.dp))
                if (period == 2) MonthBars(periodTotals, start) else WeekBars(weekTotals, week.first)
            }
            Spacer(Modifier.height(12.dp))
            MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(28.dp)) {
                ReportRow(t("விற்பனை", "Sales"), Fmt.rupees(sales))
                ReportRow(t("பொருள் cost", "Cost of items"), "− " + Fmt.rupees(cost))
                if (roundOff != 0L) ReportRow(t("Round off", "Round off"), Fmt.rupees(roundOff))
                if (discount != 0L) ReportRow(t("தள்ளுபடி", "Discounts"), "− " + Fmt.rupees(discount))
                ReportRow(t("வீட்டுக்கு எடுத்தது", "Taken home"), "− " + Fmt.rupees(homeUse))
                ReportRow(t("வீணானது", "Spoiled"), "− " + Fmt.rupees(waste))
                ReportRow(t("கடை செலவு", "Shop expenses"), "− " + Fmt.rupees(expenses))
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = mk.line)
                ReportRow(t("லாபம்", "Profit"), Fmt.rupees(profit), bold = true, color = mk.successText)
            }
            Spacer(Modifier.height(12.dp))
            MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(28.dp)) {
                ReportRow(t("ரொக்கம் (பில்)", "Cash from bills"), Fmt.rupees(cashSales - upi))
                ReportRow(t("UPI / GPay (பில்)", "UPI / GPay (bills)"), Fmt.rupees(upi))
                ReportRow(t("கடன் வசூல்", "Credit collected"), Fmt.rupees(collected), color = mk.successText)
                ReportRow(t("கடன் கொடுத்தது", "Credit given"), Fmt.rupees(creditGiven), color = mk.warningText)
                ReportRow(t("சரக்கு வாங்கினது", "Purchases"), Fmt.rupees(purchases))
                ReportRow(t("Supplier-க்கு கொடுத்தது", "Paid to suppliers"), Fmt.rupees(paidSuppliers))
            }
            Spacer(Modifier.height(12.dp))
            if (stats.isNotEmpty()) {
                val top = stats.sortedByDescending { it.sales }.take(10)
                val topMax = (top.firstOrNull()?.sales ?: 1L).coerceAtLeast(1L)
                MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(28.dp)) {
                    Text(t("அதிகம் விக்கிறது", "Best sellers"), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    top.forEachIndexed { i, st -> StatRow(i + 1, st.name, Fmt.qty(st.qty, st.unitType), Fmt.rupees(st.sales), st.sales.toFloat() / topMax, mk.primary) }
                }
                Spacer(Modifier.height(12.dp))
                val prof = stats.filter { it.margin > 0 }.sortedByDescending { it.margin }.take(10)
                if (prof.isNotEmpty()) {
                    val pMax = prof.first().margin.coerceAtLeast(1L)
                    MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(28.dp)) {
                        Text(t("அதிக லாபம் தர்றது", "Most profit"), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        prof.forEachIndexed { i, st ->
                            val pct = if (st.sales > 0) (st.margin * 100 / st.sales) else 0
                            StatRow(i + 1, st.name, t("விற்பனை ", "sales ") + Fmt.rupees(st.sales) + " · $pct%", Fmt.rupees(st.margin), st.margin.toFloat() / pMax, mk.successText)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            PillButton(t("WhatsApp-ல report அனுப்பு", "Send report on WhatsApp"), onClick = {
                val text = dailyReportText(t, "MKS Store", start, sales, count, profit, cashSales - upi, upi, creditGiven, collected, expenses, waste, homeUse, null, null)
                    .replaceFirst(t("இன்றைய கணக்கு", "Day report"), listOf(t("இன்று", "Today"), t("7 நாள்", "7 days"), t("இந்த மாதம்", "This month"))[period])
                try {
                    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null))
                } catch (_: Exception) { }
            }, color = mk.successBg, textColor = mk.successText, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            PillButton(t("பில்கள் பார்", "View bills"), onClick = { nav.go(Screen.Bills) }, icon = Icons.Filled.Receipt, color = mk.card, textColor = mk.text, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
        }
        BottomNav(Tab.REPORTS) { nav.tab(it) }
    }
}

@Composable
private fun ReportRow(label: String, value: String, bold: Boolean = false, color: Color? = null) {
    val mk = LocalMk.current
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (bold) mk.text else mk.sub, fontSize = 16.sp, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
        Text(value, color = color ?: mk.text, fontSize = if (bold) 19.sp else 16.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun WeekBars(totals: List<BillTotal>, weekStart: Long) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val days = (0 until 7).map { Days.addDays(weekStart, it) }
    val sums = days.map { d ->
        val e = Days.addDays(d, 1)
        totals.filter { it.createdAt >= d && it.createdAt < e }.sumOf { it.totalPaise }
    }
    val max = (sums.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val namesTa = listOf("ஞா", "தி", "செ", "பு", "வி", "வெ", "ச")
    val namesEn = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")
    Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        days.forEachIndexed { i, d ->
            val target = sums[i].toFloat() / max.toFloat()
            val anim = remember { Animatable(0f) }
            LaunchedEffect(target) { anim.animateTo(target, spring(dampingRatio = 0.55f, stiffness = 140f)) }
            val c = Calendar.getInstance().apply { timeInMillis = d }
            val dow = c.get(Calendar.DAY_OF_WEEK) - 1
            val today = i == 6
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight(anim.value.coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                            .background(if (today) mk.primary else mk.card2)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(if (t.ta) namesTa[dow] else namesEn[dow], color = if (today) mk.primary else mk.sub, fontSize = 12.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun BillsScreen(app: MksApp, s: AppSettings, nav: Nav, billing: com.mks.store.ui.BillingState) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var period by remember { mutableStateOf(0) }
    val (start, end) = remember(period) { rangeFor(period) }
    val bills by rememberFlow(start, end, initial = emptyList<Bill>()) { app.db.dao().observeBills(start, end) }
    var open by remember { mutableStateOf<Bill?>(null) }

    Column(Modifier.fillMaxSize()) {
        Header(t("பில்கள்", "Bills"), onBack = { nav.back() })
        Segmented(listOf(t("இன்று", "Today"), t("7 நாள்", "7 days"), t("இந்த மாதம்", "This month")), period, { period = it }, Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (bills.isEmpty()) item { EmptyState(t("பில் இல்ல", "No bills"), " ") }
            items(bills, key = { it.id }) { b ->
                val cancelled = b.status == BillStatus.CANCELLED
                MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp), onClick = { open = b }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("#${b.id}", color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Label(Fmt.dateTime(b.createdAt))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.rupees(b.totalPaise), color = if (cancelled) mk.sub else mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            val (label, color) = when (b.status) {
                                BillStatus.CANCELLED -> t("Cancel", "Cancelled") to mk.dangerText
                                BillStatus.RETURN -> t("திரும்ப வந்தது", "Return") to mk.primary
                                BillStatus.CREDIT -> t("கடன்", "Credit") to mk.warningText
                                BillStatus.PARTIAL -> t("பாதி கடன்", "Part credit") to mk.warningText
                                else -> t("பணம்", "Paid") to mk.successText
                            }
                            Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }

    open?.let { b ->
        BillDetailDialog(app, s, b, onDismiss = { open = null }, onCancel = {
            scope.launch {
                app.repo.cancelBill(b.id)
                open = null
            }
        }, onEdit = {
            scope.launch {
                val (lines, partyId) = app.repo.reopenBill(b.id)
                open = null
                billing.clear()
                billing.lines.addAll(lines)
                billing.party = partyId?.let { app.db.dao().party(it) }
                nav.go(Screen.Billing())
            }
        })
    }
}

@Composable
private fun BillDetailDialog(app: MksApp, s: AppSettings, b: Bill, onDismiss: () -> Unit, onCancel: () -> Unit, onEdit: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var items by remember { mutableStateOf<List<BillItem>>(emptyList()) }
    var party by remember { mutableStateOf<Party?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var confirmEdit by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf(false) }
    var hasReturns by remember { mutableStateOf(false) }
    LaunchedEffect(b.id) {
        hasReturns = app.db.dao().returnedItems(b.id).isNotEmpty()
        items = app.db.dao().billItems(b.id)
        party = b.partyId?.let { app.db.dao().party(it) }
    }
    MkDialog(onDismiss) {
        DialogTitle(t("பில் #${b.id}", "Bill #${b.id}"))
        Label(Fmt.dateTime(b.createdAt) + (party?.let { " · " + it.name } ?: ""))
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.heightIn(max = 300.dp)) {
            items(items, key = { it.id }) { i ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(i.productName, color = mk.text, fontSize = 16.sp)
                        Label(Fmt.qty(i.qty, i.unitType) + if (i.entryMode == EntryMode.AMOUNT) t(" (தொகைக்கு)", " (by amount)") else "")
                    }
                    Text(Fmt.rupees(i.amountPaise), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = mk.line)
        ReportRow(t("மொத்தம்", "Total"), Fmt.rupees(b.totalPaise), bold = true)
        ReportRow(t("கொடுத்தது", "Received"), Fmt.rupees(b.receivedPaise))
        if (b.changePaise > 0) ReportRow(t("திருப்பி கொடுத்தது", "Change"), Fmt.rupees(b.changePaise))
        if (b.creditPaise > 0) ReportRow(t("கடன்", "Credit"), Fmt.rupees(b.creditPaise), color = mk.warningText)
        Spacer(Modifier.height(12.dp))
        if (b.upiPaise > 0) ReportRow("UPI", Fmt.rupees(b.upiPaise))
        if (b.discountPaise > 0) ReportRow(t("தள்ளுபடி", "Discount"), Fmt.rupees(b.discountPaise))
        if (b.status == BillStatus.RETURN) Label(t("பில் #${b.returnOf}-ல இருந்து திரும்ப வந்தது", "Returned from bill #${b.returnOf}"))
        if (b.status != BillStatus.CANCELLED && b.status != BillStatus.RETURN) {
            com.mks.store.ui.BillActions(app, s, b.id, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            PillButton(t("↩ பொருள் திரும்ப வந்தது", "↩ Customer returned items"), onClick = { returning = true }, color = mk.card2, textColor = mk.text, modifier = Modifier.fillMaxWidth(), height = 52.dp, fontSize = 15)
            Spacer(Modifier.height(8.dp))
            if (!hasReturns) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(t("மாற்று", "Edit"), onClick = { confirmEdit = true }, icon = Icons.Filled.Edit, color = mk.primaryBg, textColor = mk.primary, modifier = Modifier.weight(1f), height = 52.dp, fontSize = 15)
                PillButton(t("Cancel", "Cancel"), onClick = { confirm = true }, color = mk.dangerBg, textColor = mk.dangerText, modifier = Modifier.weight(1f), height = 52.dp, fontSize = 15)
            }
        }
    }
    if (returning) ReturnDialog(app, b, items, party, onDismiss = { returning = false })
    if (confirmEdit) {
        ConfirmDialog(
            t("பில்லை மாற்றவா?", "Edit this bill?"),
            t("இந்த பில் cancel ஆகி, அதே பொருட்களோட புது பில் திறக்கும். மாத்திட்டு மறுபடி சேமிங்க.", "This bill is cancelled and a new bill opens with the same items. Change it and save again."),
            t("மாற்று", "Edit"),
            onYes = { confirmEdit = false; onEdit() },
            onDismiss = { confirmEdit = false }
        )
    }
    if (confirm) {
        ConfirmDialog(
            t("Cancel பண்ணவா?", "Cancel bill?"),
            t("Stock திரும்ப சேரும், கடன் இருந்தா கழியும்.", "Stock goes back and any credit is reversed."),
            t("Cancel பண்ணு", "Cancel bill"),
            onYes = { confirm = false; onCancel() },
            onDismiss = { confirm = false }
        )
    }
}


@Composable
private fun StatRow(rank: Int, name: String, sub: String, value: String, frac: Float, color: Color) {
    val mk = LocalMk.current
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$rank", color = mk.sub, fontSize = 13.sp, modifier = Modifier.width(22.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(sub, color = mk.sub, fontSize = 12.sp, maxLines = 1)
            }
            Text(value, color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Box(Modifier.padding(start = 22.dp, top = 4.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(mk.card2)) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}

/** One thin bar per day of the month so far. */
@Composable
private fun MonthBars(totals: List<BillTotal>, monthStart: Long) {
    val mk = LocalMk.current
    val todayStart = Days.startOfDay(System.currentTimeMillis())
    val days = generateSequence(monthStart) { Days.addDays(it, 1) }.takeWhile { it <= todayStart }.toList()
    val sums = days.map { d ->
        val e = Days.addDays(d, 1)
        totals.filter { it.createdAt >= d && it.createdAt < e }.sumOf { it.totalPaise }
    }
    val max = (sums.maxOrNull() ?: 0L).coerceAtLeast(1L)
    Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        days.forEachIndexed { i, d ->
            val today = d == todayStart
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.fillMaxWidth().fillMaxHeight((sums[i].toFloat() / max).coerceIn(0.02f, 1f))
                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                            .background(if (today) mk.primary else mk.card2)
                    )
                }
                Spacer(Modifier.height(6.dp))
                val dayNo = i + 1
                Text(if (dayNo == 1 || dayNo % 5 == 0 || today) "$dayNo" else "", color = if (today) mk.primary else mk.sub, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}


/** Pick how much of each item came back; money goes back as cash or off the customer's due. */
@Composable
private fun ReturnDialog(app: MksApp, b: Bill, items: List<BillItem>, party: Party?, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var left by remember { mutableStateOf<Map<Long, Long>>(emptyMap()) }
    val chosen = remember { androidx.compose.runtime.mutableStateMapOf<Long, String>() }
    var toCredit by remember { mutableStateOf(party != null && b.creditPaise > 0) }
    LaunchedEffect(b.id) { left = app.repo.returnable(b.id) }

    fun qtyOf(i: BillItem): Long {
        val txt = chosen[i.id].orEmpty()
        val f = if (i.unitType == com.mks.store.data.UnitType.PIECE) 1L else 1000L
        return (com.mks.store.domain.Parse.decimal(txt, f) ?: 0L).coerceAtMost(left[i.id] ?: 0L)
    }
    val refund = items.sumOf { i -> val q = qtyOf(i); if (q > 0 && i.qty > 0) com.mks.store.domain.Pricing.roundDiv(i.amountPaise * q, i.qty) else 0L }

    MkDialog(onDismiss) {
        DialogTitle(t("திரும்ப வந்த பொருள்", "Items returned"))
        Label(t("எவ்வளவு திரும்ப வந்ததுன்னு போடுங்க (kg / L / எண்ணம்)", "Enter how much came back (kg / L / pcs)"))
        Spacer(Modifier.height(8.dp))
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
        for (i in items) {
            val max = left[i.id] ?: 0L
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(i.productName, color = mk.text, fontSize = 15.sp)
                    Label(t("வாங்கினது ", "Bought ") + Fmt.qty(i.qty, i.unitType) + if (max < i.qty) t(" · மீதி ", " · left ") + Fmt.qty(max, i.unitType) else "")
                }
                Box(Modifier.width(100.dp)) {
                    com.mks.store.ui.MkField(chosen[i.id].orEmpty(), { chosen[i.id] = it }, "0",
                        keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal,
                        suffix = when (i.unitType) { com.mks.store.data.UnitType.WEIGHT -> "kg"; com.mks.store.data.UnitType.VOLUME -> "L"; else -> "pcs" })
                }
            }
        }
        }
        Spacer(Modifier.height(8.dp))
        if (party != null) {
            com.mks.store.ui.Segmented(listOf(t("பணம் திருப்பி கொடு", "Give cash back"), t("கடனில் கழி", "Take off due")), if (toCredit) 1 else 0, { toCredit = it == 1 })
            Spacer(Modifier.height(8.dp))
        }
        Text(
            (if (toCredit) t("கடனில் கழியும்: ", "Off the due: ") else t("திருப்பி கொடுக்க: ", "Give back: ")) + Fmt.rupees(refund),
            color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))
        PillButton(t("சேமி", "Save"), enabled = refund > 0, modifier = Modifier.fillMaxWidth(), onClick = {
            val map = items.associate { it.id to qtyOf(it) }.filterValues { it > 0 }
            scope.launch { app.repo.returnItems(b.id, map, toCredit); onDismiss() }
        })
    }
}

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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

    val week = remember { Days.week() }
    val weekTotals by rememberFlow(initial = emptyList<BillTotal>()) { dao.observeBillTotals(week.first, week.second) }

    val profit = margin + roundOff - homeUse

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
                WeekBars(weekTotals, week.first)
            }
            Spacer(Modifier.height(12.dp))
            MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(28.dp)) {
                ReportRow(t("விற்பனை", "Sales"), Fmt.rupees(sales))
                ReportRow(t("பொருள் cost", "Cost of items"), "− " + Fmt.rupees(cost))
                if (roundOff != 0L) ReportRow(t("Round off", "Round off"), Fmt.rupees(roundOff))
                ReportRow(t("வீட்டுக்கு எடுத்தது", "Taken home"), "− " + Fmt.rupees(homeUse))
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = mk.line)
                ReportRow(t("லாபம்", "Profit"), Fmt.rupees(profit), bold = true, color = mk.successText)
            }
            Spacer(Modifier.height(12.dp))
            MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(28.dp)) {
                ReportRow(t("கையில் வந்த பணம் (பில்)", "Cash from bills"), Fmt.rupees(cashSales))
                ReportRow(t("கடன் வசூல்", "Credit collected"), Fmt.rupees(collected), color = mk.successText)
                ReportRow(t("கடன் கொடுத்தது", "Credit given"), Fmt.rupees(creditGiven), color = mk.warningText)
                ReportRow(t("சரக்கு வாங்கினது", "Purchases"), Fmt.rupees(purchases))
                ReportRow(t("Supplier-க்கு கொடுத்தது", "Paid to suppliers"), Fmt.rupees(paidSuppliers))
            }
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
fun BillsScreen(app: MksApp, nav: Nav) {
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
        BillDetailDialog(app, b, onDismiss = { open = null }, onCancel = {
            scope.launch {
                app.repo.cancelBill(b.id)
                open = null
            }
        })
    }
}

@Composable
private fun BillDetailDialog(app: MksApp, b: Bill, onDismiss: () -> Unit, onCancel: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var items by remember { mutableStateOf<List<BillItem>>(emptyList()) }
    var party by remember { mutableStateOf<Party?>(null) }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(b.id) {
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
        if (b.status != BillStatus.CANCELLED) {
            PillButton(t("இந்த பில்லை cancel பண்ணு", "Cancel this bill"), onClick = { confirm = true }, color = mk.dangerBg, textColor = mk.dangerText, modifier = Modifier.fillMaxWidth())
        }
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

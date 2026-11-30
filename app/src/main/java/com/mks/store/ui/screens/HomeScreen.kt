package com.mks.store.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.PartyType
import com.mks.store.data.Product
import com.mks.store.domain.Days
import com.mks.store.domain.Fmt
import com.mks.store.ui.AppSettings
import com.mks.store.ui.IconBtn
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MoneyCounter
import com.mks.store.ui.Nav
import com.mks.store.ui.Screen
import com.mks.store.ui.Tab
import com.mks.store.ui.bounceClick
import com.mks.store.ui.rememberFlow
import com.mks.store.ui.riseIn
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val dao = app.db.dao()
    val scope = rememberCoroutineScope()
    val range = remember { Days.today() }
    val (start, end) = range

    val sales by rememberFlow(initial = 0L) { dao.observeSales(start, end) }
    val count by rememberFlow(initial = 0) { dao.observeBillCount(start, end) }
    val margin by rememberFlow(initial = 0L) { dao.observeItemMargin(start, end) }
    val roundOff by rememberFlow(initial = 0L) { dao.observeRoundOff(start, end) }
    val homeUse by rememberFlow(initial = 0L) { dao.observeHomeUse(start, end) }
    val cashSales by rememberFlow(initial = 0L) { dao.observeCashSales(start, end) }
    val collected by rememberFlow(initial = 0L) { dao.observePayments(PartyType.CUSTOMER, start, end) }
    val receivable by rememberFlow(initial = 0L) { dao.observeOutstanding(PartyType.CUSTOMER) }
    val recvCount by rememberFlow(initial = 0) { dao.observeOutstandingCount(PartyType.CUSTOMER) }
    val payable by rememberFlow(initial = 0L) { dao.observeOutstanding(PartyType.SUPPLIER) }
    val payCount by rememberFlow(initial = 0) { dao.observeOutstandingCount(PartyType.SUPPLIER) }
    val low by rememberFlow(initial = emptyList<Product>()) { dao.observeLowStock() }
    val noPrice by rememberFlow(initial = 0) { dao.observeMissingPriceCount() }

    val upi by rememberFlow(initial = 0L) { dao.observeUpiSales(start, end) }
    val age = rememberCreditAge(app, PartyType.CUSTOMER)
    val owing by rememberFlow(initial = emptyList<com.mks.store.data.PartyBalance>()) { dao.observePartyBalances(PartyType.CUSTOMER) }
    val ageCounts = (1..3).map { b -> owing.count { it.balance > 0 && com.mks.store.domain.Aging.bucket(age[it.party.id] ?: 0) == b } }
    val week = remember { Days.week() }
    val weekTotals by rememberFlow(initial = emptyList<com.mks.store.data.BillTotal>()) { dao.observeBillTotals(week.first, week.second) }
    val wMargin by rememberFlow(initial = 0L) { dao.observeItemMargin(week.first, week.second) }
    val wRound by rememberFlow(initial = 0L) { dao.observeRoundOff(week.first, week.second) }
    val wHome by rememberFlow(initial = 0L) { dao.observeHomeUse(week.first, week.second) }

    val discount by rememberFlow(initial = 0L) { dao.observeDiscount(start, end) }
    val waste by rememberFlow(initial = 0L) { dao.observeWaste(start, end) }
    val expenses by rememberFlow(initial = 0L) { dao.observeExpenseTotal(start, end) }
    val wDiscount by rememberFlow(initial = 0L) { dao.observeDiscount(week.first, week.second) }
    val wWaste by rememberFlow(initial = 0L) { dao.observeWaste(week.first, week.second) }
    val wExp by rememberFlow(initial = 0L) { dao.observeExpenseTotal(week.first, week.second) }
    val profit = com.mks.store.domain.Accounts.profit(margin, roundOff, discount, homeUse, waste, expenses)
    val cashIn = cashSales - upi + collected
    val weekProfit = com.mks.store.domain.Accounts.profit(wMargin, wRound, wDiscount, wHome, wWaste, wExp)
    // sales per day, oldest first, last one is today
    val days = remember(weekTotals) {
        (0 until 7).map { i ->
            val ds = Days.addDays(week.first, i)
            val de = Days.addDays(ds, 1)
            ds to weekTotals.filter { it.createdAt in ds until de }.sumOf { it.totalPaise }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            com.mks.store.ui.MksMark(44.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(s.shopName, color = mk.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(todayLabel(t.ta), color = mk.sub, fontSize = 13.sp)
            }
            IconBtn(Icons.Filled.Settings, "Settings", { nav.go(Screen.Settings) })
        }

        com.mks.store.ui.UpdateCard()

        // Day In / Day Out
        val todayDay by rememberFlow(initial = null as com.mks.store.data.DayClose?) { dao.observeDayClose(start) }
        val oldOpen by rememberFlow(initial = null as com.mks.store.data.DayClose?) { dao.observeOpenOldDay(start) }
        var dayInDialog by remember { mutableStateOf(false) }
        var loaded by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(3400) // after the opening animation
            loaded = true
            if (dao.dayClose(start) == null && !DayInAsked.done) { DayInAsked.done = true; dayInDialog = true }
        }
        oldOpen?.let { od ->
            Alert(Icons.Filled.Lock, mk.dangerText, mk.dangerBg, t("${Fmt.date(od.day)} Day Out பண்ணல · இப்போ பண்ணு", "${Fmt.date(od.day)} not closed · Day Out now")) { nav.go(Screen.DayClose(od.day)) }
        }
        val td = todayDay
        when {
            td == null -> if (loaded) Alert(Icons.Filled.Lock, mk.primary, mk.primaryBg, t("Day In: கல்லாவில் எவ்வளவு இருக்கு?", "Day In: how much cash is in the drawer?")) { dayInDialog = true }
            td.closedAt == null -> MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Day In ✓ " + Fmt.time(td.createdAt), color = mk.successText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(t("கல்லா ", "Drawer ") + Fmt.rupees(td.openingPaise), color = mk.sub, fontSize = 13.sp)
                    }
                    com.mks.store.ui.PillButton("Day Out", onClick = { nav.go(Screen.DayClose(start)) }, height = 44.dp, fontSize = 15)
                }
            }
            else -> Alert(Icons.Filled.Check, mk.successText, mk.successBg, t("இன்று Day Out ஆச்சு ✓ · மறுபடி பார்", "Day Out done today ✓ · open again")) { nav.go(Screen.DayClose(start)) }
        }
        if (dayInDialog) DayInDialog(app, start) { dayInDialog = false }

        if (!s.raw["handed_over"].isNullOrBlank()) {
            val take = com.mks.store.ui.rememberHandoverReceive(app)
            MkCard(Modifier.fillMaxWidth(), color = mk.warningBg, shape = RoundedCornerShape(22.dp)) {
                Text(t("Data இன்னொரு phone-ல இருக்கு", "Data is on another phone"), color = mk.warningText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(t("திரும்ப வாங்கும் வரை இங்க பில் போடாதீங்க.", "Don't make bills here until you take it back."), color = mk.warningText, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.mks.store.ui.PillButton(t("📥 திரும்ப வாங்கு", "📥 Take back"), onClick = take, height = 44.dp, fontSize = 14, modifier = Modifier.weight(1f))
                    com.mks.store.ui.PillButton(t("மூடு", "Hide"), onClick = { scope.launch { app.repo.put("handed_over", "") } }, color = mk.card, textColor = mk.text, height = 44.dp, fontSize = 14, modifier = Modifier.weight(1f))
                }
            }
        }

        // Today
        MkCard(
            modifier = Modifier.fillMaxWidth().riseIn(),
            color = mk.primary, shape = RoundedCornerShape(26.dp), padding = 18.dp,
            onClick = { nav.go(Screen.Bills) }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("இன்றைய விற்பனை", "Today's sales"), color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(
                    t("$count பில்", "$count bills"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            MoneyCounter(sales, TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Black), Color.White)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mini(t("லாபம்", "Profit"), profit, Modifier.weight(1f))
                Mini(t("ரொக்கம்", "Cash"), cashIn, Modifier.weight(1f))
                Mini("UPI", upi, Modifier.weight(1f))
            }
        }

        // This week
        MkCard(Modifier.fillMaxWidth().riseIn(60), onClick = { nav.tab(Tab.REPORTS) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("இந்த வாரம்", "This week"), color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(t("லாபம் ", "Profit ") + Fmt.rupees(weekProfit), color = mk.successText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            val top = (days.maxOfOrNull { it.second } ?: 0L).coerceAtLeast(1L)
            Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                days.forEachIndexed { i, (ds, v) ->
                    val today = i == days.lastIndex
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        val frac = (v.toFloat() / top).coerceIn(0.04f, 1f)
                        Box(
                            Modifier.fillMaxWidth().height((70f * frac).dp).clip(RoundedCornerShape(8.dp))
                                .background(if (today) mk.primary else mk.primaryBg)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (today) t("இன்று", "Today") else dayShort(ds, t.ta),
                            color = if (today) mk.text else mk.sub, fontSize = 11.sp,
                            fontWeight = if (today) FontWeight.Bold else FontWeight.Normal, maxLines = 1
                        )
                    }
                }
            }
        }

        // Credit
        MkCard(Modifier.fillMaxWidth().riseIn(100), onClick = { nav.tab(Tab.CREDIT) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(t("கடன் வரவேண்டியது", "To receive"), color = mk.sub, fontSize = 13.sp)
                    MoneyCounter(receivable, TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold), mk.warningText)
                    Text(t("$recvCount பேர்", "$recvCount people"), color = mk.sub, fontSize = 12.sp)
                }
                Box(Modifier.width(1.dp).height(44.dp).background(mk.line))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("கொடுக்க வேண்டியது", "To pay"), color = mk.sub, fontSize = 13.sp)
                    MoneyCounter(payable, TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold), mk.dangerText)
                    Text(t("$payCount supplier", "$payCount suppliers"), color = mk.sub, fontSize = 12.sp)
                }
            }
            if (ageCounts.any { it > 0 }) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("பழைய கடன்:", "Old dues:"), color = mk.sub, fontSize = 12.sp)
                    if (ageCounts[0] > 0) AgeChip(7, t("7+ நாள் · ${ageCounts[0]}", "7+ days · ${ageCounts[0]}"))
                    if (ageCounts[1] > 0) AgeChip(15, t("15+ · ${ageCounts[1]}", "15+ · ${ageCounts[1]}"))
                    if (ageCounts[2] > 0) AgeChip(30, t("30+ · ${ageCounts[2]}", "30+ · ${ageCounts[2]}"))
                }
            }
        }

        // Only when something needs attention
        if (low.isNotEmpty()) {
            Alert(Icons.Filled.Warning, mk.warning, mk.warningBg, t("${low.size} பொருள் குறைவா இருக்கு", "${low.size} items running low")) { nav.go(Screen.Stock(lowOnly = true)) }
        }
        if (noPrice > 0) {
            Alert(Icons.Filled.LocalOffer, mk.primary, mk.primaryBg, t("$noPrice பொருளுக்கு விலை போடணும்", "$noPrice items need a price")) { nav.go(Screen.TodayPrice(missingOnly = true)) }
        }

        // Main action: bill (tap) or bill by voice (mic)
        Row(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(22.dp)).background(mk.primary),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).fillMaxHeight().bounceClick { nav.go(Screen.Billing()) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("பில் போடு", "New bill"), color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
            }
            Box(
                Modifier.padding(end = 10.dp).size(46.dp).clip(CircleShape).background(Color.White).bounceClick { nav.go(Screen.Billing(voice = true)) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Mic, contentDescription = t("பேசி பில் போடு", "Voice bill"), tint = mk.primary, modifier = Modifier.size(24.dp))
            }
        }

        // Buttons
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(Icons.Filled.ShoppingCart, t("சரக்கு வாங்கு", "Purchase"), mk.primary, Modifier.weight(1f)) { nav.go(Screen.Purchase) }
            QuickAction(Icons.Filled.LocalOffer, t("இன்றைய விலை", "Today's price"), mk.successText, Modifier.weight(1f)) { nav.go(Screen.TodayPrice()) }
            QuickAction(Icons.Filled.Person, t("கடன்", "Credit"), mk.warningText, Modifier.weight(1f)) { nav.tab(Tab.CREDIT) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(Icons.Filled.Inventory, "Stock", mk.primary, Modifier.weight(1f)) { nav.tab(Tab.STOCK) }
            QuickAction(Icons.Filled.BarChart, "Report", Color(0xFF7C3AED), Modifier.weight(1f)) { nav.tab(Tab.REPORTS) }
            QuickAction(Icons.Filled.Kitchen, t("வீட்டுக்கு", "Home use"), mk.sub, Modifier.weight(1f)) { nav.go(Screen.HomeUse) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(Icons.Filled.Payments, t("செலவு", "Expenses"), mk.dangerText, Modifier.weight(1f)) { nav.go(Screen.Expenses) }
            QuickAction(Icons.Filled.DeleteSweep, t("வீணானது", "Spoiled"), mk.warningText, Modifier.weight(1f)) { nav.go(Screen.Waste) }
            QuickAction(Icons.Filled.Checklist, t("வாங்க list", "To buy"), mk.primary, Modifier.weight(1f)) { nav.go(Screen.ToBuy) }
        }

        Spacer(Modifier.height(12.dp))
    }
}

private val taDays = listOf("ஞா", "தி", "செ", "பு", "வி", "வெ", "ச")
private val enDays = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")
private val taMonths = listOf("ஜனவரி", "பிப்ரவரி", "மார்ச்", "ஏப்ரல்", "மே", "ஜூன்", "ஜூலை", "ஆகஸ்ட்", "செப்டம்பர்", "அக்டோபர்", "நவம்பர்", "டிசம்பர்")
private val taDaysLong = listOf("ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி")

private fun dayShort(ms: Long, ta: Boolean): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    val d = c.get(java.util.Calendar.DAY_OF_WEEK) - 1
    return if (ta) taDays[d] else enDays[d]
}

private fun todayLabel(ta: Boolean): String {
    val c = java.util.Calendar.getInstance()
    return if (ta) taDaysLong[c.get(java.util.Calendar.DAY_OF_WEEK) - 1] + ", " + c.get(java.util.Calendar.DAY_OF_MONTH) + " " + taMonths[c.get(java.util.Calendar.MONTH)]
    else java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.ENGLISH).format(c.time)
}

@Composable
private fun Mini(label: String, value: Long, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(label, color = Color.White.copy(alpha = 0.88f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(Fmt.rupees(value), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

@Composable
private fun Alert(icon: ImageVector, tint: Color, bg: Color, text: String, onClick: () -> Unit) {
    val mk = LocalMk.current
    MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(20.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(text, color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = mk.sub)
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    val mk = LocalMk.current
    Column(
        modifier.height(92.dp).clip(RoundedCornerShape(20.dp)).background(mk.card).bounceClick(onClick = onClick).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = mk.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 16.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, overflow = TextOverflow.Ellipsis)
    }
}


/** Asked once per app start, so it doesn't nag after "later". */
private object DayInAsked { var done = false }

@Composable
private fun DayInDialog(app: MksApp, day: Long, onDone: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        app.db.dao().lastClosedBefore(day)?.let { if (it.countedPaise >= 0) text = Fmt.moneyInput(it.countedPaise) }
    }
    val v = com.mks.store.domain.Parse.money(text.ifBlank { "0" })
    com.mks.store.ui.MkDialog(onDone) {
        com.mks.store.ui.DialogTitle(t("Day In · கடை தொடக்கம்", "Day In · shop opens"))
        Text(t("கல்லாவில் இருக்கிற பணத்தை எண்ணிப் பார்த்து போடுங்க.", "Count the cash in the drawer and enter it."), color = mk.text, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        com.mks.store.ui.MkField(text, { text = it }, t("கல்லாவில் இருக்கிறது", "Cash in drawer"), keyboard = androidx.compose.ui.text.input.KeyboardType.Decimal, suffix = "₹")
        Label(t("நேத்து Day Out-ல எண்ணியது முன்னாடியே வந்திருக்கும். மாறியிருந்தா மாத்துங்க.", "Last Day Out count is filled in. Change it if different."))
        Spacer(Modifier.height(14.dp))
        com.mks.store.ui.PillButton("Day In", icon = Icons.Filled.Check, enabled = v != null, modifier = Modifier.fillMaxWidth(), onClick = {
            val a = v ?: return@PillButton
            scope.launch { app.repo.dayIn(day, a); onDone() }
        })
        Spacer(Modifier.height(8.dp))
        com.mks.store.ui.PillButton(t("பிறகு", "Later"), onClick = onDone, color = mk.card2, textColor = mk.text, modifier = Modifier.fillMaxWidth())
    }
}

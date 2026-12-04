package com.mks.store.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.DayClose
import com.mks.store.data.ItemStat
import com.mks.store.data.LedgerType
import com.mks.store.data.PartyType
import com.mks.store.data.Product
import com.mks.store.data.SpecialDay
import com.mks.store.data.UnitType
import com.mks.store.domain.Catalog
import com.mks.store.domain.Days
import com.mks.store.domain.Festivals
import com.mks.store.domain.Fmt
import com.mks.store.domain.Parse
import com.mks.store.ui.AppSettings
import com.mks.store.ui.ChipBtn
import com.mks.store.ui.DialogTitle
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkDialog
import com.mks.store.ui.MkField
import com.mks.store.ui.MksMark
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import com.mks.store.ui.Tx
import com.mks.store.ui.rememberFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The last day the shop was open before [today] (skips leave days, up to a week back). */
suspend fun lastWorkingDay(app: MksApp, today: Long): Long {
    var d = Days.addDays(today, -1)
    repeat(7) {
        if (app.db.dao().dayClose(d)?.leave != true) return d
        d = Days.addDays(d, -1)
    }
    return Days.addDays(today, -1)
}

/** "7:00 AM–10:00 AM, 4:00 PM–" */
fun sessionsText(d: DayClose): String =
    d.sessionList().joinToString(", ") { (o, c) -> Fmt.time(o) + "–" + (c?.let { Fmt.time(it) } ?: "") }

private fun dayName(ms: Long, ta: Boolean): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = ms }
    val ta7 = listOf("ஞாயிறு", "திங்கள்", "செவ்வாய்", "புதன்", "வியாழன்", "வெள்ளி", "சனி")
    val en7 = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val d = c.get(java.util.Calendar.DAY_OF_WEEK) - 1
    return (if (ta) ta7[d] else en7[d]) + ", " + Fmt.date(ms)
}

// ================================================================ Day In

@Composable
fun DayInScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = app.db.dao()
    val (today, tomorrow) = remember { Days.today() }
    val row by rememberFlow(initial = null as DayClose?) { dao.observeDayClose(today) }
    val oldOpen by rememberFlow(initial = null as DayClose?) { dao.observeOpenOldDay(today) }
    val custom by rememberFlow(initial = emptyList<SpecialDay>()) { dao.observeSpecialDays(today, Days.addDays(tomorrow, 1)) }
    val fixed = remember { Festivals.between(today, Days.addDays(tomorrow, 1)) }
    var cash by remember { mutableStateOf("") }
    var addDay by remember { mutableStateOf(false) }
    var prevDay by remember { mutableStateOf<Long?>(null) }

    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        dao.lastClosedBefore(today)?.let { if (it.countedPaise >= 0 && cash.isBlank()) cash = Fmt.moneyInput(it.countedPaise) }
        prevDay = lastWorkingDay(app, today)
    }
    val v = Parse.money(cash.ifBlank { "0" })
    val r = row
    val leave = r?.leave == true
    val done = r != null && !leave

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                MksMark(44.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Day In", color = mk.text, fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text(dayName(today, t.ta), color = mk.sub, fontSize = 14.sp)
                }
            }

            oldOpen?.let { od ->
                MkCard(Modifier.fillMaxWidth(), color = mk.dangerBg, shape = RoundedCornerShape(22.dp), onClick = { nav.go(Screen.DayClose(od.day)) }) {
                    Text(t("${Fmt.date(od.day)} Day Out பண்ணல", "${Fmt.date(od.day)} was not closed"), color = mk.dangerText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(t("முதல்ல அதை முடிங்க · தட்டுங்க", "Finish that first · tap here"), color = mk.dangerText, fontSize = 14.sp)
                }
            }

            // special days today / tomorrow
            val specials = fixed + custom.map { Festivals.Special(it.day, it.title, it.title, it.items, it.items) }
            for (f in specials) {
                MkCard(Modifier.fillMaxWidth(), color = mk.warningBg, shape = RoundedCornerShape(22.dp)) {
                    Text((if (f.day == today) t("இன்று ", "Today ") else t("நாளை ", "Tomorrow ")) + (if (t.ta) f.ta else f.en), color = mk.warningText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if ((if (t.ta) f.itemsTa else f.itemsEn).isNotBlank()) {
                        Text(t("இவை அதிகம் போகும்: ", "These sell more: ") + (if (t.ta) f.itemsTa else f.itemsEn), color = mk.warningText, fontSize = 14.sp)
                        Text(t("கொஞ்சம் கூட வாங்கிக்கோங்க.", "Buy a little extra."), color = mk.warningText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            when {
                leave -> MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), padding = 20.dp) {
                    Text("🌴 " + t("இன்று கடை லீவு", "Shop closed today"), color = mk.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(t("இன்று நினைவூட்டல் வராது.", "No reminders today."), color = mk.sub, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    PillButton(t("லீவு இல்ல, திறந்தாச்சு", "Not a leave, shop is open"), onClick = { scope.launch { app.repo.setLeave(today, false) } },
                        color = mk.primaryBg, textColor = mk.primary, modifier = Modifier.fillMaxWidth())
                }
                done && r!!.closedAt != null -> MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), padding = 20.dp) {
                    Text(t("இன்று முடிஞ்சது ✓", "Closed for now ✓"), color = mk.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(t("திறந்த நேரம்: ", "Open: ") + sessionsText(r), color = mk.sub, fontSize = 14.sp)
                    Text(t("Day Out-ல எண்ணியது ", "Counted at Day Out ") + Fmt.rupees(r.countedPaise.coerceAtLeast(0)), color = mk.sub, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    PillButton("🔓 " + t("மறுபடி Day In (கடை திற)", "Day In again (open shop)"), modifier = Modifier.fillMaxWidth(), onClick = {
                        scope.launch {
                            app.repo.dayIn(today, r.openingPaise)
                            nav.resetTo(listOf(Screen.Home))
                        }
                    })
                    Spacer(Modifier.height(6.dp))
                    Label(t("பார்க்க மட்டும்னா கீழ Dashboard போங்க. Entry போட மறுபடி Day In வேணும்.", "To only look, go to the dashboard below. Entries need Day In again."))
                }
                done -> MkCard(Modifier.fillMaxWidth(), color = mk.successBg, shape = RoundedCornerShape(26.dp), padding = 20.dp) {
                    Text("Day In ✓ " + Fmt.time(r!!.createdAt), color = mk.successText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(t("கல்லா ", "Drawer ") + Fmt.rupees(r.openingPaise) + " · " + sessionsText(r), color = mk.successText, fontSize = 15.sp)
                }
                else -> MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), padding = 20.dp) {
                    Text(t("கல்லாவில் எவ்வளவு இருக்கு?", "How much is in the drawer?"), color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(t("எண்ணிப் பார்த்து போடுங்க. நேத்து Day Out-ல எண்ணியது முன்னாடியே வந்திருக்கும்.", "Count and enter it. Last Day Out's count is filled in."), color = mk.sub, fontSize = 14.sp)
                    Spacer(Modifier.height(10.dp))
                    MkField(cash, { cash = it }, t("கல்லா பணம்", "Drawer cash"), keyboard = KeyboardType.Decimal, suffix = "₹")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigTile(Icons.Filled.ShoppingCart, t("இன்று வாங்க வேண்டியது", "To buy today"), Modifier.weight(1f)) { nav.go(Screen.BuyList(today)) }
                BigTile(Icons.Filled.History, t("நேற்று என்ன நடந்தது", "What happened yesterday"), Modifier.weight(1f)) {
                    nav.go(Screen.History(prevDay ?: Days.addDays(today, -1)))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!done && !leave) ChipBtn("🌴 " + t("இன்று லீவு", "Leave today")) { scope.launch { app.repo.setLeave(today, true); com.mks.store.work.Reminders.clear(ctx, com.mks.store.work.Reminders.OPEN_DAY_IN) } }
                ChipBtn("📅 " + t("சிறப்பு நாள் / லீவு குறி", "Mark special day / leave")) { addDay = true }
            }
            Spacer(Modifier.height(8.dp))
        }
        PillButton(
            if (done || leave) t("Dashboard பார்", "View dashboard") else "Day In",
            icon = if (done || leave) null else Icons.Filled.Check,
            enabled = done || leave || v != null, height = 64.dp, fontSize = 19,
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            onClick = {
                if (done || leave) { nav.resetTo(listOf(Screen.Home)); return@PillButton }
                val a = v ?: return@PillButton
                scope.launch {
                    app.repo.dayIn(today, a)
                    com.mks.store.work.Reminders.clear(ctx, com.mks.store.work.Reminders.OPEN_DAY_IN)
                    nav.resetTo(listOf(Screen.Home))
                }
            }
        )
    }
    if (addDay) SpecialDayDialog(app, today) { addDay = false }
}

@Composable
private fun BigTile(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val mk = LocalMk.current
    MkCard(modifier.height(110.dp), shape = RoundedCornerShape(24.dp), onClick = onClick) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(mk.primaryBg), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = mk.primary)
        }
        Spacer(Modifier.weight(1f))
        Text(label, color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 18.sp)
    }
}

/** Owner's own special day or a planned leave, on any date. */
@Composable
private fun SpecialDayDialog(app: MksApp, today: Long, onDone: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var day by remember { mutableStateOf(Days.addDays(today, 1)) }
    var title by remember { mutableStateOf("") }
    var items by remember { mutableStateOf("") }
    var leave by remember { mutableStateOf(false) }
    MkDialog(onDone) {
        DialogTitle(t("நாள் குறி", "Mark a day"))
        PillButton("📅 " + dayName(day, t.ta), onClick = {
            val c = java.util.Calendar.getInstance().apply { timeInMillis = day }
            android.app.DatePickerDialog(ctx, { _, y, m, d ->
                day = java.util.Calendar.getInstance().apply { clear(); set(y, m, d) }.timeInMillis
            }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        com.mks.store.ui.Segmented(listOf(t("சிறப்பு நாள்", "Special day"), t("லீவு", "Leave")), if (leave) 1 else 0, { leave = it == 1 })
        Spacer(Modifier.height(8.dp))
        if (!leave) {
            MkField(title, { title = it }, t("என்ன நாள்? (உதா: கோவில் திருவிழா)", "What day? (e.g. temple festival)"))
            Spacer(Modifier.height(8.dp))
            MkField(items, { items = it }, t("எது அதிகம் போகும்? (விருப்பம்)", "What sells more? (optional)"))
        } else Label(t("அன்னைக்கு நினைவூட்டல் வராது.", "No reminders that day."))
        Spacer(Modifier.height(12.dp))
        PillButton(t("சேமி", "Save"), enabled = leave || title.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                if (leave) app.repo.setLeave(day, true)
                else app.db.dao().putSpecialDay(SpecialDay(day, title.trim(), items.trim()))
                onDone()
            }
        })
    }
}

// ================================================================ Buy list

private data class BuyGroup(val key: String, val ta: String, val en: String)

private val buyGroups = listOf(
    BuyGroup("MILK", "பால் & தயிர்", "Milk & curd"),
    BuyGroup("VEG", "காய்கறி", "Vegetables"),
    BuyGroup("GROCERY", "மளிகை", "Grocery"),
    BuyGroup("OTHER", "மற்றவை", "Others")
)

/** Which list an item goes in. Fruit is left out for now. */
private fun groupOf(p: Product): String? = when (p.category) {
    Catalog.MILK -> "MILK"
    Catalog.VEG -> "VEG"
    Catalog.FRUIT -> null
    Catalog.SOAP, Catalog.SNACK, Catalog.HOME -> "OTHER"
    else -> "GROCERY"
}

private fun bigUnit(p: Product) = if (p.unitType == UnitType.PIECE) 1L else 1000L
private fun unitWord(p: Product, t: Tx) = when (p.unitType) { UnitType.WEIGHT -> "kg"; UnitType.VOLUME -> "L"; else -> t("எண்ணம்", "pcs") }

@Composable
fun BuyListScreen(app: MksApp, s: AppSettings, nav: Nav, day: Long) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val dao = app.db.dao()
    var source by remember { mutableStateOf<Long?>(null) }
    var lines by remember { mutableStateOf<List<Triple<Product, Long, Long>>>(emptyList()) } // product, sold, suggest
    val qty = remember { mutableStateMapOf<Long, String>() }
    val products by app.products.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(0) }
    var pick by remember { mutableStateOf(false) }

    LaunchedEffect(products.size) {
        val src = source ?: lastWorkingDay(app, day).also { source = it }
        val sold = dao.observeItemStats(src, Days.addDays(src, 1)).first().associate { it.productId to it.qty }
        val list = products.mapNotNull { p ->
            val g = groupOf(p) ?: return@mapNotNull null
            val q = sold[p.id] ?: 0L
            val suggest = if (g == "GROCERY" || g == "OTHER") (q - maxOf(p.currentStock, 0L)).coerceAtLeast(0L) else q
            if (suggest <= 0 && !qty.containsKey(p.id)) null else Triple(p, q, suggest)
        }
        lines = list
        for ((p, _, sg) in list) if (!qty.containsKey(p.id)) qty[p.id] = Fmt.moneyInput(sg * 100 / bigUnit(p)).ifBlank { "0" }
    }

    val g = buyGroups[tab]
    val shown = lines.filter { groupOf(it.first) == g.key }

    fun textFor(group: BuyGroup): String {
        val rows = lines.filter { groupOf(it.first) == group.key }.mapNotNull { (p, _, _) ->
            val q = qty[p.id].orEmpty()
            if ((Parse.decimal(q, 1000) ?: 0L) <= 0L) null else "${displayName(p, t.ta)} — $q ${unitWord(p, t)}"
        }
        return "🛒 ${s.shopName} — ${t(group.ta, group.en)} (${Fmt.date(day)})\n" + rows.mapIndexed { i, r -> "${i + 1}. $r" }.joinToString("\n")
    }

    Column(Modifier.fillMaxSize()) {
        Header(t("இன்று வாங்க வேண்டியது", "To buy today"), onBack = { nav.back() },
            subtitle = source?.let { t("${Fmt.date(it)} வித்ததை வச்சு", "Based on ${Fmt.date(it)} sales") })
        com.mks.store.ui.Segmented(buyGroups.map { t(it.ta, it.en) }, tab, { tab = it }, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(t("அளவு ஒரு யோசனை மட்டும் தான். உங்க விருப்பப்படி மாத்துங்க.", "Quantities are only a suggestion. Change them as you like."))
            if (shown.isEmpty()) Label(t("இந்த list-ல எதுவும் இல்ல. கீழ சேர்க்கலாம்.", "Nothing in this list. You can add below."))
            for ((p, sold, _) in shown) {
                MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(displayName(p, t.ta), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t("நேத்து வித்தது ", "Sold ") + Fmt.qty(sold, p.unitType) + t(" · இருப்பு ", " · stock ") + Fmt.qty(p.currentStock, p.unitType), color = mk.sub, fontSize = 13.sp)
                        }
                        Box(Modifier.width(112.dp)) {
                            MkField(qty[p.id].orEmpty(), { qty[p.id] = it }, "", keyboard = KeyboardType.Decimal, suffix = unitWord(p, t))
                        }
                    }
                }
            }
            PillButton(t("பொருள் சேர்", "Add item"), onClick = { pick = true }, color = mk.primaryBg, textColor = mk.primary, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(t("WhatsApp", "WhatsApp"), icon = Icons.AutoMirrored.Filled.Send, modifier = Modifier.weight(1f), fontSize = 15, onClick = {
                try {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, textFor(g)), null))
                } catch (_: Exception) { }
            })
            PillButton("PDF", color = mk.card2, textColor = mk.text, modifier = Modifier.weight(1f), fontSize = 15, onClick = {
                try {
                    val f = com.mks.store.ui.ListPdf.write(ctx, "MKS_${g.key.lowercase()}_" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ENGLISH).format(java.util.Date(day)), textFor(g))
                    com.mks.store.ui.ListPdf.share(ctx, f)
                } catch (_: Exception) { }
            })
        }
    }
    if (pick) ProductPickerDialog(app, onPick = { p ->
        pick = false
        if (lines.none { it.first.id == p.id } && groupOf(p) != null) {
            lines = lines + Triple(p, 0L, bigUnit(p))
            qty[p.id] = "1"
            tab = buyGroups.indexOfFirst { it.key == groupOf(p) }.coerceAtLeast(0)
        }
    }, onDismiss = { pick = false })
}

// ================================================================ Yesterday in detail

@Composable
fun HistoryScreen(app: MksApp, s: AppSettings, nav: Nav, day: Long) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    var r by remember { mutableStateOf<com.mks.store.ui.DayReport?>(null) }
    var cats by remember { mutableStateOf<Map<String, List<ItemStat>>>(emptyMap()) }
    var dc by remember { mutableStateOf<DayClose?>(null) }
    LaunchedEffect(day) {
        val rep = com.mks.store.ui.collectDayReport(app, day)
        val byId = app.db.dao().allProducts().associateBy { it.id }
        cats = rep.items.groupBy { byId[it.productId]?.category?.ifBlank { null } ?: t("மற்றவை", "Other") }
        dc = app.db.dao().dayClose(day)
        r = rep
    }
    Column(Modifier.fillMaxSize()) {
        Header(t("அன்று என்ன நடந்தது", "What happened"), onBack = { nav.back() }, subtitle = dayName(day, t.ta)) {
            com.mks.store.ui.IconBtn(Icons.Filled.CalendarMonth, t("வேற நாள்", "Other day"), {
                val c = java.util.Calendar.getInstance().apply { timeInMillis = day }
                android.app.DatePickerDialog(ctx, { _, y, m, d ->
                    nav.back(); nav.go(Screen.History(java.util.Calendar.getInstance().apply { clear(); set(y, m, d) }.timeInMillis))
                }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).show()
            })
        }
        val rep = r
        if (rep == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (dc?.leave == true) Label("🌴 " + t("அன்று லீவு", "Leave that day"))
            Block(t("சுருக்கம்", "Summary")) {
                Line(t("விற்பனை (${rep.bills} பில்)", "Sales (${rep.bills} bills)"), Fmt.rupees(rep.sales))
                Line(t("ரொக்கம் / UPI", "Cash / UPI"), Fmt.rupees(rep.cash) + " / " + Fmt.rupees(rep.upi))
                Line(t("நிகர லாபம்", "Net profit"), Fmt.rupees(rep.profit), mk.successText)
                dc?.takeIf { it.closedAt != null }?.let { d ->
                    val diff = d.countedPaise - d.expectedPaise
                    Line(t("கல்லா", "Drawer"), if (diff == 0L) t("சரி ✓", "OK ✓") else (if (diff < 0) t("குறைவு ", "Short ") else t("கூடுதல் ", "Extra ")) + Fmt.rupees(kotlin.math.abs(diff)),
                        if (diff == 0L) mk.successText else mk.dangerText)
                } ?: Line(t("கல்லா", "Drawer"), t("Day Out பண்ணல", "Not closed"), mk.dangerText)
            }
            Block(t("வகை வாரியா விற்பனை", "Sales by category")) {
                if (cats.isEmpty()) Label(t("விற்பனை இல்ல", "No sales"))
                for ((cat, list) in cats.entries.sortedByDescending { e -> e.value.sumOf { it.sales } }) {
                    Text(cat + " · " + Fmt.rupees(list.sumOf { it.sales }) + t(" · லாபம் ", " · profit ") + Fmt.rupees(list.sumOf { it.margin }),
                        color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                    for (st in list) Text(
                        "   " + st.name + " · " + t("${st.bills} பேர்", "${st.bills} bills") + " · " + Fmt.qty(st.qty, st.unitType) + " · " + Fmt.rupees(st.sales) + " · " + Fmt.rupees(st.margin),
                        color = mk.sub, fontSize = 13.sp
                    )
                }
            }
            val owing = rep.dueCustomers.map { it.name }.toSet()
            Block(t("கடன் கொடுத்தது (customer)", "Credit given (customers)")) { LedgerList(rep, PartyType.CUSTOMER, LedgerType.CREDIT, null) }
            Block(t("கடன் வசூல் (customer கட்டினது)", "Collected (customers paid)")) { LedgerList(rep, PartyType.CUSTOMER, LedgerType.PAYMENT, owing) }
            Block(t("Supplier-கிட்ட கடனுக்கு வாங்கினது", "Bought on credit (suppliers)")) { LedgerList(rep, PartyType.SUPPLIER, LedgerType.CREDIT, null) }
            Block(t("Supplier-க்கு நாம கொடுத்தது", "We paid suppliers")) { LedgerList(rep, PartyType.SUPPLIER, LedgerType.PAYMENT, null) }
            Block(t("செலவு · வீணானது · வீட்டுக்கு", "Expenses · spoiled · home")) {
                if (rep.expenseList.isEmpty() && rep.wasteList.isEmpty() && rep.homeList.isEmpty()) Label(t("இல்ல", "None"))
                for (x in rep.expenseList) Line(t("செலவு", "Expense") + (if (x.note.isNotBlank()) " · " + x.note else ""), Fmt.rupees(x.amountPaise))
                for (w in rep.wasteList) Line(t("வீணானது · ", "Spoiled · ") + w.name + " " + w.qty, Fmt.rupees(w.value))
                for (h in rep.homeList) Line(t("வீட்டுக்கு · ", "Home · ") + h.name + " " + h.qty, Fmt.rupees(h.value))
            }
            Spacer(Modifier.height(4.dp))
        }
        PillButton(t("முழு PDF அனுப்பு", "Send full PDF"), icon = Icons.AutoMirrored.Filled.Send, modifier = Modifier.fillMaxWidth().padding(16.dp), onClick = {
            try {
                val f = com.mks.store.ui.DayReportPdf.write(ctx, com.mks.store.ui.shopInfo(s), rep, dc?.countedPaise?.takeIf { it >= 0 }, t.ta)
                com.mks.store.ui.DayReportPdf.sendWhatsApp(ctx, f, s.raw["owner_phone"].orEmpty(), s.shopName + " · " + Fmt.date(day))
            } catch (_: Exception) { }
        })
    }
}

@Composable
private fun Block(title: String, content: @Composable ColumnScope.() -> Unit) {
    val mk = LocalMk.current
    MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(24.dp)) {
        Text(title, color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        HorizontalDivider(color = mk.line)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun Line(label: String, value: String, color: androidx.compose.ui.graphics.Color? = null) {
    val mk = LocalMk.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = mk.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = color ?: mk.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LedgerList(rep: com.mks.store.ui.DayReport, partyType: String, type: String, stillOwing: Set<String>?) {
    val t = LocalTx.current
    val mk = LocalMk.current
    val rows = rep.ledger.filter { it.partyType == partyType && it.type == type }
    if (rows.isEmpty()) { Label(t("இல்ல", "None")); return }
    for (l in rows) {
        val cleared = stillOwing != null && l.name !in stillOwing
        Line(l.name + " · " + Fmt.time(l.createdAt) + if (cleared) t(" · முழுசா முடிச்சாங்க ✓", " · fully cleared ✓") else "",
            Fmt.rupees(kotlin.math.abs(l.amount)), if (cleared) mk.successText else null)
    }
    Line(t("மொத்தம்", "Total"), Fmt.rupees(rows.sumOf { kotlin.math.abs(it.amount) }))
}

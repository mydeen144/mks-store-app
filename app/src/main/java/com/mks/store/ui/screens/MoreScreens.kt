package com.mks.store.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.Expense
import com.mks.store.data.PartyType
import com.mks.store.data.Product
import com.mks.store.data.UnitType
import com.mks.store.domain.Accounts
import com.mks.store.domain.Days
import com.mks.store.domain.Fmt
import com.mks.store.domain.Parse
import com.mks.store.ui.AppSettings
import com.mks.store.ui.ChipBtn
import com.mks.store.ui.EmptyState
import com.mks.store.ui.Header
import com.mks.store.ui.IconBtn
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkField
import com.mks.store.ui.MoneyCounter
import com.mks.store.ui.Nav
import com.mks.store.ui.Screen
import com.mks.store.ui.PillButton
import com.mks.store.ui.Tx
import com.mks.store.ui.UndoState
import com.mks.store.ui.rememberFlow
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Expenses

private data class Cat(val key: String, val ta: String, val en: String, val words: List<String>)

private val cats = listOf(
    Cat("RENT", "வாடகை", "Rent", listOf("வாடகை", "rent", "vadagai")),
    Cat("POWER", "கரண்ட்", "Electricity", listOf("கரண்ட்", "கரெண்ட்", "மின்", "current", "eb", "electricity")),
    Cat("TRANSPORT", "போக்குவரத்து", "Transport", listOf("ஆட்டோ", "வண்டி", "பெட்ரோல்", "போக்குவரத்து", "auto", "petrol", "transport", "lorry", "லாரி")),
    Cat("WAGES", "சம்பளம்", "Wages", listOf("சம்பளம்", "கூலி", "salary", "wages", "coolie")),
    Cat("TEA", "டீ / சாப்பாடு", "Tea / food", listOf("டீ", "காபி", "சாப்பாடு", "tea", "coffee", "food")),
    Cat("OTHER", "மற்றவை", "Other", emptyList())
)

private fun catLabel(key: String, t: Tx) = cats.firstOrNull { it.key == key }?.let { t(it.ta, it.en) } ?: key

@Composable
fun ExpensesScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val month = remember { Days.month() }
    val list by rememberFlow(initial = emptyList<Expense>()) { app.db.dao().observeExpenses(month.first, month.second) }
    var cat by remember { mutableStateOf("OTHER") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    // "கரண்ட் பில் 850" -> Electricity ₹850
    val listen = rememberVoice { heard ->
        val text = heard.firstOrNull().orEmpty()
        val low = text.lowercase()
        cats.firstOrNull { c -> c.words.any { low.contains(it) } }?.let { cat = it.key }
        Regex("(\\d+(?:\\.\\d+)?)").find(text.replace(",", ""))?.let { amount = it.groupValues[1] }
        note = text
    }
    val v = Parse.money(amount)
    var upiPaid by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Header(t("கடை செலவு", "Shop expenses"), onBack = { nav.back() }, subtitle = t("லாபத்துல இருந்து கழியும்", "Comes off the profit")) {
            IconBtn(Icons.Filled.Mic, t("பேசு", "Speak"), { listen() }, tint = mk.onPrimary, bg = mk.primary)
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in cats) ChipBtn(t(c.ta, c.en), selected = cat == c.key) { cat = c.key }
                }
                Spacer(Modifier.height(10.dp))
                MkField(amount, { amount = it }, t("தொகை", "Amount"), keyboard = KeyboardType.Decimal, suffix = "₹")
                Spacer(Modifier.height(8.dp))
                MkField(note, { note = it }, t("குறிப்பு (விருப்பம்)", "Note (optional)"))
                Spacer(Modifier.height(8.dp))
                com.mks.store.ui.Segmented(listOf(t("💵 கல்லாவுல இருந்து", "💵 From drawer"), "📱 UPI"), if (upiPaid) 1 else 0, { upiPaid = it == 1 })
                Spacer(Modifier.height(10.dp))
                PillButton(t("சேமி", "Save"), icon = Icons.Filled.Check, enabled = v != null && v > 0, modifier = Modifier.fillMaxWidth(), onClick = {
                    val a = v ?: return@PillButton
                    scope.launch {
                        app.repo.addExpense(cat, a, note, upiPaid)
                        amount = ""; note = ""
                        Toast.makeText(ctx, t("சேமிச்சாச்சு", "Saved"), Toast.LENGTH_SHORT).show()
                    }
                })
                Spacer(Modifier.height(12.dp))
                Label(t("இந்த மாதம் · ", "This month · ") + Fmt.rupees(list.sumOf { it.amountPaise }))
            }
            if (list.isEmpty()) item { EmptyState(t("இந்த மாதம் செலவு இல்ல", "No expenses this month"), " ") }
            items(list, key = { it.id }) { x ->
                MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(catLabel(x.category, t), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Label(Fmt.dateTime(x.createdAt) + if (x.note.isNotBlank()) " · " + x.note else "")
                        }
                        Text(Fmt.rupees(x.amountPaise), color = mk.dangerText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        IconBtn(Icons.Filled.Delete, t("நீக்கு", "Delete"), {
                            scope.launch {
                                val gone = app.repo.deleteExpense(x.id)
                                if (gone != null) UndoState.show(t("செலவு நீக்கியாச்சு", "Expense deleted")) { app.repo.restoreExpense(gone) }
                            }
                        }, tint = mk.dangerText, bg = mk.dangerBg, size = 40.dp)
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

// ---------------------------------------------------------------- To-buy list

@Composable
fun ToBuyScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val low by rememberFlow(s.lowPct, initial = emptyList<Product>()) { app.db.dao().observeLowStock(s.lowPct) }
    val all by app.products.collectAsStateWithLifecycle()
    // productId -> quantity text (in kg / L / pcs)
    val qty = remember { mutableStateMapOf<Long, String>() }
    val off = remember { mutableStateMapOf<Long, Boolean>() }
    val extra = remember { mutableStateMapOf<Long, Boolean>() }
    var pick by remember { mutableStateOf(false) }
    var pickSupplier by remember { mutableStateOf(false) }

    fun big(p: Product) = if (p.unitType == UnitType.PIECE) 1L else 1000L
    fun suggest(p: Product): String {
        val need = maxOf(p.minStock * 2 - p.currentStock, p.minStock, big(p))
        return Fmt.moneyInput(need * 100 / big(p)).ifBlank { "1" }
    }
    val rows = (low + all.filter { extra[it.id] == true && low.none { l -> l.id == it.id } })
    LaunchedEffect(rows.size) { for (p in rows) if (!qty.containsKey(p.id)) qty[p.id] = suggest(p) }

    fun listText(): String {
        val chosen = rows.filter { off[it.id] != true }
        val lines = chosen.mapIndexed { i, p ->
            val q = qty[p.id].orEmpty().ifBlank { "1" }
            val unit = when (p.unitType) { UnitType.WEIGHT -> "kg"; UnitType.VOLUME -> "L"; else -> t("எண்ணம்", "pcs") }
            "${i + 1}. ${displayName(p, t.ta)} — $q $unit"
        }
        return "🛒 ${s.shopName} — " + t("வாங்க வேண்டியது", "To buy") + " (" + Fmt.date(System.currentTimeMillis()) + ")\n" + lines.joinToString("\n")
    }

    Column(Modifier.fillMaxSize()) {
        Header(t("வாங்க வேண்டிய list", "To-buy list"), onBack = { nav.back() }, subtitle = t("குறைவா இருக்கிறது தானா வரும்", "Low items come in by themselves"))
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (rows.isEmpty()) item {
                EmptyState(
                    t("எதுவும் குறைவா இல்ல", "Nothing is low"),
                    t("Stock-ல பொருளுக்கு \"alert அளவு\" வச்சா இங்க தானா வரும். கீழ பொருள் சேர்க்கலாம்.", "Set a low-stock alert on items and they appear here. You can add items below.")
                )
            }
            items(rows, key = { it.id }) { p ->
                MkCard(Modifier.fillMaxWidth(), padding = 10.dp, shape = RoundedCornerShape(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = off[p.id] != true, onCheckedChange = { off[p.id] = !it })
                        Column(Modifier.weight(1f)) {
                            Text(displayName(p, t.ta), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Label(t("இருப்பு ", "In stock ") + Fmt.qty(p.currentStock, p.unitType))
                        }
                        Box(Modifier.width(110.dp)) {
                            MkField(qty[p.id].orEmpty(), { qty[p.id] = it }, "", keyboard = KeyboardType.Decimal,
                                suffix = when (p.unitType) { UnitType.WEIGHT -> "kg"; UnitType.VOLUME -> "L"; else -> "pcs" })
                        }
                    }
                }
            }
            item {
                PillButton(t("பொருள் சேர்", "Add item"), onClick = { pick = true }, icon = Icons.Filled.Add, color = mk.primaryBg, textColor = mk.primary, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
            }
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(t("Supplier-க்கு", "To supplier"), onClick = { pickSupplier = true }, icon = Icons.AutoMirrored.Filled.Send,
                enabled = rows.any { off[it.id] != true }, modifier = Modifier.weight(1f), fontSize = 15)
            PillButton(t("Share", "Share"), onClick = {
                try {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, listText()), null))
                } catch (_: Exception) { }
            }, enabled = rows.any { off[it.id] != true }, color = mk.card2, textColor = mk.text, modifier = Modifier.weight(1f), fontSize = 15)
        }
    }
    if (pick) ProductPickerDialog(app, onPick = { extra[it.id] = true; off[it.id] = false; pick = false }, onDismiss = { pick = false })
    if (pickSupplier) PartyPickerDialog(app, PartyType.SUPPLIER, onPick = { sup ->
        pickSupplier = false
        if (sup.phone.isBlank() || !openWhatsApp(ctx, sup.phone, listText())) {
            try {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, listText()), null))
            } catch (_: Exception) { }
        }
    }, onDismiss = { pickSupplier = false })
}

// ---------------------------------------------------------------- Day close + daily report

fun dailyReportText(
    t: Tx, shop: String, day: Long, sales: Long, bills: Int, profit: Long, cash: Long, upi: Long,
    creditGiven: Long, collected: Long, expenses: Long, waste: Long, homeUse: Long, expected: Long?, counted: Long?
): String {
    val sb = StringBuilder()
    sb.append("📊 $shop — ").append(t("இன்றைய கணக்கு", "Day report")).append(" (").append(Fmt.date(day)).append(")\n")
    sb.append(t("விற்பனை", "Sales")).append(": ").append(Fmt.rupees(sales)).append(" · ").append(t("$bills பில்", "$bills bills")).append('\n')
    sb.append(t("லாபம்", "Profit")).append(": ").append(Fmt.rupees(profit)).append('\n')
    sb.append(t("ரொக்கம்", "Cash")).append(": ").append(Fmt.rupees(cash)).append(" · UPI: ").append(Fmt.rupees(upi)).append('\n')
    sb.append(t("கடன் போனது", "Credit given")).append(": ").append(Fmt.rupees(creditGiven)).append(" · ")
        .append(t("கடன் வசூல்", "Collected")).append(": ").append(Fmt.rupees(collected)).append('\n')
    if (expenses > 0) sb.append(t("செலவு", "Expenses")).append(": ").append(Fmt.rupees(expenses)).append('\n')
    if (waste > 0) sb.append(t("வீணானது", "Spoiled")).append(": ").append(Fmt.rupees(waste)).append('\n')
    if (homeUse > 0) sb.append(t("வீட்டுக்கு", "Home use")).append(": ").append(Fmt.rupees(homeUse)).append('\n')
    if (expected != null && counted != null) {
        sb.append(t("கல்லாவில் இருக்கணும்", "Drawer should have")).append(": ").append(Fmt.rupees(expected)).append('\n')
        sb.append(t("எண்ணியது", "Counted")).append(": ").append(Fmt.rupees(counted))
        val d = counted - expected
        if (d != 0L) sb.append(" (").append(if (d < 0) t("குறைவு ", "short ") else t("கூடுதல் ", "extra ")).append(Fmt.rupees(kotlin.math.abs(d))).append(')')
        sb.append('\n')
    }
    return sb.toString().trimEnd()
}

@Composable
fun DayCloseScreen(app: MksApp, s: AppSettings, nav: Nav, day: Long) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = app.db.dao()
    var refresh by remember { mutableStateOf(0) }
    var r by remember { mutableStateOf<com.mks.store.ui.DayReport?>(null) }
    val closed by rememberFlow(day, initial = null as com.mks.store.data.DayClose?) { dao.observeDayClose(day) }
    var opening by remember { mutableStateOf<String?>(null) }
    var counted by remember { mutableStateOf("") }
    var markEmpty by remember { mutableStateOf(false) }
    var sendFile by remember { mutableStateOf<java.io.File?>(null) }
    var busy by remember { mutableStateOf(false) }
    var goDayIn by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }

    LaunchedEffect(refresh) {
        val rep = com.mks.store.ui.collectDayReport(app, day)
        r = rep
        if (opening == null) opening = Fmt.moneyInput(rep.opening)
        dao.dayClose(day)?.takeIf { it.closedAt != null && counted.isBlank() }?.let { counted = Fmt.moneyInput(it.countedPaise) }
    }
    val rep = r
    val open = Parse.money(opening.orEmpty()) ?: 0L
    val expected = rep?.let { it.expected - it.opening + open } ?: 0L
    val count = Parse.money(counted)
    val isToday = day == Days.today().first

    fun makePdf(): java.io.File? = rep?.let { com.mks.store.ui.DayReportPdf.write(ctx, com.mks.store.ui.shopInfo(s), it.copy(opening = open, expected = expected), count, t.ta) }

    Column(Modifier.fillMaxSize()) {
        Header("Day Out", onBack = { nav.back() }, subtitle = Fmt.date(day) + (closed?.let { " · " + sessionsText(it) } ?: ""))
        if (rep == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator() }
        } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label(t("எல்லாம் சரியா இருக்கான்னு பாருங்க. ஏதாவது விட்டுப்போயிருந்தா \"சேர்\" தட்டி சேர்த்துட்டு, கடைசில Day Out பண்ணுங்க.",
                "Check everything. If something is missing, add it with the buttons, then do Day Out at the end."))

            // 1. Drawer
            Section(t("1. கல்லா (ரொக்கம்)", "1. Cash drawer")) {
                MkField(opening.orEmpty(), { opening = it }, t("Day In-ல இருந்தது", "At Day In"), keyboard = KeyboardType.Decimal, suffix = "₹")
                Spacer(Modifier.height(6.dp))
                ReportLine(t("+ பில் ரொக்கம்", "+ Cash from bills"), rep.cash)
                ReportLine(t("+ கடன் வசூல் (ரொக்கம்)", "+ Credit collected (cash)"), rep.collectedCash)
                ReportLine(t("− சரக்குக்கு கொடுத்தது (ரொக்கம்)", "− Paid for stock (cash)"), rep.purchasePaid + rep.supplierPaidCash)
                ReportLine(t("− செலவு (ரொக்கம்)", "− Expenses (cash)"), rep.expensesCash)
                if (rep.varavuCash != 0L) ReportLine(t("± சில்லறை வரவு", "± வரவு cash"), rep.varavuCash)
                if (rep.ownMoney != 0L) ReportLine(t("± சொந்த பணம் (எடுத்தது / போட்டது)", "± Owner's money in / out"), rep.ownMoney)
                Text(t("+ சொந்த பணம் / எடுத்தது பதிய", "+ Record owner's money in / out"), color = mk.primary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { nav.go(Screen.CashMoves) }.padding(vertical = 4.dp))
                if (rep.varavuList.isNotEmpty()) Label(t("நாம கொடுக்க வேண்டிய வரவு: ", "வரவு we hold: ") + Fmt.rupees(rep.varavuList.sumOf { it.amount }) + " · " + t("${rep.varavuList.size} பேர்", "${rep.varavuList.size} people"))
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = mk.line)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("இருக்கணும்", "Should be"), color = mk.sub, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text(Fmt.rupees(expected), color = mk.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Label("UPI " + Fmt.rupees(rep.upi) + t(" வங்கிக்கு போயிருக்கு", " went to the bank"))
                Spacer(Modifier.height(8.dp))
                MkField(counted, { counted = it }, t("இப்போ கல்லாவில் எண்ணியது", "Counted now"), keyboard = KeyboardType.Decimal, suffix = "₹")
                if (count != null) {
                    val d = count - expected
                    Text(
                        when { d == 0L -> "✓ " + t("சரியா இருக்கு", "Matches"); d < 0 -> t("குறைவு ", "Short ") + Fmt.rupees(-d); else -> t("கூடுதல் ", "Extra ") + Fmt.rupees(d) },
                        color = if (d == 0L) mk.successText else if (d < 0) mk.dangerText else mk.warningText, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    if (d != 0L) Label(t("வித்தியாசம் இருந்தா: விட்டுப்போன செலவு, கடன் வசூல், சரக்கு பணம் இருக்கான்னு கீழ பாருங்க.", "If it differs, check below for a missed expense, collection or stock payment."))
                }
            }

            // The three numbers that matter; the rest on demand
            MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(24.dp)) {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(t("விற்பனை", "Sales"), color = mk.sub, fontSize = 13.sp)
                        Text(Fmt.rupees(rep.sales), color = mk.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(t("${rep.bills} பில்", "${rep.bills} bills"), color = mk.sub, fontSize = 12.sp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(t("நிகர லாபம்", "Net profit"), color = mk.sub, fontSize = 13.sp)
                        Text(Fmt.rupees(rep.profit), color = mk.successText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(t("கடன் போனது ", "Credit ") + Fmt.rupees(rep.creditGiven), color = mk.sub, fontSize = 12.sp)
                    }
                }
            }
            PillButton(if (full) t("▲ சுருக்கமா காட்டு", "▲ Show less") else t("▼ முழு விவரம் பார் / சேர்", "▼ Full details / add missing"),
                onClick = { full = !full }, color = mk.card, textColor = mk.primary, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
            if (full) {
            // 2. Summary + profit
            Section(t("2. விற்பனை & லாபம்", "2. Sales & profit")) {
                ReportLine(t("விற்பனை (${rep.bills} பில்)", "Sales (${rep.bills} bills)"), rep.sales)
                ReportLine(t("ரொக்கம் / UPI", "Cash / UPI"), null, Fmt.rupees(rep.cash) + " / " + Fmt.rupees(rep.upi))
                if (rep.discount > 0) ReportLine(t("தள்ளுபடி", "Discounts"), -rep.discount)
                if (rep.returns > 0) ReportLine(t("திரும்ப வந்தது", "Returns"), -rep.returns)
                ReportLine(t("பொருள் லாபம்", "Item margin"), rep.margin)
                ReportLine(t("− வீட்டுக்கு / வீணானது / செலவு", "− Home / spoiled / expenses"), -(rep.homeUse + rep.waste + rep.expenses))
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = mk.line)
                Row { Text(t("நிகர லாபம்", "Net profit"), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text(Fmt.rupees(rep.profit), color = mk.successText, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(8.dp))
                SmallBtn(t("பில்கள் பார் / மாற்று", "See / fix bills")) { nav.go(com.mks.store.ui.Screen.Bills) }
            }

            // 3. Item by item
            Section(t("3. ஒவ்வொரு பொருளும் (பில் · அளவு · விற்பனை · லாபம்)", "3. Each item (bills · qty · sales · profit)")) {
                if (rep.items.isEmpty()) Label(t("இன்று விற்பனை இல்ல", "No sales today"))
                for (st in rep.items) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(st.name, color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t("${st.bills} பேர் · ", "${st.bills} bills · ") + Fmt.qty(st.qty, st.unitType) + " · " + Fmt.rupees(st.sales), color = mk.sub, fontSize = 13.sp)
                        }
                        Text(Fmt.rupees(st.margin), color = if (st.margin >= 0) mk.successText else mk.dangerText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 4. Credit
            Section(t("4. கடன்", "4. Credit")) {
                ReportLine(t("இன்று கடன் போனது", "Credit given today"), rep.creditGiven)
                ReportLine(t("இன்று வசூல்", "Collected today"), rep.collected)
                for (l in rep.ledger) {
                    Text("• " + l.name + " · " + Fmt.time(l.createdAt) + " · " + (if (l.amount > 0) "+" else "−") + Fmt.rupees(kotlin.math.abs(l.amount)), color = mk.sub, fontSize = 13.sp)
                }
                HorizontalDivider(Modifier.padding(vertical = 6.dp), color = mk.line)
                ReportLine(t("வர வேண்டியது (${rep.dueCustomers.size} பேர்)", "To receive (${rep.dueCustomers.size})"), rep.dueCustomers.sumOf { it.amount })
                for (d in rep.dueCustomers.take(8)) Text("• " + d.name + " · " + t("${d.days} நாள்", "${d.days} days") + " · " + Fmt.rupees(d.amount), color = mk.sub, fontSize = 13.sp)
                if (rep.dueCustomers.size > 8) Label(t("…மீதி PDF-ல", "…rest in the PDF"))
                ReportLine(t("கொடுக்க வேண்டியது", "To pay suppliers"), rep.dueSuppliers.sumOf { it.amount })
                Spacer(Modifier.height(8.dp))
                SmallBtn(t("கடன் / வசூல் சேர்", "Add credit / payment")) { nav.go(com.mks.store.ui.Screen.Credit) }
            }

            // 5. Money out
            Section(t("5. செலவு · வீணானது · வீட்டுக்கு · சரக்கு", "5. Expenses · spoiled · home · stock")) {
                ReportLine(t("செலவு", "Expenses"), rep.expenses)
                ReportLine(t("வீணானது", "Spoiled"), rep.waste)
                ReportLine(t("வீட்டுக்கு", "Home use"), rep.homeUse)
                ReportLine(t("சரக்கு வாங்கினது", "Stock bought"), rep.purchases)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallBtn(t("+ செலவு", "+ Expense"), Modifier.weight(1f)) { nav.go(com.mks.store.ui.Screen.Expenses) }
                    SmallBtn(t("+ வீணானது", "+ Spoiled"), Modifier.weight(1f)) { nav.go(com.mks.store.ui.Screen.Waste) }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallBtn(t("+ வீட்டுக்கு", "+ Home use"), Modifier.weight(1f)) { nav.go(com.mks.store.ui.Screen.HomeUse) }
                    SmallBtn(t("+ சரக்கு", "+ Stock bought"), Modifier.weight(1f)) { nav.go(com.mks.store.ui.Screen.Purchase) }
                }
            }

            // 6. Tomorrow
            Section(t("6. நாளைக்கு வாங்க வேண்டியது", "6. To buy tomorrow")) {
                Label(t("இன்று வித்ததை வச்சு, காலியானது / தீரப்போறது.", "From today's sales: what ran out or will run out."))
                if (rep.toBuy.isEmpty()) Label(t("எதுவும் இல்ல", "Nothing"))
                for (b in rep.toBuy) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text((if (b.outOfStock) "● " else "") + displayName(b.product, t.ta), color = if (b.outOfStock) mk.dangerText else mk.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(t("வித்தது ", "Sold ") + Fmt.qty(b.soldToday, b.product.unitType) + t(" · இருப்பு ", " · stock ") + Fmt.qty(b.stock, b.product.unitType), color = mk.sub, fontSize = 13.sp)
                        }
                        Text(Fmt.qty(b.suggest, b.product.unitType), color = mk.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Label(t("எது காலி ஆச்சுன்னு தெரிஞ்சா சொல்லுங்க (முதல் நாள் stock தெரியாது):", "Tell what ran out (on the first day stock isn't known):"))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallBtn(t("+ காலி ஆனது", "+ Ran out"), Modifier.weight(1f)) { markEmpty = true }
                    SmallBtn(t("Supplier-க்கு அனுப்பு", "Send to supplier"), Modifier.weight(1f)) { nav.go(com.mks.store.ui.Screen.ToBuy) }
                }
            }
            }
            Spacer(Modifier.height(4.dp))
        }
        if (rep != null) Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(if (closed?.closedAt != null) t("மறுபடி Day Out", "Day Out again") else "Day Out", icon = Icons.Filled.Check,
                enabled = count != null && !busy, modifier = Modifier.weight(1f), onClick = {
                    val c = count ?: return@PillButton
                    busy = true
                    scope.launch {
                        app.repo.dayOut(day, open, expected, c)
                        com.mks.store.work.Reminders.clear(ctx, com.mks.store.work.Reminders.OPEN_DAY_OUT)
                        sendFile = try { makePdf() } catch (e: Exception) { null }
                        goDayIn = day == Days.today().first
                        if (sendFile == null && goDayIn) nav.resetTo(listOf(com.mks.store.ui.Screen.DayIn))
                        // save the day to the phone folder and Drive (in the background)
                        app.appScope.launch { com.mks.store.security.DailyExport.run(app, day, t.ta, c) }
                        busy = false
                        if (sendFile == null) Toast.makeText(ctx, t("PDF ஆகல", "Could not make the PDF"), Toast.LENGTH_LONG).show()
                    }
                })
            PillButton("PDF", icon = Icons.AutoMirrored.Filled.Send, color = mk.successBg, textColor = mk.successText, modifier = Modifier.weight(0.6f), onClick = {
                sendFile = try { makePdf() } catch (e: Exception) { null }
            })
        }
    }

    if (markEmpty) ProductPickerDialog(app, onPick = { p ->
        markEmpty = false
        scope.launch {
            app.repo.saveProduct(p.copy(minStock = if (p.minStock > 0) p.minStock else (if (p.unitType == UnitType.PIECE) 2L else 1000L)), 0L)
            Toast.makeText(ctx, displayName(p, t.ta) + t(" காலி-ன்னு குறிச்சாச்சு", " marked out of stock"), Toast.LENGTH_SHORT).show()
            refresh++
        }
    }, onDismiss = { markEmpty = false })

    sendFile?.let { f ->
        val owner = s.raw["owner_phone"].orEmpty()
        val email = s.raw["owner_email"].orEmpty()
        val title = s.shopName + " · " + t("தினசரி கணக்கு ", "Day report ") + Fmt.date(day)
        fun closeSend() {
            sendFile = null
            if (goDayIn) nav.resetTo(listOf(com.mks.store.ui.Screen.DayIn))
        }
        com.mks.store.ui.MkDialog({ closeSend() }) {
            com.mks.store.ui.DialogTitle(if (closed?.closedAt != null) t("Day Out ஆச்சு ✓", "Day Out done ✓") else t("Report ரெடி", "Report ready"))
            Text(t("A to Z முழு கணக்கு PDF-ஆ ரெடி. எங்க அனுப்பணும்?", "The full A-to-Z report PDF is ready. Where to send it?"), color = mk.text, fontSize = 15.sp)
            if (owner.isBlank() && email.isBlank()) Label(t("Settings → Report அனுப்ப-ல உங்க WhatsApp நம்பர் / mail போட்டா நேரா அங்க போகும்.", "Add your WhatsApp number / email in Settings → Report to send straight there."))
            Spacer(Modifier.height(12.dp))
            PillButton("WhatsApp" + if (owner.isNotBlank()) " · $owner" else "", icon = Icons.AutoMirrored.Filled.Send, modifier = Modifier.fillMaxWidth(), onClick = {
                try { com.mks.store.ui.DayReportPdf.sendWhatsApp(ctx, f, owner, title) } catch (_: Exception) { }
            })
            Spacer(Modifier.height(8.dp))
            PillButton("Mail" + if (email.isNotBlank()) " · $email" else "", color = mk.card2, textColor = mk.text, modifier = Modifier.fillMaxWidth(), onClick = {
                try { com.mks.store.ui.DayReportPdf.sendMail(ctx, f, email, title, title) } catch (_: Exception) { }
            })
            Spacer(Modifier.height(8.dp))
            PillButton(t("முடிஞ்சது", "Done"), color = mk.card2, textColor = mk.text, modifier = Modifier.fillMaxWidth(), onClick = { closeSend() })
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val mk = LocalMk.current
    MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(24.dp)) {
        Text(title, color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        content()
    }
}

@Composable
private fun SmallBtn(text: String, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) {
    val mk = LocalMk.current
    PillButton(text, onClick = onClick, color = mk.primaryBg, textColor = mk.primary, height = 44.dp, fontSize = 14, modifier = modifier)
}

@Composable
private fun ReportLine(label: String, value: Long?, text: String? = null) {
    val mk = LocalMk.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = mk.sub, fontSize = 15.sp, modifier = Modifier.weight(1f))
        val v = text ?: value?.let { Fmt.rupees(it) }
        if (v != null) Text(v, color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}


/** The owner's own money in or out of the drawer (home expenses, bank, change brought from home). Not a sale, not an expense. */
@Composable
fun CashMovesScreen(app: MksApp, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    val today = remember { com.mks.store.domain.Days.today() }
    val list by rememberFlow(initial = emptyList<com.mks.store.data.CashMove>()) { app.db.dao().observeCashMoves(today.first, today.second) }
    var out by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val v = Parse.money(amount)
    Column(Modifier.fillMaxSize()) {
        Header(t("கல்லா: எடுத்தது / போட்டது", "Drawer: owner's money"), onBack = { nav.back() })
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Label(t("வீட்டு செலவுக்கு எடுத்தது, bank-ல போட்டது, வீட்டுல இருந்து சில்லறை கொண்டு வந்தது. இது செலவும் இல்ல, விற்பனையும் இல்ல. கல்லா கணக்கு சரியா வர மட்டும்.",
                    "Taken for home, put in the bank, change brought from home. Not an expense or a sale; only so the drawer adds up."))
                Spacer(Modifier.height(8.dp))
                com.mks.store.ui.Segmented(listOf(t("➖ எடுத்தேன்", "➖ Took out"), t("➕ போட்டேன்", "➕ Put in")), if (out) 0 else 1, { out = it == 0 })
                Spacer(Modifier.height(8.dp))
                MkField(amount, { amount = it }, t("தொகை", "Amount"), keyboard = KeyboardType.Decimal, suffix = "₹")
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(t("வீட்டு செலவு", "Home use"), t("Bank-ல போட்டேன்", "To bank"), t("சில்லறை கொண்டு வந்தேன்", "Brought change"), t("வேற", "Other"))
                        .forEach { c -> ChipBtn(c, selected = note == c) { note = c } }
                }
                Spacer(Modifier.height(10.dp))
                PillButton(t("சேமி", "Save"), enabled = v != null && v > 0, modifier = Modifier.fillMaxWidth(), onClick = {
                    val a = v ?: return@PillButton
                    com.mks.store.ui.DayState.needOpen { scope.launch { app.repo.addCashMove(if (out) -a else a, note); amount = ""; note = "" } }
                })
                Spacer(Modifier.height(10.dp))
                Label(t("இன்று", "Today"))
            }
            items(list, key = { it.id }) { m ->
                MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text((if (m.amountPaise < 0) "➖ " else "➕ ") + Fmt.rupees(kotlin.math.abs(m.amountPaise)), color = if (m.amountPaise < 0) mk.dangerText else mk.successText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Label(Fmt.time(m.createdAt) + if (m.note.isNotBlank()) " · " + m.note else "")
                        }
                        IconBtn(Icons.Filled.Delete, t("நீக்கு", "Delete"), { scope.launch { app.repo.deleteCashMove(m.id) } }, tint = mk.dangerText)
                    }
                }
            }
        }
    }
}

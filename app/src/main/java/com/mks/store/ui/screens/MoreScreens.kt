package com.mks.store.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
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
                Spacer(Modifier.height(10.dp))
                PillButton(t("சேமி", "Save"), icon = Icons.Filled.Check, enabled = v != null && v > 0, modifier = Modifier.fillMaxWidth(), onClick = {
                    val a = v ?: return@PillButton
                    scope.launch {
                        app.repo.addExpense(cat, a, note)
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
    val low by rememberFlow(initial = emptyList<Product>()) { app.db.dao().observeLowStock() }
    val all by rememberFlow(initial = emptyList<Product>()) { app.db.dao().observeProducts() }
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
fun DayCloseScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = app.db.dao()
    val (start, end) = remember { Days.today() }

    val sales by rememberFlow(initial = 0L) { dao.observeSales(start, end) }
    val bills by rememberFlow(initial = 0) { dao.observeBillCount(start, end) }
    val billMoney by rememberFlow(initial = 0L) { dao.observeCashSales(start, end) }
    val upi by rememberFlow(initial = 0L) { dao.observeUpiSales(start, end) }
    val collected by rememberFlow(initial = 0L) { dao.observePayments(PartyType.CUSTOMER, start, end) }
    val supplierPaid by rememberFlow(initial = 0L) { dao.observePayments(PartyType.SUPPLIER, start, end) }
    val purchasePaid by rememberFlow(initial = 0L) { dao.observePurchasePaid(start, end) }
    val expenses by rememberFlow(initial = 0L) { dao.observeExpenseTotal(start, end) }
    val margin by rememberFlow(initial = 0L) { dao.observeItemMargin(start, end) }
    val roundOff by rememberFlow(initial = 0L) { dao.observeRoundOff(start, end) }
    val discount by rememberFlow(initial = 0L) { dao.observeDiscount(start, end) }
    val homeUse by rememberFlow(initial = 0L) { dao.observeHomeUse(start, end) }
    val waste by rememberFlow(initial = 0L) { dao.observeWaste(start, end) }
    val creditGiven by rememberFlow(initial = 0L) { dao.observeCreditGiven(start, end) }
    val closed by rememberFlow(initial = null as com.mks.store.data.DayClose?) { dao.observeDayClose(start) }

    var opening by remember { mutableStateOf("") }
    var counted by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val last = dao.lastDayClose()
        opening = when {
            last == null -> ""
            last.day == start -> Fmt.moneyInput(last.openingPaise)
            else -> Fmt.moneyInput(last.countedPaise)
        }
        if (last?.day == start) counted = Fmt.moneyInput(last.countedPaise)
    }

    val open = Parse.money(opening) ?: 0L
    val expected = Accounts.expectedCash(open, billMoney, upi, collected, purchasePaid, supplierPaid, expenses)
    val count = Parse.money(counted)
    val profit = Accounts.profit(margin, roundOff, discount, homeUse, waste, expenses)
    val report = dailyReportText(t, s.shopName, start, sales, bills, profit, billMoney - upi, upi, creditGiven, collected, expenses, waste, homeUse, expected, count)

    Column(Modifier.fillMaxSize()) {
        Header(t("இன்றைய கணக்கு முடி", "Close the day"), onBack = { nav.back() }, subtitle = Fmt.date(start))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(26.dp)) {
                ReportLine(t("காலையில கல்லாவில் இருந்தது", "Cash at opening"), null)
                MkField(opening, { opening = it }, t("தொடக்க பணம்", "Opening cash"), keyboard = KeyboardType.Decimal, suffix = "₹")
                Spacer(Modifier.height(8.dp))
                ReportLine(t("+ பில் ரொக்கம்", "+ Cash from bills"), billMoney - upi)
                ReportLine(t("+ கடன் வசூல்", "+ Credit collected"), collected)
                ReportLine(t("− சரக்குக்கு கொடுத்தது", "− Paid for stock"), purchasePaid + supplierPaid)
                ReportLine(t("− செலவு", "− Expenses"), expenses)
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = mk.line)
                Text(t("கல்லாவில் இருக்கணும்", "Drawer should have"), color = mk.sub, fontSize = 14.sp)
                MoneyCounter(expected, TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold), mk.text)
                Label(t("UPI ", "UPI ") + Fmt.rupees(upi) + t(" வங்கிக்கு போயிருக்கு", " went to the bank"))
            }
            MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(26.dp)) {
                MkField(counted, { counted = it }, t("எண்ணிப் பார்த்த பணம்", "Cash counted"), keyboard = KeyboardType.Decimal, suffix = "₹")
                if (count != null) {
                    val d = count - expected
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when {
                            d == 0L -> "✓ " + t("சரியா இருக்கு", "Matches")
                            d < 0 -> t("குறைவு ", "Short by ") + Fmt.rupees(-d)
                            else -> t("கூடுதல் ", "Extra ") + Fmt.rupees(d)
                        },
                        color = if (d == 0L) mk.successText else if (d < 0) mk.dangerText else mk.warningText,
                        fontSize = 20.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
            MkCard(Modifier.fillMaxWidth(), padding = 18.dp, shape = RoundedCornerShape(26.dp)) {
                Text(report, color = mk.text, fontSize = 14.sp, lineHeight = 20.sp)
            }
            if (closed != null) Label("✓ " + t("இன்று முடிச்சாச்சு · ", "Closed today · ") + Fmt.time(closed!!.createdAt))
            Spacer(Modifier.height(4.dp))
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(t("முடி", "Close day"), icon = Icons.Filled.Check, enabled = count != null, modifier = Modifier.weight(1f), onClick = {
                val c = count ?: return@PillButton
                scope.launch {
                    app.repo.closeDay(start, open, expected, c)
                    Toast.makeText(ctx, t("இன்றைய கணக்கு முடிஞ்சது", "Day closed"), Toast.LENGTH_SHORT).show()
                }
            })
            PillButton(t("Report அனுப்பு", "Send report"), icon = Icons.AutoMirrored.Filled.Send, color = mk.successBg, textColor = mk.successText, modifier = Modifier.weight(1f), onClick = {
                try {
                    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), null))
                } catch (_: Exception) { }
            })
        }
    }
}

@Composable
private fun ReportLine(label: String, value: Long?) {
    val mk = LocalMk.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, color = mk.sub, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (value != null) Text(Fmt.rupees(value), color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

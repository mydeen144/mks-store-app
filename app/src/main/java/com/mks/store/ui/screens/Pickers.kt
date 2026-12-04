package com.mks.store.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.Party
import com.mks.store.data.PartyType
import com.mks.store.data.Product
import com.mks.store.data.UnitType
import com.mks.store.domain.Fmt
import com.mks.store.domain.Parse
import com.mks.store.domain.Pricing
import com.mks.store.domain.VoiceParser
import com.mks.store.ui.Avatar
import com.mks.store.ui.ChipBtn
import com.mks.store.ui.DialogTitle
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkDialog
import com.mks.store.ui.MkField
import com.mks.store.ui.PillButton
import com.mks.store.ui.Tx
import com.mks.store.ui.rememberFlow
import kotlinx.coroutines.launch

fun displayName(p: Product, ta: Boolean): String =
    if (ta) p.nameTa.ifBlank { p.nameEn } else p.nameEn.ifBlank { p.nameTa }

fun sellRateOf(p: Product): Long = Pricing.sellRate(p.costPaise, p.marginType, p.marginValue)

/** Opens WhatsApp chat with a ready message. The owner only taps Send. */
fun openWhatsApp(context: android.content.Context, phone: String, message: String): Boolean {
    val digits = phone.filter { it.isDigit() }
    if (digits.length < 10) return false
    val number = if (digits.length == 10) "91$digits" else digits
    return try {
        val uri = android.net.Uri.parse("https://wa.me/$number?text=" + android.net.Uri.encode(message))
        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
        true
    } catch (e: Exception) {
        false
    }
}

fun reminderText(t: Tx, shop: String, name: String, balance: Long): String =
    t(
        "வணக்கம் $name, $shop-ல உங்க பாக்கி ${Fmt.rupees(balance)}. வசதிப்படும்போது கொடுங்க. நன்றி!",
        "Hello $name, your pending balance at $shop is ${Fmt.rupees(balance)}. Please pay when convenient. Thank you!"
    )

@Composable
fun ProductPickerDialog(app: MksApp, onPick: (Product) -> Unit, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val products by app.products.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    var addNew by remember { mutableStateOf(false) }
    val list = if (q.isBlank()) products else VoiceParser.search(q, products, 30)
    MkDialog(onDismiss) {
        DialogTitle(t("பொருள் தேர்வு", "Pick item"))
        MkField(q, { q = it }, t("தேடு", "Search"))
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { p ->
                MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(18.dp), onClick = { onPick(p) }) {
                    Text(displayName(p, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Label(Fmt.rupees(sellRateOf(p)) + Fmt.rateUnit(p.unitType) + " · Stock " + Fmt.qty(p.currentStock, p.unitType))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        PillButton(t("புது பொருள் சேர்", "Add new item"), onClick = { addNew = true }, color = mk.primaryBg, textColor = mk.primary, modifier = Modifier.fillMaxWidth())
    }
    if (addNew) {
        QuickProductDialog(app, q.trim(), null, 5L, onDismiss = { addNew = false }) { p, _, _ ->
            addNew = false
            onPick(p)
        }
    }
}

@Composable
fun PartyPickerDialog(app: MksApp, type: String, onPick: (Party) -> Unit, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    val parties by rememberFlow(type, initial = emptyList<Party>()) { app.db.dao().observeParties(type) }
    var q by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    val isCustomer = type == PartyType.CUSTOMER
    val pickContact = com.mks.store.ui.rememberContactPicker { n, ph -> name = n; phone = ph; adding = true }
    val list = if (q.isBlank()) parties else parties.filter {
        it.name.contains(q, ignoreCase = true) || it.phone.contains(q)
    }
    MkDialog(onDismiss) {
        DialogTitle(if (isCustomer) t("Customer தேர்வு", "Pick customer") else t("Supplier தேர்வு", "Pick supplier"))
        if (adding) {
            ChipBtn(t("📇 Contacts-ல இருந்து எடு", "📇 Pick from contacts")) { pickContact() }
            Spacer(Modifier.height(8.dp))
            MkField(name, { name = it }, t("பெயர்", "Name"))
            Spacer(Modifier.height(8.dp))
            MkField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(13) }, t("Phone (WhatsApp)", "Phone (WhatsApp)"), keyboard = KeyboardType.Phone)
            Spacer(Modifier.height(14.dp))
            PillButton(
                t("சேமி", "Save"),
                onClick = {
                    scope.launch {
                        val id = app.repo.addParty(name, phone, type)
                        app.db.dao().party(id)?.let(onPick)
                    }
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            MkField(q, { q = it }, t("தேடு", "Search"))
            Spacer(Modifier.height(10.dp))
            LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(list, key = { it.id }) { p ->
                    MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(18.dp), onClick = { onPick(p) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(p.name, p.id)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(p.name, color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (p.phone.isNotBlank()) Label(p.phone)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(t("புதுசா சேர்", "Add new"), onClick = { adding = true; name = q }, icon = Icons.Filled.PersonAdd, modifier = Modifier.weight(1f), fontSize = 15)
                PillButton(t("📇 Contacts", "📇 Contacts"), onClick = { pickContact() }, color = mk.primaryBg, textColor = mk.primary, modifier = Modifier.weight(1f), fontSize = 15)
            }
        }
    }
}

/** Asks for an amount (and an optional note). */
@Composable
fun AmountDialog(
    title: String, button: String, onSave: (Long, String) -> Unit, onDismiss: () -> Unit, initial: Long = 0,
    /** when set, asks Cash or UPI (UPI does not touch the drawer) */
    onSaveUpi: ((Long, String, Boolean) -> Unit)? = null
) {
    val t = LocalTx.current
    var text by remember { mutableStateOf(Fmt.moneyInput(initial)) }
    var note by remember { mutableStateOf("") }
    var upi by remember { mutableStateOf(false) }
    val amount = Parse.money(text)
    MkDialog(onDismiss) {
        DialogTitle(title)
        MkField(text, { text = it }, t("தொகை (₹)", "Amount (₹)"), keyboard = KeyboardType.Decimal, suffix = "₹")
        Spacer(Modifier.height(8.dp))
        if (onSaveUpi != null) {
            com.mks.store.ui.Segmented(listOf(t("💵 ரொக்கம்", "💵 Cash"), "📱 UPI"), if (upi) 1 else 0, { upi = it == 1 })
            Spacer(Modifier.height(8.dp))
        }
        MkField(note, { note = it }, t("குறிப்பு (விருப்பம்)", "Note (optional)"))
        Spacer(Modifier.height(14.dp))
        PillButton(button, onClick = {
            if (amount != null && amount > 0) { if (onSaveUpi != null) onSaveUpi(amount, note.trim(), upi) else onSave(amount, note.trim()) }
        }, enabled = amount != null && amount > 0, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun ConfirmDialog(title: String, body: String, yes: String, onYes: () -> Unit, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = onYes) { Text(yes, color = mk.dangerText) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(t("வேண்டாம்", "No")) } },
        containerColor = mk.card
    )
}

/** Returns a function that opens Google voice typing (Tamil or English) and gives back what was heard. */
@Composable
fun rememberVoice(onHeard: (List<String>) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val t = LocalTx.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val heard = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            if (heard.isNotEmpty()) onHeard(heard)
        }
    }
    return {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, com.mks.store.ui.VoiceLang.code)
            putExtra(RecognizerIntent.EXTRA_PROMPT, t("பொருள், அளவு, விலை சொல்லுங்க", "Say item, quantity and price"))
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        try {
            launcher.launch(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, t("Voice வசதி இந்த phone-ல இல்ல", "Voice input not available"), Toast.LENGTH_LONG).show()
        }
    }
}

fun unitLabelOf(unitType: String): String = when (unitType) {
    UnitType.WEIGHT -> "kg"
    UnitType.VOLUME -> "L"
    else -> "pcs"
}

/** "₹10 → 210 g · ₹20 → 415 g · ₹50 → 1.04 kg" at the given selling rate. */
fun amountPreview(sellRate: Long, unitType: String, gramStep: Long): String {
    if (sellRate <= 0 || unitType == UnitType.PIECE) return ""
    return listOf(1000L, 2000L, 5000L).joinToString("  ·  ") { a ->
        Fmt.rupees(a) + " → " + Fmt.qty(Pricing.qtyForAmount(a, sellRate, unitType, gramStep), unitType)
    }
}

/**
 * "2.5 kg for ₹100" -> works out the 1 kg cost (₹40), the selling price with margin,
 * and how much to give for ₹10 / ₹20 / ₹50.
 */
@Composable
fun LotRateDialog(
    title: String,
    unitType: String,
    marginType: String,
    marginValue: Long,
    gramStep: Long,
    onDismiss: () -> Unit,
    onSet: (cost: Long, sellPerUnit: Long?) -> Unit
) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val unit = unitLabelOf(unitType)
    val factor = if (unitType == UnitType.PIECE) 1L else 1000L
    var qty by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var sellTotal by remember { mutableStateOf("") }
    val q = Parse.decimal(qty, factor)
    val a = Parse.money(total)
    val st = Parse.money(sellTotal)
    val cost = if (q != null && q > 0 && a != null) Pricing.rateFromLot(a, q, unitType) else null
    // Selling total for the same lot (2.5 kg -> ₹120) gives the selling price per kg (₹48)
    val sellFromLot = if (q != null && q > 0 && st != null && st > 0) Pricing.rateFromLot(st, q, unitType) else null
    val sell = sellFromLot ?: cost?.let { Pricing.sellRate(it, marginType, marginValue) }
    val sellTooLow = sellFromLot != null && cost != null && sellFromLot < cost
    MkDialog(onDismiss) {
        DialogTitle(title)
        Label(t("மொத்தமா எவ்வளவு, எவ்வளவு ரூபாய்க்கு? (உதா: 2.5 kg ₹100)", "How much for how many rupees? (e.g. 2.5 kg for ₹100)"))
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MkField(qty, { qty = it }, t("அளவு", "Quantity"), keyboard = KeyboardType.Decimal, suffix = unit, modifier = Modifier.weight(1f))
            MkField(total, { total = it }, t("வாங்கின விலை", "Bought for"), keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        MkField(sellTotal, { sellTotal = it }, t("இதே அளவை எவ்வளவுக்கு விக்கணும்? (விருப்பம்)", "Sell this amount for? (optional)"), keyboard = KeyboardType.Decimal, suffix = "₹")
        if (sellTooLow) Text(t("விக்கிற விலை வாங்கின விலையை விட கம்மி", "Selling price is below cost"), color = mk.dangerText, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        MkCard(Modifier.fillMaxWidth(), color = mk.primaryBg, shape = RoundedCornerShape(20.dp)) {
            Label(t("1 $unit வாங்கின விலை", "Cost per $unit"))
            Text(cost?.let { Fmt.rupees(it) } ?: "—", color = mk.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            if (sell != null) {
                Label(t("விக்கிற விலை ", "Sells at ") + Fmt.rupees(sell) + " / $unit")
                val pv = amountPreview(sell, unitType, gramStep)
                if (pv.isNotEmpty()) Text(pv, color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        PillButton(
            t("இந்த விலை வை", "Use this price"),
            onClick = { if (cost != null) onSet(cost, sellFromLot) },
            enabled = cost != null && cost > 0 && !sellTooLow,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Which detail the item form still needs. */
enum class Slot { NAME, COST, SELL }

/** Question to ask for a missing detail. */
fun slotQuestion(t: com.mks.store.ui.Tx, slot: Slot, lotQty: Long, unitType: String): String = when (slot) {
    Slot.NAME -> t("பொருள் பெயர் சொல்லுங்க", "Say the item name")
    Slot.COST -> if (lotQty > 0) t("${Fmt.qty(lotQty, unitType)} எவ்வளவுக்கு வாங்கினீங்க?", "How much did ${Fmt.qty(lotQty, unitType)} cost?")
    else t("எவ்வளவுக்கு வாங்கினீங்க? (உதா: 2.5 கிலோ 250)", "How much did you buy it for? (e.g. 2.5 kg 250)")
    Slot.SELL -> if (lotQty > 0) t("${Fmt.qty(lotQty, unitType)} எவ்வளவுக்கு விக்கணும்?", "Sell ${Fmt.qty(lotQty, unitType)} for how much?")
    else t("கிலோ எவ்வளவுக்கு விக்கணும்?", "Selling price per unit?")
}

/** Picks the alternative the recogniser heard that found the most. */
fun bestHeard(heard: List<String>, products: List<Product>): VoiceParser.Heard? =
    heard.map { VoiceParser.understand(it, products) }.maxByOrNull {
        (if (it.product != null) 3 else 0) + (if (it.nameKnown) 2 else 0) + (if (it.name.isNotBlank()) 1 else 0) +
            (if (it.cost != null) 2 else 0) + (if (it.sell != null) 1 else 0) + (if (it.qty > 0) 1 else 0)
    }

/**
 * Adds a new item on the spot. One sentence fills it ("கத்திரிக்காய் இரண்டரை கிலோ 250, 300-க்கு விக்கணும்").
 * Anything still missing is asked one short question at a time.
 * [onCreated] gets the new item, the quantity heard and the total paid for it (for a purchase line).
 */
@Composable
fun QuickProductDialog(
    app: MksApp,
    initialName: String,
    heard: VoiceParser.Heard?,
    gramStep: Long,
    onDismiss: () -> Unit,
    onCreated: (product: Product, lotQty: Long, lotTotal: Long?) -> Unit
) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var nameTa by remember { mutableStateOf(heard?.name?.takeIf { it.isNotBlank() } ?: initialName) }
    var nameEn by remember { mutableStateOf(heard?.nameEn ?: "") }
    var unit by remember { mutableStateOf(heard?.unitType ?: UnitType.WEIGHT) }
    var lotQty by remember { mutableStateOf(heard?.qty ?: 0L) }
    var lotTotal by remember { mutableStateOf(heard?.let { if (it.qty > 0 && it.cost != null && !it.costIsPerUnit) it.cost else null }) }
    var cost by remember { mutableStateOf(heard?.costPerUnit?.let { Fmt.moneyInput(it) } ?: "") }
    var margin by remember { mutableStateOf(heard?.marginBp?.let { java.math.BigDecimal.valueOf(it).movePointLeft(2).stripTrailingZeros().toPlainString() } ?: "10") }
    var sellText by remember { mutableStateOf(heard?.sellPerUnit?.let { Fmt.moneyInput(it) } ?: "") }
    var saving by remember { mutableStateOf(false) }
    var heardText by remember { mutableStateOf(heard?.text ?: "") }

    val costP = Parse.money(cost)
    val bp = Parse.percentBp(margin)
    val sellGiven = Parse.money(sellText)
    // When a selling price is given it wins over the % margin
    val useSell = sellGiven != null && sellGiven > 0
    val sell = when {
        useSell -> sellGiven
        costP != null && bp != null -> Pricing.sellRate(costP, com.mks.store.data.MarginType.PERCENT, bp)
        else -> null
    }
    val sellTooLow = useSell && costP != null && sellGiven!! < costP
    val ul = unitLabelOf(unit)
    val missing: Slot? = when {
        nameTa.isBlank() -> Slot.NAME
        costP == null -> Slot.COST
        sellText.isBlank() -> Slot.SELL
        else -> null
    }

    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()

    // Whole sentence: fills whatever it finds
    val listenAll = rememberVoice { alts ->
        val h = bestHeard(alts, emptyList()) ?: return@rememberVoice
        heardText = h.text
        if (h.name.isNotBlank()) nameTa = h.name
        if (h.nameEn.isNotBlank()) nameEn = h.nameEn
        h.unitType?.let { unit = it }
        if (h.qty > 0) lotQty = h.qty
        h.costPerUnit?.let { cost = Fmt.moneyInput(it); lotTotal = if (h.qty > 0 && !h.costIsPerUnit) h.cost else null }
        h.sellPerUnit?.let { sellText = Fmt.moneyInput(it) }
        h.marginBp?.let { margin = java.math.BigDecimal.valueOf(it).movePointLeft(2).stripTrailingZeros().toPlainString() }
        if (h.name.isBlank() && h.cost == null && h.sell == null) toast(t("புரியல, மறுபடி சொல்லுங்க", "Didn't get it, try again"))
    }
    // One question: only the missing detail
    val listenSlot = rememberVoice { alts ->
        val text = alts.firstOrNull() ?: return@rememberVoice
        when (missing) {
            Slot.NAME -> {
                val h = bestHeard(alts, emptyList())
                nameTa = if (h != null && h.nameKnown) h.name else text.trim()
                if (h != null && h.nameEn.isNotBlank()) nameEn = h.nameEn
                h?.unitType?.let { unit = it }
            }
            Slot.COST -> {
                val a = alts.firstNotNullOfOrNull { VoiceParser.priceAnswerFull(it, lotQty, unit) }
                if (a == null) toast(t("விலை புரியல, மறுபடி சொல்லுங்க", "Didn't get the price, try again"))
                else {
                    cost = Fmt.moneyInput(a.perUnit); unit = a.unitType
                    if (a.qty > 0) { lotQty = a.qty; lotTotal = a.total }
                }
            }
            Slot.SELL -> {
                val a = alts.firstNotNullOfOrNull { VoiceParser.priceAnswerFull(it, lotQty, unit) }
                if (a == null) toast(t("விலை புரியல, மறுபடி சொல்லுங்க", "Didn't get the price, try again"))
                else sellText = Fmt.moneyInput(a.perUnit)
            }
            null -> {}
        }
    }

    MkDialog(onDismiss) {
        DialogTitle(t("புது பொருள் சேர்", "Add new item"))
        if (heardText.isNotBlank()) {
            Text("🗣 \"" + heardText + "\"", color = mk.sub, fontSize = 14.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        if (missing != null) {
            PillButton(
                slotQuestion(t, missing, lotQty, unit), onClick = { listenSlot() },
                icon = androidx.compose.material.icons.Icons.Filled.Mic, modifier = Modifier.fillMaxWidth(), fontSize = 15
            )
            Spacer(Modifier.height(8.dp))
        }
        PillButton(
            t("முழுசா பேசுங்க", "Say it all"), onClick = { listenAll() },
            icon = androidx.compose.material.icons.Icons.Filled.Mic, color = mk.primaryBg, textColor = mk.primary,
            modifier = Modifier.fillMaxWidth(), height = 48.dp, fontSize = 15
        )
        Label(t("எப்படி வேணும்னாலும் சொல்லலாம்: \"கத்திரிக்காய் இரண்டரை கிலோ 250, 300-க்கு விக்கணும்\"", "Say it any way: \"brinjal 2.5 kg 250, sell for 300\""), Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        MkField(nameTa, { nameTa = it }, t("பெயர்", "Name"))
        Spacer(Modifier.height(8.dp))
        com.mks.store.ui.Segmented(
            listOf(t("எடை (kg)", "Weight"), t("லிட்டர்", "Litre"), t("எண்ணிக்கை", "Pieces")),
            when (unit) { UnitType.WEIGHT -> 0; UnitType.VOLUME -> 1; else -> 2 },
            { unit = listOf(UnitType.WEIGHT, UnitType.VOLUME, UnitType.PIECE)[it] }
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MkField(cost, { cost = it; lotTotal = null }, t("வாங்கின விலை /$ul", "Cost /$ul"), keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
            if (!useSell) MkField(margin, { margin = it }, t("லாபம்", "Margin"), keyboard = KeyboardType.Decimal, suffix = "%", modifier = Modifier.weight(0.7f))
        }
        Spacer(Modifier.height(8.dp))
        MkField(sellText, { sellText = it }, t("விக்கிற விலை /$ul (விருப்பம்)", "Selling price /$ul (optional)"), keyboard = KeyboardType.Decimal, suffix = "₹")
        if (sellTooLow) Text(t("விக்கிற விலை வாங்கின விலையை விட கம்மி", "Selling price is below cost"), color = mk.dangerText, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        if (sell != null && costP != null) {
            MkCard(Modifier.fillMaxWidth(), color = mk.primaryBg, shape = RoundedCornerShape(20.dp)) {
                Text(
                    nameTa.ifBlank { "—" } + " · " + t("வாங்கினது ", "cost ") + Fmt.rupees(costP) + " · " + t("விக்கிறது ", "sells ") + Fmt.rupees(sell) + " /$ul",
                    color = mk.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold
                )
                if (lotQty > 0 && lotTotal != null) Label(Fmt.qty(lotQty, unit) + " = " + Fmt.rupees(lotTotal!!))
                val pv = amountPreview(sell, unit, gramStep)
                if (pv.isNotEmpty()) Text(pv, color = mk.text, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
        PillButton(
            t("சரி, சேர்", "OK, add"),
            enabled = nameTa.isNotBlank() && costP != null && (useSell || bp != null) && !sellTooLow && !saving,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                val c = costP ?: return@PillButton
                val mType = if (useSell) com.mks.store.data.MarginType.FIXED else com.mks.store.data.MarginType.PERCENT
                val m = if (useSell) (sellGiven!! - c) else (bp ?: return@PillButton)
                saving = true
                scope.launch {
                    val id = app.repo.saveProduct(
                        Product(
                            nameTa = nameTa.trim(), nameEn = nameEn.trim(), unitType = unit, costPaise = c,
                            marginType = mType, marginValue = m, isDaily = true
                        ),
                        null
                    )
                    val p = app.db.dao().product(id)
                    saving = false
                    if (p != null) {
                        val total = lotTotal ?: if (lotQty > 0) Pricing.amountFor(c, lotQty, unit) else null
                        onCreated(p, lotQty, total)
                    }
                }
            }
        )
    }
}

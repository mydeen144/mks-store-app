package com.mks.store.ui.screens

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.mks.store.data.CartLine
import com.mks.store.data.EntryMode
import com.mks.store.data.PartyType
import com.mks.store.data.Product
import com.mks.store.data.UnitType
import com.mks.store.domain.Fmt
import com.mks.store.domain.Parse
import com.mks.store.domain.Pricing
import com.mks.store.domain.VoiceParser
import com.mks.store.ui.AppSettings
import com.mks.store.ui.Avatar
import com.mks.store.ui.BillingState
import com.mks.store.ui.ChipBtn
import com.mks.store.ui.DialogTitle
import com.mks.store.ui.EmptyState
import com.mks.store.ui.Header
import com.mks.store.ui.IconBtn
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkDialog
import com.mks.store.ui.MkField
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import com.mks.store.ui.Segmented
import com.mks.store.ui.bounceClick
import com.mks.store.ui.rememberFlow
import kotlinx.coroutines.launch

/** Builds a cart line. Returns null when the input is not usable. */
fun makeLine(p: Product, amountMode: Boolean, qty: Long?, amount: Long?, gramStep: Long): CartLine? {
    val rate = sellRateOf(p)
    return if (amountMode) {
        if (amount == null || amount <= 0 || rate <= 0) return null
        val q = Pricing.qtyForAmount(amount, rate, p.unitType, gramStep)
        if (q <= 0) return null
        CartLine(p, q, EntryMode.AMOUNT, rate, p.costPaise, amount, Pricing.amountFor(p.costPaise, q, p.unitType))
    } else {
        if (qty == null || qty <= 0) return null
        CartLine(p, qty, EntryMode.QTY, rate, p.costPaise, Pricing.amountFor(rate, qty, p.unitType), Pricing.amountFor(p.costPaise, qty, p.unitType))
    }
}

@Composable
fun BillingScreen(app: MksApp, s: AppSettings, nav: Nav, bill: BillingState, startVoice: Boolean) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val products by rememberFlow(initial = emptyList<Product>()) { app.db.dao().observeProducts() }

    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf<Product?>(null) }
    var voiceResults by remember { mutableStateOf<List<VoiceParser.Result>>(emptyList()) }
    var pickParty by remember { mutableStateOf(false) }
    var voiceStarted by remember { mutableStateOf(false) }
    // null = show the bill; a group name = show that group's items to tap
    var cat by remember { mutableStateOf<String?>(null) }
    var newItemName by remember { mutableStateOf<String?>(null) }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val heard = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS).orEmpty()
            // Try each alternative the recogniser gave; use the first that finds products.
            var best: List<VoiceParser.Result> = emptyList()
            for (h in heard) {
                val parsed = VoiceParser.splitItems(h).map { VoiceParser.parse(it, products) }
                if (parsed.isNotEmpty() && parsed.all { it.product != null }) {
                    best = parsed; break
                }
                if (best.isEmpty() || parsed.count { it.product != null } > best.count { it.product != null }) best = parsed
            }
            if (best.isNotEmpty()) voiceResults = best
            else Toast.makeText(ctx, t("புரியல, மறுபடி சொல்லுங்க", "Didn't catch that, try again"), Toast.LENGTH_SHORT).show()
        }
    }

    fun listen() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (t.ta) "ta-IN" else "en-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, t("பொருளும் அளவும் சொல்லுங்க", "Say item and quantity"))
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        try {
            voiceLauncher.launch(i)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(ctx, t("Voice வசதி இந்த phone-ல இல்ல", "Voice input not available"), Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(startVoice, products) {
        if (startVoice && !voiceStarted && products.isNotEmpty()) {
            voiceStarted = true
            listen()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Header(
            title = t("புது பில்", "New bill"),
            onBack = { nav.back() }
        ) {
            val p = bill.party
            Row(
                Modifier.height(44.dp).clip(RoundedCornerShape(50)).background(if (p != null) mk.primaryBg else mk.card)
                    .bounceClick { pickParty = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, tint = mk.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(p?.name ?: t("Customer", "Customer"), color = mk.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(if (p != null) 90.dp else 72.dp))
            }
        }

        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { MkField(query, { query = it }, t("பொருள் தேடு", "Search item")) }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(mk.primary).bounceClick { listen() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Mic, contentDescription = t("பேசு", "Speak"), tint = mk.onPrimary, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        com.mks.store.ui.CategoryChips(
            cat, { cat = it; query = "" },
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
            allLabel = t("பில் (${bill.lines.size})", "Bill (${bill.lines.size})")
        )

        if (query.isBlank() && cat != null) {
            // Tap-to-add list for one shelf group
            val inCat = products.filter { inCategory(it, cat) }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(inCat, key = { it.id }) { p ->
                    val rate = sellRateOf(p)
                    MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp), onClick = { adding = p }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(displayName(p, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text(
                                if (rate > 0) Fmt.rupees(rate) + Fmt.rateUnit(p.unitType) else t("விலை இல்ல", "No price"),
                                color = if (rate > 0) mk.sub else mk.warningText, fontSize = 15.sp
                            )
                        }
                    }
                }
                if (inCat.isEmpty()) item { EmptyState(t("இந்த வகையில பொருள் இல்ல", "No items in this group"), " ") }
            }
        } else if (query.isNotBlank()) {
            val found = VoiceParser.search(query, products)
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(found, key = { it.id }) { p ->
                    MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp), onClick = { adding = p }) {
                        Text(displayName(p, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Label(Fmt.rupees(sellRateOf(p)) + Fmt.rateUnit(p.unitType))
                    }
                }
                if (found.isEmpty()) item {
                    EmptyState(t("கிடைக்கல", "Not found"), t("இந்த பொருள் Stock-ல இல்ல", "This item is not in Stock"))
                    PillButton(t("\"$query\" புதுசா சேர்", "Add \"$query\" as new"), onClick = { newItemName = query }, modifier = Modifier.fillMaxWidth())
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bill.lines.isEmpty()) {
                    item {
                        EmptyState(
                            t("பொருள் சேருங்க", "Add items"),
                            t("தேடுங்க அல்லது mic தட்டி \"கால் கிலோ பருப்பு\" மாதிரி சொல்லுங்க", "Search, or tap the mic and say \"quarter kg dal\"")
                        )
                    }
                }
                items(bill.lines, key = { it.key }) { line ->
                    CartRow(line, t.ta, Modifier.animateItem()) { bill.lines.remove(line) }
                }
            }
        }

        // Bottom total bar
        Row(
            Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(32.dp)).background(mk.card).padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Label(t("${bill.lines.size} பொருள் · மொத்தம்", "${bill.lines.size} items · total"))
                Text(Fmt.rupees(Pricing.roundBill(bill.subtotal, s.roundStep)), color = mk.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            PillButton(t("பணம் வாங்கு", "Take payment"), onClick = { nav.go(Screen.Payment) }, enabled = bill.lines.isNotEmpty(), height = 60.dp)
        }
    }

    // An item with no price yet: ask the price first, then add as usual
    val needPrice = adding?.takeIf { sellRateOf(it) <= 0L }
    needPrice?.let { p ->
        PriceAskDialog(p, onDismiss = { adding = null }) { sell, cost ->
            scope.launch {
                app.repo.updateCosts(mapOf(p.id to (cost ?: sell)), mapOf(p.id to sell))
                adding = app.db.dao().product(p.id)
            }
        }
    }
    adding?.takeIf { sellRateOf(it) > 0L }?.let { p ->
        AddItemDialog(p, s.gramStep, onDismiss = { adding = null }) { line ->
            bill.lines.add(line)
            adding = null
            query = ""
        }
    }

    newItemName?.let { n ->
        QuickProductDialog(app, n, null, s.gramStep, onDismiss = { newItemName = null }) { p, _, _ ->
            newItemName = null
            query = ""
            adding = p
        }
    }

    if (voiceResults.isNotEmpty()) {
        VoiceConfirmDialog(app, voiceResults, products, s.gramStep, onDismiss = { voiceResults = emptyList() }, onLearn = { product, said ->
            // Owner corrected the item: remember what was said, so next time it is found directly
            scope.launch { app.repo.addAlias(product.id, said) }
        }, onAdd = { lines ->
            bill.lines.addAll(lines.filter { it.amount > 0 })
            voiceResults = emptyList()
            lines.firstOrNull { it.amount <= 0 }?.let { adding = it.product }
        }, onAgain = { voiceResults = emptyList(); listen() })
    }

    if (pickParty) {
        PartyPickerDialog(app, PartyType.CUSTOMER, onPick = { bill.party = it; pickParty = false }, onDismiss = { pickParty = false })
    }
}

@Composable
private fun CartRow(line: CartLine, ta: Boolean, modifier: Modifier, onRemove: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val p = line.product
    val amountMode = line.mode == EntryMode.AMOUNT
    MkCard(modifier.fillMaxWidth(), color = if (amountMode) mk.primaryBg else mk.card, padding = 12.dp, shape = RoundedCornerShape(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(displayName(p, ta), p.id)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(displayName(p, ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (amountMode) {
                    Text(
                        Fmt.rupees(line.amount) + " → " + Fmt.qty(line.qty, p.unitType) + t(" போடுங்க", " to give"),
                        color = mk.primary, fontSize = 14.sp, fontWeight = FontWeight.Medium
                    )
                } else {
                    Label(Fmt.qty(line.qty, p.unitType) + " × " + Fmt.rupees(line.sellRate) + Fmt.rateUnit(p.unitType))
                }
            }
            Text(Fmt.rupees(line.amount), color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            IconBtn(Icons.Filled.Close, t("நீக்கு", "Remove"), onRemove, tint = mk.sub, bg = mk.card2, size = 40.dp)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddItemDialog(p: Product, gramStep: Long, onDismiss: () -> Unit, onAdd: (CartLine) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val isPiece = p.unitType == UnitType.PIECE
    val big = if (p.unitType == UnitType.VOLUME) "L" else "kg"
    val small = if (p.unitType == UnitType.VOLUME) "ml" else "g"
    var amountMode by remember { mutableStateOf(false) }
    var bigUnit by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    val rate = sellRateOf(p)

    val line = if (amountMode) {
        makeLine(p, true, null, Parse.money(text), gramStep)
    } else {
        val factor = if (isPiece) 1L else if (bigUnit) 1000L else 1L
        makeLine(p, false, Parse.decimal(text, factor), null, gramStep)
    }

    MkDialog(onDismiss) {
        DialogTitle(displayName(p, t.ta))
        Label(Fmt.rupees(rate) + Fmt.rateUnit(p.unitType) + " · Stock " + Fmt.qty(p.currentStock, p.unitType))
        if (rate <= 0) Text(t("இந்த பொருளுக்கு விலை வைக்கல", "No price set for this item"), color = mk.dangerText, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        if (!isPiece) {
            Segmented(listOf(t("அளவு", "Quantity"), t("₹ தொகை", "₹ Amount")), if (amountMode) 1 else 0, { amountMode = it == 1; text = "" })
            Spacer(Modifier.height(12.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                amountMode -> listOf(10L, 20L, 30L, 50L, 100L).forEach { r ->
                    ChipBtn("₹$r") { text = r.toString() }
                }
                isPiece -> listOf(1, 2, 3, 5, 10).forEach { n -> ChipBtn("$n") { text = n.toString() } }
                else -> {
                    ChipBtn("50$small") { bigUnit = false; text = "50" }
                    ChipBtn("100$small") { bigUnit = false; text = "100" }
                    ChipBtn(t("கால்", "¼")) { bigUnit = false; text = "250" }
                    ChipBtn(t("அரை", "½")) { bigUnit = false; text = "500" }
                    ChipBtn("1$big") { bigUnit = true; text = "1" }
                    ChipBtn("2$big") { bigUnit = true; text = "2" }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                MkField(
                    text, { text = it },
                    when {
                        amountMode -> t("தொகை", "Amount")
                        isPiece -> t("எண்ணிக்கை", "Count")
                        else -> t("அளவு", "Quantity")
                    },
                    keyboard = if (isPiece) KeyboardType.Number else KeyboardType.Decimal,
                    suffix = when {
                        amountMode -> "₹"
                        isPiece -> "pcs"
                        bigUnit -> big
                        else -> small
                    }
                )
            }
            if (!amountMode && !isPiece) {
                Spacer(Modifier.width(8.dp))
                ChipBtn(if (bigUnit) small else big) { bigUnit = !bigUnit; text = "" }
            }
        }
        Spacer(Modifier.height(12.dp))
        val preview = when {
            line == null -> " "
            amountMode -> Fmt.qty(line.qty, p.unitType) + t(" போடுங்க", " to give")
            else -> Fmt.rupees(line.amount)
        }
        Text(preview, color = mk.primary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        if (line != null && line.qty > p.currentStock) {
            Text(t("Stock-ல இவ்வளவு இல்ல", "Not enough stock"), color = mk.warningText, fontSize = 14.sp)
        }
        Spacer(Modifier.height(14.dp))
        PillButton(t("சேர்", "Add"), onClick = { line?.let(onAdd) }, enabled = line != null, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun VoiceConfirmDialog(
    app: MksApp,
    results: List<VoiceParser.Result>,
    products: List<Product>,
    gramStep: Long,
    onDismiss: () -> Unit,
    onLearn: (Product, String) -> Unit,
    onAdd: (List<CartLine>) -> Unit,
    onAgain: () -> Unit
) {
    val mk = LocalMk.current
    val t = LocalTx.current
    // For an AMBIGUOUS number the owner picks kg / g / ₹ for each item.
    val choice = remember(results) { results.map { mutableStateOf(0) } }
    val override = remember(results) { results.map { mutableStateOf<Product?>(null) } }
    var picking by remember { mutableStateOf(-1) }
    var creating by remember { mutableStateOf(-1) }

    fun lineFor(i: Int): CartLine? {
        val r = results[i]
        val p = override[i].value ?: r.product ?: return null
        return when (r.kind) {
            VoiceParser.Kind.QTY -> makeLine(p, false, r.qty, null, gramStep)
            VoiceParser.Kind.AMOUNT ->
                if (p.unitType == UnitType.PIECE) {
                    val rate = sellRateOf(p)
                    makeLine(p, false, if (rate > 0) r.amount / rate else 0, null, gramStep)
                } else makeLine(p, true, null, r.amount, gramStep)
            VoiceParser.Kind.LOT -> {
                if (r.qty <= 0 || r.amount <= 0) null
                else CartLine(p, r.qty, EntryMode.AMOUNT, Pricing.rateFromLot(r.amount, r.qty, p.unitType), p.costPaise, r.amount, Pricing.amountFor(p.costPaise, r.qty, p.unitType))
            }
            VoiceParser.Kind.AMBIGUOUS -> {
                val n = r.bare
                when (choice[i].value) {
                    0 -> makeLine(p, true, null, Parse.money(n.toPlainString()), gramStep)
                    1 -> makeLine(p, false, Parse.decimal(n.toPlainString(), 1), null, gramStep)
                    else -> makeLine(p, false, Parse.decimal(n.toPlainString(), 1000), null, gramStep)
                }
            }
            VoiceParser.Kind.NONE -> null
        }
    }

    val lines = results.indices.map { lineFor(it) }

    MkDialog(onDismiss) {
        DialogTitle(t("சரியா?", "Is this right?"))
        Label("\"" + results.joinToString(", ") { it.heard } + "\"")
        Spacer(Modifier.height(12.dp))
        results.forEachIndexed { i, r ->
            val p = override[i].value ?: r.product
            val line = lines[i]
            MkCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), color = mk.card, padding = 14.dp, shape = RoundedCornerShape(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            p?.let { displayName(it, t.ta) } ?: t("பொருள் கிடைக்கல", "Item not found"),
                            color = if (p == null) mk.dangerText else mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                        )
                        when {
                            line != null && line.mode == EntryMode.AMOUNT -> Text(Fmt.rupees(line.amount) + " → " + Fmt.qty(line.qty, line.product.unitType), color = mk.primary, fontSize = 15.sp)
                            line != null -> Label(Fmt.qty(line.qty, line.product.unitType) + " = " + Fmt.rupees(line.amount))
                            p != null -> Label(t("அளவு புரியல", "Quantity not clear"))
                        }
                    }
                    if (p == null && r.name.isNotBlank()) {
                        ChipBtn(t("புதுசா சேர்", "Add new")) { creating = i }
                        Spacer(Modifier.width(6.dp))
                    }
                    ChipBtn(t("மாற்று", "Change")) { picking = i }
                }
                if (r.kind == VoiceParser.Kind.AMBIGUOUS && p != null && p.unitType != UnitType.PIECE) {
                    Spacer(Modifier.height(8.dp))
                    val n = r.bare.toPlainString()
                    val smallU = if (p.unitType == UnitType.VOLUME) "ml" else "g"
                    val bigU = if (p.unitType == UnitType.VOLUME) "L" else "kg"
                    Segmented(listOf("₹$n", "$n $smallU", "$n $bigU"), choice[i].value, { choice[i].value = it })
                }
            }
        }
        val ok = lines.filterNotNull()
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton(t("மறுபடி", "Again"), onClick = onAgain, color = mk.card2, textColor = mk.text, icon = Icons.Filled.Mic, modifier = Modifier.weight(1f))
            PillButton(t("சேர்", "Add") + if (ok.size > 1) " (${ok.size})" else "", onClick = {
                results.forEachIndexed { i, r ->
                    val picked = override[i].value
                    if (picked != null && r.name.isNotBlank() && picked != r.product) onLearn(picked, r.name)
                }
                onAdd(ok)
            }, enabled = ok.isNotEmpty(), modifier = Modifier.weight(1f))
        }
    }

    if (creating >= 0) {
        val idx = creating
        QuickProductDialog(app, results[idx].name, null, gramStep, onDismiss = { creating = -1 }) { p, _, _ ->
            override[idx].value = p
            creating = -1
        }
    }

    if (picking >= 0) {
        val idx = picking
        ProductPickerDialogInline(products, onPick = { override[idx].value = it; picking = -1 }, onDismiss = { picking = -1 })
    }
}

@Composable
private fun ProductPickerDialogInline(products: List<Product>, onPick: (Product) -> Unit, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var q by remember { mutableStateOf("") }
    val list = if (q.isBlank()) products else VoiceParser.search(q, products, 30)
    MkDialog(onDismiss) {
        DialogTitle(t("பொருள் தேர்வு", "Pick item"))
        MkField(q, { q = it }, t("தேடு", "Search"))
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { p ->
                MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(18.dp), onClick = { onPick(p) }) {
                    Text(displayName(p, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}


/** "This item has no price yet": selling price per kg / L / piece, buying price optional. */
@Composable
private fun PriceAskDialog(p: Product, onDismiss: () -> Unit, onSave: (sell: Long, cost: Long?) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var sell by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    val unit = Fmt.rateUnit(p.unitType)
    val sv = Parse.money(sell)
    val cv = Parse.money(cost)
    com.mks.store.ui.MkDialog(onDismiss) {
        com.mks.store.ui.DialogTitle(displayName(p, t.ta))
        Text(t("இதுக்கு இன்னும் விலை போடல. இப்போ சொல்லுங்க:", "This item has no price yet. Enter it now:"), color = mk.text, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        com.mks.store.ui.MkField(sell, { sell = it }, t("விக்கிற விலை", "Selling price"), keyboard = KeyboardType.Decimal, suffix = "₹$unit")
        Spacer(Modifier.height(8.dp))
        com.mks.store.ui.MkField(cost, { cost = it }, t("வாங்கின விலை (தெரிஞ்சா)", "Buying price (if known)"), keyboard = KeyboardType.Decimal, suffix = "₹$unit")
        Label(t("வாங்கின விலை போடலைன்னா லாபம் ₹0-ஆ கணக்காகும். பிறகு மாத்தலாம்.", "Without a buying price the profit counts as ₹0. You can change it later."))
        Spacer(Modifier.height(12.dp))
        PillButton(t("சேமி, பில்லில் சேர்", "Save and add"), enabled = sv != null && sv > 0 && (cv == null || cv <= sv), modifier = Modifier.fillMaxWidth(), onClick = {
            onSave(sv ?: return@PillButton, cv)
        })
    }
}

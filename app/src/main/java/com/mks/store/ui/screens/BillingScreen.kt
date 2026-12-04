package com.mks.store.ui.screens

import androidx.compose.foundation.clickable

import androidx.lifecycle.compose.collectAsStateWithLifecycle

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.Color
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
fun makeLine(p: Product, amountMode: Boolean, qty: Long?, amount: Long?, gramStep: Long, rateOverride: Long? = null): CartLine? {
    val rate = rateOverride?.takeIf { it > 0 } ?: sellRateOf(p)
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

/** One of an owner-made unit: "1 தேங்காய்" (by weight) or "சில்லு ₹5" (fixed price). */
fun unitLine(p: Product, u: com.mks.store.data.ProductUnit, rateOverride: Long? = null): CartLine? {
    val rate = rateOverride?.takeIf { it > 0 } ?: sellRateOf(p)
    val amount = if (u.pricePaise > 0) u.pricePaise else Pricing.amountFor(rate, u.qty, p.unitType)
    if (amount <= 0) return null
    val named = p.copy(nameTa = p.nameTa.ifBlank { p.nameEn } + " · " + u.name, nameEn = p.nameEn.ifBlank { p.nameTa } + " · " + u.name)
    return CartLine(named, u.qty, EntryMode.QTY, rate, p.costPaise, amount, Pricing.amountFor(p.costPaise, u.qty, p.unitType))
}

@Composable
fun BillingScreen(app: MksApp, s: AppSettings, nav: Nav, bill: BillingState, startVoice: Boolean) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val allProducts by app.products.collectAsStateWithLifecycle()
    val products = remember(allProducts, s.showFruit) { s.visible(allProducts) }
    val units by app.units.collectAsStateWithLifecycle()
    /** bulk buyer picked: their price where the item has one */
    fun bulkRate(p: Product): Long? = if (bill.party?.wholesale == true && p.wholesalePaise > 0) p.wholesalePaise else null
    LaunchedEffect(bill.party?.id) {
        if (bill.party?.wholesale == true) {
            for (i in bill.lines.indices) {
                val l = bill.lines[i]
                val w = l.product.wholesalePaise
                if (w > 0 && l.mode == EntryMode.QTY && !l.product.nameTa.contains(" · ")) makeLine(l.product, false, l.qty, null, s.gramStep, w)?.let { bill.lines[i] = it.copy(key = l.key) }
            }
        }
    }
    /** a unit tapped again adds one more of it to the same line */
    fun addUnit(p: Product, u: com.mks.store.data.ProductUnit) {
        val one = unitLine(p, u, bulkRate(p)) ?: return
        val i = bill.lines.indexOfFirst { it.product.id == p.id && it.product.nameTa == one.product.nameTa }
        if (i >= 0) {
            val old = bill.lines[i]
            bill.lines[i] = old.copy(qty = old.qty + one.qty, amount = old.amount + one.amount, cost = old.cost + one.cost)
        } else bill.lines.add(one)
    }
    // how often each item was bought in the last 30 days: most-sold tiles come first
    val since = remember { System.currentTimeMillis() - 30L * 24 * 3600 * 1000 }
    val stats by rememberFlow(initial = emptyList<com.mks.store.data.ItemStat>()) { app.db.dao().observeItemStats(since, Long.MAX_VALUE) }

    var query by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf<Product?>(null) }
    var voiceResults by remember { mutableStateOf<List<VoiceParser.Result>>(emptyList()) }
    var pickParty by remember { mutableStateOf(false) }
    var voiceStarted by remember { mutableStateOf(false) }
    var newItemName by remember { mutableStateOf<String?>(null) }
    var showCart by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CartLine?>(null) }
    // expired stock can not be sold
    var blocked by remember { mutableStateOf<Product?>(null) }
    fun open(p: Product) { if (com.mks.store.ui.Expiry.expired(p)) blocked = p else adding = p }
    var budget by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    var showHeld by remember { mutableStateOf(false) }
    var misc by remember { mutableStateOf(false) }
    val held by rememberFlow(initial = emptyList<com.mks.store.data.HeldBill>()) { app.db.dao().observeHeld() }

    fun remove(line: CartLine) {
        val i = bill.lines.indexOf(line)
        if (i < 0) return
        bill.lines.removeAt(i)
        com.mks.store.ui.UndoState.show(t("${displayName(line.product, t.ta)} நீக்கியாச்சு", "${displayName(line.product, t.ta)} removed")) {
            bill.lines.add(i.coerceAtMost(bill.lines.size), line)
        }
    }
    /** − / + for counted items; 0 removes */
    fun step(line: CartLine, d: Long) {
        val i = bill.lines.indexOfFirst { it.key == line.key }
        if (i < 0) return
        val q = line.qty + d
        if (q <= 0) { remove(line); return }
        makeLine(line.product, false, q, null, s.gramStep, line.sellRate)?.let { bill.lines[i] = it.copy(key = line.key) }
    }
    // 0 = voice, 1 = code, 2 = tiles; the last one used opens next time
    var mode by remember { mutableStateOf(if (startVoice) 0 else when (s.raw["bill_mode"]) { "voice" -> 0; "code" -> 1; else -> 2 }) }

    // Items added before codes existed get one
    LaunchedEffect(products) {
        if (allProducts.any { it.code.isBlank() }) runCatching { app.repo.ensureCodes() }
    }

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

    fun setMode(m: Int) {
        mode = m
        scope.launch { app.repo.put("bill_mode", listOf("voice", "code", "tiles")[m]) }
    }

    /** A counted item tapped on a tile: one more each tap. */
    fun addOne(p: Product) {
        val i = bill.lines.indexOfFirst { it.product.id == p.id && it.mode == EntryMode.QTY }
        if (i >= 0) {
            val old = bill.lines[i]
            makeLine(p, false, old.qty + 1, null, s.gramStep, old.sellRate)?.let { bill.lines[i] = it.copy(key = old.key) }
        } else makeLine(p, false, 1, null, s.gramStep, bulkRate(p))?.let { bill.lines.add(it) }
    }

    fun scan() = com.mks.store.ui.Scan.barcode(ctx, t.ta) { code ->
        val p = products.firstOrNull { it.barcode == code }
        if (p != null) {
            if (com.mks.store.ui.Expiry.expired(p)) blocked = p
            else if (p.unitType == UnitType.PIECE && sellRateOf(p) > 0) {
                addOne(p)
                Toast.makeText(ctx, displayName(p, t.ta) + " +1", Toast.LENGTH_SHORT).show()
            } else adding = p
        } else {
            Toast.makeText(ctx, t("இந்த barcode எந்த பொருளுக்கும் இல்ல. பொருள் மாற்று page-ல சேருங்க.", "Barcode not linked to any item. Add it on the item's edit page."), Toast.LENGTH_LONG).show()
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
            if (bill.lines.isNotEmpty()) {
                IconBtn(Icons.Filled.Pause, t("நிறுத்தி வை", "Hold"), { holding = true }, tint = mk.text, bg = mk.card)
                Spacer(Modifier.width(8.dp))
            }
            val p = bill.party
            Row(
                Modifier.height(44.dp).clip(RoundedCornerShape(50)).background(if (p != null) mk.primaryBg else mk.card)
                    .bounceClick { pickParty = true }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, tint = mk.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(p?.name ?: t("Customer", "Customer"), color = mk.text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 150.dp))
            }
        }

        // Search: by name, by code (V01) or by barcode number
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { MkField(query, { query = it }, t("தேடு: பெயர் / Code", "Search: name / code")) }
            Spacer(Modifier.width(8.dp))
            IconBtn(Icons.Filled.QrCodeScanner, "Barcode", { scan() }, tint = mk.primary, bg = mk.primaryBg, size = 52.dp)
            Spacer(Modifier.width(8.dp))
            IconBtn(Icons.Filled.Add, t("இதர பொருள்", "Other item"), { misc = true }, tint = mk.primary, bg = mk.primaryBg, size = 52.dp)
        }
        if (held.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
                "⏸ " + t("நிறுத்தி வச்ச பில் / order: ${held.size} · திறக்க தட்டு", "Held bills / orders: ${held.size} · tap to open"),
                color = mk.warningText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(mk.warningBg)
                    .clickable { showHeld = true }.padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        if (query.isBlank()) {
            Segmented(listOf("🎤 Voice", "🔢 Code", "⭐ Tiles"), mode, { setMode(it) }, Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(10.dp))
        }

        Box(Modifier.weight(1f)) {
            when {
                query.isNotBlank() -> {
                    // Search off the main thread, after a short pause in typing
                    val found by androidx.compose.runtime.produceState(initialValue = emptyList<Product>(), query, products) {
                        kotlinx.coroutines.delay(120)
                        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            val byCode = com.mks.store.domain.ItemCode.find(query, products)
                            listOfNotNull(byCode) + VoiceParser.search(query, products).filter { it != byCode }
                        }
                    }
                    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(found, key = { it.id }) { p ->
                            MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp), onClick = { open(p) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(com.mks.store.domain.ItemCode.emojiOf(p), fontSize = 24.sp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(displayName(p, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                        Label(Fmt.rateLabel(sellRateOf(p), p.unitType, p.category))
                                    }
                                    Text(p.code, color = mk.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (found.isEmpty()) item {
                            EmptyState(t("கிடைக்கல", "Not found"), t("இந்த பொருள் Stock-ல இல்ல", "This item is not in Stock"))
                            PillButton(t("\"$query\" புதுசா சேர்", "Add \"$query\" as new"), onClick = { newItemName = query }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
                mode == 1 -> CodePad(products, Modifier.fillMaxSize().padding(horizontal = 16.dp)) { open(it) }
                mode == 2 -> TileGrid(products, stats, bill, Modifier.fillMaxSize(), onTap = { p ->
                    if (com.mks.store.ui.Expiry.expired(p)) blocked = p
                    else if (p.unitType == UnitType.PIECE && sellRateOf(p) > 0 && units[p.id].orEmpty().none { !it.forBuy }) addOne(p) else adding = p
                }, onLong = { open(it) })
                else -> LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        MkCard(Modifier.fillMaxWidth(), color = mk.primary, shape = RoundedCornerShape(24.dp), onClick = { listen() }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(52.dp).clip(CircleShape).background(mk.onPrimary), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Mic, contentDescription = null, tint = mk.primary, modifier = Modifier.size(28.dp))
                                }
                                Spacer(Modifier.width(14.dp))
                                Column {
                                    Text(t("தட்டி பேசுங்க", "Tap and speak"), color = mk.onPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                                    Text(t("\"கால் கிலோ பருப்பு, 2 பால்\"", "\"quarter kg dal, 2 milk\""), color = mk.onPrimary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    items(bill.lines, key = { it.key }) { line ->
                        CartRow(line, t.ta, Modifier.animateItem(), onEdit = { editing = line }, onStep = { d -> step(line, d) }) { remove(line) }
                    }
                }
            }
        }

        // Bottom total bar; tap the left side to see the bill
        Row(
            Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(32.dp)).background(mk.card).padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).bounceClick(enabled = bill.lines.isNotEmpty()) { showCart = true }.padding(horizontal = 12.dp, vertical = 4.dp)) {
                Text(t("🧾 ${bill.lines.size} பொருள் · பார்க்க தட்டு", "🧾 ${bill.lines.size} items · tap to see"), color = mk.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(Fmt.rupees(Pricing.roundBill(bill.subtotal, s.roundStep)), color = mk.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
            PillButton(t("பணம் வாங்கு", "Take payment"), onClick = { nav.go(Screen.Payment) }, enabled = bill.lines.isNotEmpty(), height = 60.dp)
        }
    }

    if (showCart) {
        MkDialog({ showCart = false }) {
            DialogTitle(t("பில் (${bill.lines.size})", "Bill (${bill.lines.size})"))
            LazyColumn(Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(bill.lines, key = { it.key }) { line -> CartRow(line, t.ta, Modifier, onEdit = { editing = line }, onStep = { d -> step(line, d) }) { remove(line) } }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(t("₹ இவ்வளவுக்குள்ள", "₹ Fit a budget"), onClick = { budget = true }, color = mk.card2, textColor = mk.text, height = 52.dp, fontSize = 15, modifier = Modifier.weight(1f))
                PillButton(t("சரி", "OK"), onClick = { showCart = false }, height = 52.dp, modifier = Modifier.weight(1f))
            }
        }
        LaunchedEffect(bill.lines.size) { if (bill.lines.isEmpty()) showCart = false }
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
        AddItemDialog(p, s.gramStep, units = units[p.id].orEmpty().filter { !it.forBuy }, onUnit = { u -> addUnit(p, u); adding = null; query = "" },
            bulkRate = bulkRate(p), onDismiss = { adding = null }) { line ->
            bill.lines.add(line)
            adding = null
            query = ""
        }
    }

    editing?.let { line ->
        AddItemDialog(line.product, s.gramStep, initial = line, onDismiss = { editing = null }) { nl ->
            val i = bill.lines.indexOfFirst { it.key == line.key }
            if (i >= 0) bill.lines[i] = nl.copy(key = line.key)
            editing = null
        }
    }
    blocked?.let { p ->
        MkDialog({ blocked = null }) {
            DialogTitle("⛔ " + t("காலாவதி ஆன பொருள்", "Expired item"))
            Text(displayName(p, t.ta) + " · " + com.mks.store.ui.Expiry.fmt(p.expiryDay), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(t("காலாவதி ஆன பொருளை விக்க முடியாது. பழைய stock-ஐ \"வீணானது\"-ல போடுங்க. புது stock வந்திருந்தா தேதியை மாத்துங்க.",
                "Expired stock can't be sold. Put the old stock under Spoiled. If new stock came in, change the date."), color = mk.sub, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(t("தேதி மாத்து", "Change date"), onClick = { blocked = null; nav.go(Screen.ProductEdit(p.id)) }, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
                PillButton(t("சரி", "OK"), onClick = { blocked = null }, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
            }
        }
    }
    if (holding) HoldDialog(onDismiss = { holding = false }) { note, delivery, charge ->
        scope.launch {
            val lines = bill.lines.toList().toMutableList()
            if (charge > 0) {
                val m = app.repo.miscProduct()
                lines += CartLine(m.copy(nameTa = "டெலிவரி கட்டணம்", nameEn = "Delivery charge"), 1, EntryMode.QTY, charge, 0, charge, 0)
            }
            app.repo.holdBill(lines, bill.party?.id, note, delivery)
            bill.clear(); holding = false
            Toast.makeText(ctx, t("நிறுத்தி வச்சாச்சு. மேலே தட்டி திறக்கலாம்.", "Held. Tap the bar above to open it again."), Toast.LENGTH_SHORT).show()
        }
    }
    if (showHeld) MkDialog({ showHeld = false }) {
        DialogTitle(t("நிறுத்தி வச்சவை", "Held bills / orders"))
        val byId = allProducts.associateBy { it.id }
        LazyColumn(Modifier.height(380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(held, key = { it.id }) { h ->
                val lines = remember(h.id, byId.size) { com.mks.store.data.HeldCodec.decode(h.data, byId) }
                MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(16.dp)) {
                    Text(
                        (if (h.delivery) "📞 " else "⏸ ") + Fmt.time(h.createdAt) + " · " + t("${lines.size} பொருள்", "${lines.size} items") + " · " + Fmt.rupees(lines.sumOf { it.amount }),
                        color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                    )
                    if (h.note.isNotBlank()) Label(h.note)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(t("திற", "Open"), onClick = {
                            scope.launch {
                                // a bill already on screen is put on hold first, nothing is lost
                                if (bill.lines.isNotEmpty()) app.repo.holdBill(bill.lines.toList(), bill.party?.id, t("தானா நிறுத்தியது", "Held automatically"), false)
                                bill.clear()
                                bill.lines.addAll(lines)
                                bill.party = h.partyId?.let { app.db.dao().party(it) }
                                app.repo.deleteHeld(h.id)
                                showHeld = false
                            }
                        }, height = 44.dp, fontSize = 15, modifier = Modifier.weight(1f))
                        PillButton(t("நீக்கு", "Delete"), onClick = { scope.launch { app.repo.deleteHeld(h.id) } },
                            color = mk.dangerBg, textColor = mk.dangerText, height = 44.dp, fontSize = 15, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
    if (misc) MiscItemDialog(onDismiss = { misc = false }) { name, amount, cost ->
        scope.launch {
            val m = app.repo.miscProduct()
            val n = name.ifBlank { t("இதர பொருள்", "Other item") }
            bill.lines.add(CartLine(m.copy(nameTa = n, nameEn = n), 1, EntryMode.QTY, amount, cost, amount, cost))
            misc = false
        }
    }
    if (budget) BudgetDialog(bill, s, onDismiss = { budget = false }, onEdit = { budget = false; editing = it })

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

/** Letter + number pad: P V F G O, then 0–9. "V" "0" "1" → tomato. */
@Composable
private fun CodePad(products: List<Product>, modifier: Modifier, onPick: (Product) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var letter by remember { mutableStateOf<Char?>(null) }
    var digits by remember { mutableStateOf("") }
    val code = letter?.let { l -> digits.toIntOrNull()?.takeIf { it > 0 }?.let { com.mks.store.domain.ItemCode.format(l, it) } }
    val match = code?.let { c -> products.firstOrNull { it.code == c } }

    fun ok() {
        val p = match ?: return
        onPick(p); letter = null; digits = ""
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // What has been typed and what it finds
        MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((letter?.toString() ?: "_") + " " + digits.ifEmpty { "__" }, color = mk.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(96.dp))
                Column(Modifier.weight(1f)) {
                    when {
                        match != null -> {
                            Text(com.mks.store.domain.ItemCode.emojiOf(match) + " " + displayName(match, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Label(Fmt.rupees(sellRateOf(match)) + Fmt.rateUnit(match.unitType))
                        }
                        code != null -> Text(t("$code இல்ல", "No item $code"), color = mk.dangerText, fontSize = 15.sp)
                        letter == null -> Label(t("எழுத்து தட்டுங்க", "Tap a letter"))
                        else -> Label(t("எண் தட்டுங்க", "Type the number"))
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.mks.store.domain.ItemCode.groups.filter { com.mks.store.ui.Shelf.showFruit || it.letter != 'F' }.forEach { g ->
                val sel = letter == g.letter
                Column(
                    Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(16.dp)).background(if (sel) mk.primary else mk.primaryBg)
                        .bounceClick { letter = g.letter; digits = "" },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Text(g.letter.toString(), color = if (sel) mk.onPrimary else mk.primary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(if (t.ta) g.ta else g.en, color = if (sel) mk.onPrimary else mk.primary, fontSize = 12.sp, maxLines = 1)
                }
            }
        }
        val keys = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "OK"))
        keys.forEach { row ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { k ->
                    val isOk = k == "OK"
                    val enabled = !isOk || match != null
                    Box(
                        Modifier.weight(1f).fillMaxSize().clip(RoundedCornerShape(16.dp))
                            .background(if (isOk) (if (enabled) mk.primary else mk.card2) else mk.card)
                            .bounceClick(enabled = enabled) {
                                when (k) {
                                    "⌫" -> if (digits.isNotEmpty()) digits = digits.dropLast(1) else letter = null
                                    "OK" -> ok()
                                    else -> if (letter != null && digits.length < 3) digits += k
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (isOk) t("சேர்", "Add") else k, color = if (isOk) (if (enabled) mk.onPrimary else mk.sub) else mk.text, fontSize = if (isOk) 18.sp else 24.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Big picture buttons: most-sold first, or one shelf group. Counted items go +1 per tap. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TileGrid(
    products: List<Product>,
    stats: List<com.mks.store.data.ItemStat>,
    bill: BillingState,
    modifier: Modifier,
    onTap: (Product) -> Unit,
    onLong: (Product) -> Unit
) {
    val mk = LocalMk.current
    val t = LocalTx.current
    // null = most sold, else a shelf group ("" = others)
    var cat by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf(false) }
    val sold = remember(stats) { stats.associate { it.productId to it.bills } }
    // how much of each item is already in the bill, worked out once per change (not per tile)
    val inBillQty = bill.lines.groupBy { it.product.id }
    val shown = remember(products, sold, cat, picked) {
        if (!picked) {
            val top = products.filter { (sold[it.id] ?: 0) > 0 }.sortedByDescending { sold[it.id] ?: 0 }.take(24)
            if (top.size >= 12) top else top + products.filter { it !in top }.sortedBy { it.code }.take(24 - top.size)
        } else products.filter { inCategory(it, cat) }.sortedBy { it.code }
    }
    Column(modifier) {
        androidx.compose.foundation.lazy.LazyRow(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ChipBtn(t("⭐ அதிகம்", "⭐ Top"), selected = !picked) { picked = false } }
            val cats = com.mks.store.domain.Catalog.categories.filter { com.mks.store.ui.Shelf.showFruit || it != com.mks.store.domain.Catalog.FRUIT }
            items(cats.size) { i ->
                val c = cats[i]
                ChipBtn(c, selected = picked && cat == c) { picked = true; cat = c }
            }
            item { ChipBtn(t("மற்றவை", "Others"), selected = picked && cat == "") { picked = true; cat = "" } }
        }
        androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
            columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(104.dp),
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(shown.size, key = { shown[it].id }, contentType = { 0 }) { i ->
                val p = shown[i]
                val rate = sellRateOf(p)
                val inBill = inBillQty[p.id].orEmpty()
                val count = if (p.unitType == UnitType.PIECE) inBill.sumOf { it.qty } else inBill.size.toLong()
                Box(
                    Modifier.height(124.dp).clip(RoundedCornerShape(20.dp)).background(if (inBill.isNotEmpty()) mk.primaryBg else mk.card)
                        .combinedClickable(onClick = { onTap(p) }, onLongClick = { onLong(p) })
                ) {
                    Column(Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(com.mks.store.domain.ItemCode.emojiOf(p), fontSize = 30.sp)
                        Text(displayName(p, t.ta), color = mk.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 16.sp,
                            overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text(if (rate > 0) Fmt.rateLabel(rate, p.unitType, p.category) else t("விலை இல்ல", "No price"), color = if (rate > 0) mk.primary else mk.warningText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    Text(p.code, color = mk.sub, fontSize = 10.sp, modifier = Modifier.align(Alignment.TopStart).padding(6.dp))
                    val left = com.mks.store.ui.Expiry.daysLeft(p.expiryDay)
                    if (left != null && left <= 7) {
                        Text(if (left < 0) t("காலாவதி", "Expired") else if (left == 0L) t("இன்று", "Today") else t("$left நாள்", "${left}d"),
                            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (left < 0) mk.danger else mk.warning).padding(horizontal = 6.dp, vertical = 1.dp))
                    }
                    if (count > 0) {
                        // pieces: how many; weight: how much (500g)
                        val badge = if (p.unitType == UnitType.PIECE) count.toString() else Fmt.qty(inBill.sumOf { it.qty }, p.unitType)
                        Text(badge, color = mk.onPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).clip(RoundedCornerShape(12.dp)).background(mk.primary).padding(horizontal = 7.dp, vertical = 3.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CartRow(line: CartLine, ta: Boolean, modifier: Modifier, onEdit: () -> Unit, onStep: (Long) -> Unit, onRemove: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val p = line.product
    val amountMode = line.mode == EntryMode.AMOUNT
    val special = line.sellRate != sellRateOf(p)
    MkCard(modifier.fillMaxWidth(), color = if (amountMode) mk.primaryBg else mk.card, padding = 12.dp, shape = RoundedCornerShape(22.dp), onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(com.mks.store.domain.ItemCode.emojiOf(p), fontSize = 24.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(displayName(p, ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Fmt.qty(line.qty, p.unitType), color = if (amountMode) mk.primary else mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    "× " + Fmt.rupees(line.sellRate) + Fmt.rateUnit(p.unitType) + (if (special) t(" · சிறப்பு விலை", " · special") else "") + "  ·  ✎",
                    color = mk.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (p.unitType == UnitType.PIECE && !amountMode) {
                IconBtn(Icons.Filled.Remove, "−", { onStep(-1) }, tint = mk.text, bg = mk.card2, size = 44.dp)
                Text(line.qty.toString(), color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
                IconBtn(Icons.Filled.Add, "+", { onStep(1) }, tint = mk.onPrimary, bg = mk.primary, size = 44.dp)
                Spacer(Modifier.width(16.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(Fmt.rupees(line.amount), color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                IconBtn(Icons.Filled.Close, t("நீக்கு", "Remove"), onRemove, tint = mk.dangerText, bg = mk.dangerBg, size = 40.dp)
            }
        }
    }
}

/** Put the bill aside: a customer who forgot something, or a phone / delivery order. */
@Composable
private fun HoldDialog(onDismiss: () -> Unit, onHold: (String, Boolean, Long) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var note by remember { mutableStateOf("") }
    var delivery by remember { mutableStateOf(false) }
    var charge by remember { mutableStateOf("") }
    MkDialog(onDismiss) {
        DialogTitle(t("பில்லை நிறுத்தி வை", "Hold this bill"))
        MkField(note, { note = it }, t("குறிப்பு (பெயர், முகவரி…)", "Note (name, address…)"))
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("📞 Phone order / டெலிவரி", "📞 Phone order / delivery"), color = mk.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = delivery, onCheckedChange = { delivery = it })
        }
        if (delivery) MkField(charge, { charge = it }, t("டெலிவரி கட்டணம் (இருந்தா)", "Delivery charge (if any)"), keyboard = KeyboardType.Decimal, suffix = "₹")
        Spacer(Modifier.height(12.dp))
        PillButton(t("நிறுத்தி வை", "Hold"), onClick = { onHold(note, delivery, if (delivery) Parse.money(charge) ?: 0L else 0L) }, modifier = Modifier.fillMaxWidth())
    }
}

/** Something not in the list (or a bag / deposit returned): a name and a price, no stock. */
@Composable
private fun MiscItemDialog(onDismiss: () -> Unit, onAdd: (String, Long, Long) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var back by remember { mutableStateOf(false) }
    val a = Parse.money(amount)
    MkDialog(onDismiss) {
        DialogTitle(t("இதர பொருள்", "Other item"))
        Segmented(listOf(t("➕ விக்கிறது", "➕ Selling"), t("➖ திருப்பி (deposit)", "➖ Refund (deposit)")), if (back) 1 else 0, { back = it == 1 })
        Spacer(Modifier.height(8.dp))
        MkField(name, { name = it }, t("பெயர் (உதா: பை, பாட்டில்)", "Name (e.g. bag, bottle)"))
        Spacer(Modifier.height(8.dp))
        MkField(amount, { amount = it }, t("தொகை", "Amount"), keyboard = KeyboardType.Decimal, suffix = "₹", big = true)
        if (!back) {
            Spacer(Modifier.height(8.dp))
            MkField(cost, { cost = it }, t("வாங்கின விலை (தெரிஞ்சா; காலி = லாபம் கணக்கில்ல)", "Cost (if known; empty = no profit counted)"), keyboard = KeyboardType.Decimal, suffix = "₹")
        }
        Spacer(Modifier.height(12.dp))
        PillButton(t("சேர்", "Add"), enabled = a != null && a > 0, onClick = {
            val v = a ?: return@PillButton
            // unknown cost = same as the price, so no made-up profit
            val c = if (back) 0L else Parse.money(cost)?.coerceAtMost(v) ?: v
            onAdd(name.trim(), if (back) -v else v, if (back) 0L else c)
        }, modifier = Modifier.fillMaxWidth())
    }
}

/** "They only have ₹50": shows how much is over and lets the owner cut lines down. Nothing changes by itself. */
@Composable
private fun BudgetDialog(bill: BillingState, s: AppSettings, onDismiss: () -> Unit, onEdit: (CartLine) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var text by remember { mutableStateOf("") }
    val limit = Parse.money(text)
    val total = Pricing.roundBill(bill.subtotal, s.roundStep)
    MkDialog(onDismiss) {
        DialogTitle(t("Customer-கிட்ட எவ்வளவு இருக்கு?", "How much do they have?"))
        MkField(text, { text = it }, t("தொகை", "Amount"), keyboard = KeyboardType.Decimal, suffix = "₹")
        Spacer(Modifier.height(10.dp))
        if (limit != null && limit > 0) {
            val over = total - limit
            if (over <= 0) Text("✓ " + t("போதும். இன்னும் ", "Fits. ") + Fmt.rupees(-over) + t(" மீதி", " to spare"), color = mk.successText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            else {
                Text(Fmt.rupees(over) + t(" கூடுதல். எதை குறைக்கணும்? தொடுங்க:", " over. Tap a line to cut it down:"), color = mk.dangerText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(bill.lines.sortedByDescending { it.amount }, key = { it.key }) { l ->
                        MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(16.dp), onClick = { onEdit(l) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(displayName(l.product, t.ta), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                    Label(Fmt.qty(l.qty, l.product.unitType))
                                }
                                Text(Fmt.rupees(l.amount), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        PillButton(t("மூடு", "Close"), onClick = onDismiss, color = mk.card2, textColor = mk.text, modifier = Modifier.fillMaxWidth())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddItemDialog(
    p: Product, gramStep: Long, initial: CartLine? = null,
    units: List<com.mks.store.data.ProductUnit> = emptyList(), onUnit: ((com.mks.store.data.ProductUnit) -> Unit)? = null,
    /** bulk buyer's price, used unless a special price is typed */
    bulkRate: Long? = null,
    onDismiss: () -> Unit, onAdd: (CartLine) -> Unit
) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val isPiece = p.unitType == UnitType.PIECE
    val big = if (p.unitType == UnitType.VOLUME) "L" else "kg"
    val small = if (p.unitType == UnitType.VOLUME) "ml" else "g"
    val normalRate = sellRateOf(p)
    // Editing a line already in the bill: start from what it is now
    val startAmount = initial?.mode == EntryMode.AMOUNT
    val startBig = initial == null || isPiece || startAmount || initial.qty % 1000 == 0L
    var amountMode by remember { mutableStateOf(startAmount) }
    var bigUnit by remember { mutableStateOf(startBig) }
    var text by remember {
        mutableStateOf(
            when {
                initial == null -> ""
                startAmount -> Fmt.moneyInput(initial.amount)
                isPiece -> initial.qty.toString()
                startBig -> (initial.qty / 1000).toString()
                else -> initial.qty.toString()
            }
        )
    }
    var priceText by remember { mutableStateOf(initial?.takeIf { it.sellRate != normalRate }?.let { Fmt.moneyInput(it.sellRate) } ?: "") }
    var showPrice by remember { mutableStateOf(priceText.isNotEmpty()) }
    val special = Parse.money(priceText)?.takeIf { it > 0 } ?: bulkRate
    val rate = special ?: normalRate

    val line = if (amountMode) {
        makeLine(p, true, null, Parse.money(text), gramStep, special)
    } else {
        val factor = if (isPiece) 1L else if (bigUnit) 1000L else 1L
        makeLine(p, false, Parse.decimal(text, factor), null, gramStep, special)
    }

    MkDialog(onDismiss) {
        DialogTitle(displayName(p, t.ta))
        Label(Fmt.rateLabel(rate, p.unitType, p.category) + " · Stock " + Fmt.qty(p.currentStock, p.unitType))
        if (rate <= 0) Text(t("இந்த பொருளுக்கு விலை வைக்கல", "No price set for this item"), color = mk.dangerText, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        // the owner's own units: 1 தேங்காய், அரை மூடி, சில்லு, டஜன் … one tap adds it
        if (units.isNotEmpty() && onUnit != null && initial == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                units.forEach { u ->
                    val amt = if (u.pricePaise > 0) u.pricePaise else Pricing.amountFor(rate, u.qty, p.unitType)
                    Column(
                        Modifier.clip(RoundedCornerShape(16.dp)).background(mk.primary).clickable { onUnit(u) }.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(u.name, color = mk.onPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(Fmt.rupees(amt) + if (u.pricePaise == 0L && p.unitType != UnitType.PIECE) " (≈" + Fmt.qty(u.qty, p.unitType) + ")" else "", color = mk.onPrimary, fontSize = 13.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Label(t("இல்லைன்னா எடை / அளவு போடுங்க:", "Or enter the weight / quantity:"))
            Spacer(Modifier.height(8.dp))
        }
        if (!isPiece) {
            Segmented(listOf(t("அளவு", "Quantity"), t("₹ தொகை", "₹ Amount")), if (amountMode) 1 else 0, { amountMode = it == 1; text = "" })
            Spacer(Modifier.height(12.dp))
        }
        // which unit the number is in: big and clear
        val isVol = p.unitType == UnitType.VOLUME
        val bigName = if (isVol) t("லிட்டர்", "Litre") else t("கிலோ", "Kilo")
        val smallName = if (isVol) "ml" else t("கிராம்", "Gram")
        if (!amountMode && !isPiece) {
            Segmented(listOf("$bigName ($big)", "$smallName ($small)"), if (bigUnit) 0 else 1, { bigUnit = it == 0; text = "" })
            Spacer(Modifier.height(12.dp))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                amountMode -> listOf(10L, 20L, 30L, 50L, 100L).forEach { r ->
                    ChipBtn("₹$r", selected = text == r.toString()) { text = r.toString() }
                }
                isPiece -> listOf(1, 2, 3, 5, 10).forEach { n -> ChipBtn("$n", selected = text == n.toString()) { text = n.toString() } }
                else -> {
                    val q = if (bigUnit) Parse.decimal(text, 1000L) else Parse.decimal(text, 1L)
                    listOf(
                        50L to "50 $small", 100L to "100 $small",
                        250L to (if (isVol) t("கால் லிட்டர்", "¼ L") else t("கால் கிலோ", "¼ kg")) + " (250$small)",
                        500L to (if (isVol) t("அரை லிட்டர்", "½ L") else t("அரை கிலோ", "½ kg")) + " (500$small)",
                        1000L to "1 $big", 2000L to "2 $big"
                    ).forEach { (g, label) ->
                        ChipBtn(label, selected = q == g) {
                            if (g >= 1000) { bigUnit = true; text = (g / 1000).toString() } else { bigUnit = false; text = g.toString() }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        MkField(
            text, { text = it },
            when {
                amountMode -> t("தொகை", "Amount")
                isPiece -> t("எண்ணிக்கை", "Count")
                bigUnit -> t("அளவு ($bigName)", "Quantity ($bigName)")
                else -> t("அளவு ($smallName)", "Quantity ($smallName)")
            },
            keyboard = if (isPiece) KeyboardType.Number else KeyboardType.Decimal,
            suffix = when {
                amountMode -> "₹"
                isPiece -> t("எண்", "pcs")
                bigUnit -> big
                else -> small
            },
            big = true
        )
        Spacer(Modifier.height(12.dp))
        // the result: both the weight and the money, in big type
        if (line != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(mk.primaryBg).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(Fmt.qty(line.qty, p.unitType), color = mk.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("=", color = mk.sub, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 8.dp))
                Text(Fmt.rupees(line.amount), color = mk.primary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            }
        } else Spacer(Modifier.height(56.dp))
        if (line != null && line.qty > p.currentStock) {
            Spacer(Modifier.height(8.dp))
            com.mks.store.ui.WarnBox(t("Stock-ல இவ்வளவு இல்ல", "Not enough stock"))
        }
        Spacer(Modifier.height(10.dp))
        if (showPrice) {
            MkField(priceText, { priceText = it }, t("இந்த பில்லுக்கு மட்டும் விலை", "Price for this bill only"), keyboard = KeyboardType.Decimal, suffix = "₹" + Fmt.rateUnit(p.unitType))
            Label(t("சாதாரண விலை ", "Normal price ") + Fmt.rupees(normalRate) + Fmt.rateUnit(p.unitType) + t(" மாறாது", " stays the same"))
        } else ChipBtn(t("₹ விலை மாற்று (இந்த பில் மட்டும்)", "₹ Special price (this bill)")) { showPrice = true }
        Spacer(Modifier.height(14.dp))
        PillButton(if (initial != null) t("மாற்று", "Update") else t("சேர்", "Add"), onClick = { line?.let(onAdd) }, enabled = line != null, modifier = Modifier.fillMaxWidth())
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

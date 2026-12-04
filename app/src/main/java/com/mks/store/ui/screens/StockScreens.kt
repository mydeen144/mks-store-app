package com.mks.store.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import com.mks.store.ui.ListPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.mks.store.MksApp
import com.mks.store.data.MarginType
import com.mks.store.data.Party
import com.mks.store.data.PartyType
import com.mks.store.data.Product
import com.mks.store.data.PurchaseLine
import com.mks.store.data.UnitType
import com.mks.store.domain.Fmt
import com.mks.store.domain.Parse
import com.mks.store.domain.Pricing
import com.mks.store.domain.VoiceParser
import com.mks.store.ui.AppSettings
import com.mks.store.ui.BottomNav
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
import com.mks.store.data.MoveType
import com.mks.store.ui.Tab
import com.mks.store.ui.rememberFlow
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- Stock list

@Composable
fun StockScreen(app: MksApp, s: AppSettings, nav: Nav, lowOnly: Boolean) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val stockUnits by app.units.collectAsStateWithLifecycle()
    val allP by app.products.collectAsStateWithLifecycle()
    val products = s.visible(allP)
    var filter by remember { mutableStateOf(if (lowOnly) 1 else 0) }
    var q by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf<String?>(null) }

    val shown = products
        .filter {
            when (filter) {
                1 -> com.mks.store.domain.StockLevel.isLow(it.currentStock, it.minStock, it.fullStock, s.lowPct)
                2 -> it.costPaise == 0L
                3 -> it.isDaily
                else -> true
            }
        }
        .filter { inCategory(it, cat) }
        .let { list ->
            if (q.isBlank()) list
            else {
                val byCode = com.mks.store.domain.ItemCode.find(q, list)
                listOfNotNull(byCode) + VoiceParser.search(q, list, 300).filter { it != byCode }
            }
        }
    val stockCtx = androidx.compose.ui.platform.LocalContext.current

    Column(Modifier.fillMaxSize()) {
        Header("Stock") {
            IconBtn(Icons.Filled.Print, t("Code list", "Code list"), {
                val f = ListPdf.write(stockCtx, "MKS_codes", codeListText(products, t.ta))
                ListPdf.share(stockCtx, f)
            }, tint = mk.primary, bg = mk.primaryBg)
            Spacer(Modifier.width(8.dp))
            IconBtn(Icons.Filled.Add, t("பொருள் சேர்", "Add item"), { nav.go(Screen.ProductEdit(null)) }, tint = mk.onPrimary, bg = mk.primary)
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniAction(t("சரக்கு வாங்கினது", "Purchase"), Modifier.weight(1f), mk.primary, mk.onPrimary) { nav.go(Screen.Purchase) }
                    MiniAction(t("இன்றைய விலை", "Today's price"), Modifier.weight(1f), mk.card, mk.text) { nav.go(Screen.TodayPrice()) }
                    MiniAction(t("வீட்டுக்கு", "Home use"), Modifier.weight(1f), mk.card, mk.text) { nav.go(Screen.HomeUse) }
                }
                Spacer(Modifier.height(10.dp))
                Segmented(listOf(t("எல்லாம்", "All"), t("குறைவு", "Low"), t("விலை இல்ல", "No price"), t("தினசரி", "Daily")), filter, { filter = it })
                Spacer(Modifier.height(10.dp))
                com.mks.store.ui.CategoryChips(cat, { cat = it })
                Spacer(Modifier.height(10.dp))
                MkField(q, { q = it }, t("தேடு", "Search"))
                Spacer(Modifier.height(4.dp))
            }
            if (shown.isEmpty()) {
                item {
                    if (products.isEmpty()) EmptyState(t("இன்னும் பொருள் இல்ல", "No items yet"), t("மேல + தட்டி பொருள் சேருங்க", "Tap + above to add items"))
                    else EmptyState(t("ஒன்னும் இல்ல", "Nothing here"), t("எல்லாம் போதுமான அளவு இருக்கு", "All good"))
                }
            }
            items(shown, key = { it.id }) { p ->
                // weight items with a "1 தேங்காய்" unit: also show about how many pieces
                val each = stockUnits[p.id]?.firstOrNull { !it.forBuy && it.pricePaise == 0L && p.unitType != UnitType.PIECE }
                val approx = if (each != null && p.currentStock > 0) "≈ " + (p.currentStock / each.qty) + " × " + each.name.removePrefix("1 ") else ""
                StockRow(p, t.ta, Modifier.animateItem(), s.lowPct, approx) { nav.go(Screen.ProductEdit(p.id)) }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        BottomNav(Tab.STOCK) { nav.tab(it) }
    }
}

@Composable
private fun MiniAction(label: String, modifier: Modifier, bg: androidx.compose.ui.graphics.Color, fg: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    MkCard(modifier.height(64.dp), color = bg, padding = 10.dp, shape = RoundedCornerShape(20.dp), onClick = onClick) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun StockRow(p: Product, ta: Boolean, modifier: Modifier, pct: Int = com.mks.store.domain.StockLevel.DEFAULT_PCT, approx: String = "", onClick: () -> Unit) {
    val mk = LocalMk.current
    val low = com.mks.store.domain.StockLevel.isLow(p.currentStock, p.minStock, p.fullStock, pct)
    val warn = !low && com.mks.store.domain.StockLevel.isLow(p.currentStock, p.minStock * 2, p.fullStock, pct * 2)
    val barColor = when {
        low -> mk.danger
        warn -> mk.warning
        else -> mk.success
    }
    val target = com.mks.store.domain.StockLevel.fraction(p.currentStock, p.fullStock)?.coerceAtLeast(0.03f)
        ?: if (p.minStock > 0) (p.currentStock.toFloat() / (p.minStock * 4f)).coerceIn(0.03f, 1f) else 1f
    val anim = remember { Animatable(0f) }
    LaunchedEffect(target) { anim.animateTo(target, spring(dampingRatio = 0.7f, stiffness = 120f)) }

    MkCard(modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(22.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (p.code.isNotBlank()) {
                Text(p.code, color = mk.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(mk.primaryBg).padding(horizontal = 6.dp, vertical = 2.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(displayName(p, ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                Fmt.qty(p.currentStock, p.unitType) + if (approx.isNotEmpty()) "\n$approx" else "", fontSize = 16.sp, fontWeight = FontWeight.Bold,
                color = if (low) mk.dangerText else if (warn) mk.warningText else mk.successText
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(mk.card2)) {
            Box(Modifier.fillMaxWidth(anim.value).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(barColor))
        }
        Spacer(Modifier.height(6.dp))
        val cost = Fmt.rupees(p.costPaise)
        val sell = Fmt.rupees(sellRateOf(p))
        Label("min " + Fmt.qty(p.minStock, p.unitType) + " · " + cost + " → " + sell + Fmt.rateUnit(p.unitType))
    }
}

// ---------------------------------------------------------------- Add / edit product

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ProductEditScreen(app: MksApp, s: AppSettings, nav: Nav, id: Long?) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf(id == null) }
    var original by remember { mutableStateOf<Product?>(null) }

    var nameTa by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var aliases by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(UnitType.WEIGHT) }
    var cost by remember { mutableStateOf("") }
    var marginMode by remember { mutableStateOf(if (id == null) 2 else 0) } // 0 = %, 1 = ₹ per unit, 2 = selling price
    var margin by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    // what the voice heard, shown so a wrong hearing is seen at once
    var heardText by remember { mutableStateOf("") }
    var lotCostTotal by remember { mutableStateOf<Long?>(null) }
    var lotSellTotal by remember { mutableStateOf<Long?>(null) }
    var minStock by remember { mutableStateOf("") }
    var stock by remember { mutableStateOf("") }
    var daily by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var lotDialog by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("") }
    var barcode by remember { mutableStateOf("") }
    var mrp by remember { mutableStateOf("") }
    var lossText by remember { mutableStateOf("") }
    var comp by remember { mutableStateOf("") }
    var expiry by remember { mutableStateOf(0L) }
    var wholesale by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val rules by androidx.compose.runtime.produceState(initialValue = com.mks.store.domain.PriceEngine.defaults.associateBy { it.category }) { value = app.repo.priceRules() }
    val learned by androidx.compose.runtime.produceState(initialValue = emptyMap<Long, Int>(), id) {
        if (id != null) app.db.dao().product(id)?.let { value = app.repo.learnedLoss(listOf(it)) }
    }

    val factor = if (unit == UnitType.PIECE) 1L else 1000L

    // quantity heard by voice, so a later answer "300" can be worked out per kg
    var lotQty by remember { mutableStateOf(0L) }

    // One sentence fills the form, said in any style:
    // "கத்திரிக்காய் நம்ம இரண்டரைக் கிலோ 250 ரூபாய், 300 ரூபாய்க்கு விற்கணும்"
    val listen = rememberVoice { heard ->
        val h = bestHeard(heard, emptyList()) ?: return@rememberVoice
        heardText = h.text
        lotCostTotal = if (h.qty > 0 && !h.costIsPerUnit) h.cost else null
        lotSellTotal = if (h.qty > 0 && !h.sellIsPerUnit) h.sell else null
        if (h.name.isNotBlank()) {
            val tamil = h.name.any { it in '\u0B80'..'\u0BFF' }
            if (tamil || h.nameKnown) nameTa = h.name else nameEn = h.name
        }
        if (h.nameEn.isNotBlank()) nameEn = h.nameEn
        h.unitType?.let { unit = it }
        if (h.qty > 0) lotQty = h.qty
        h.costPerUnit?.let { cost = Fmt.moneyInput(it) }
        h.marginBp?.let { marginMode = 0; margin = java.math.BigDecimal.valueOf(it).movePointLeft(2).stripTrailingZeros().toPlainString() }
        h.marginFixed?.let { marginMode = 1; margin = Fmt.moneyInput(it) }
        h.sellPerUnit?.let { marginMode = 2; margin = Fmt.moneyInput(it) }
        error = ""
    }

    // Only what is still missing, one question at a time
    val missing: Slot? = when {
        nameTa.isBlank() && nameEn.isBlank() -> Slot.NAME
        Parse.money(cost) == null -> Slot.COST
        id == null && marginMode == 2 && margin.isBlank() && lotQty > 0 -> Slot.SELL
        else -> null
    }
    val listenSlot = rememberVoice { alts ->
        when (missing) {
            Slot.NAME -> {
                val h = bestHeard(alts, emptyList()) ?: return@rememberVoice
                nameTa = if (h.nameKnown) h.name else alts.first().trim()
                if (h.nameEn.isNotBlank()) nameEn = h.nameEn
                h.unitType?.let { unit = it }
            }
            Slot.COST -> {
                val a = alts.firstNotNullOfOrNull { VoiceParser.priceAnswerFull(it, lotQty, unit) } ?: return@rememberVoice
                cost = Fmt.moneyInput(a.perUnit); unit = a.unitType
                if (a.qty > 0) { lotQty = a.qty; lotCostTotal = a.total }
            }
            Slot.SELL -> {
                val a = alts.firstNotNullOfOrNull { VoiceParser.priceAnswerFull(it, lotQty, unit) } ?: return@rememberVoice
                marginMode = 2; margin = Fmt.moneyInput(a.perUnit)
                if (a.qty > 0) lotSellTotal = a.total
            }
            null -> {}
        }
        error = ""
    }

    LaunchedEffect(id) {
        if (id != null) {
            val p = app.db.dao().product(id)
            if (p != null) {
                original = p
                nameTa = p.nameTa; nameEn = p.nameEn; aliases = p.aliases; unit = p.unitType
                cost = Fmt.moneyInput(p.costPaise)
                marginMode = if (p.marginType == MarginType.PERCENT) 0 else 1
                margin = if (p.marginType == MarginType.PERCENT) java.math.BigDecimal.valueOf(p.marginValue).movePointLeft(2).stripTrailingZeros().toPlainString()
                else Fmt.moneyInput(p.marginValue)
                val f = if (p.unitType == UnitType.PIECE) 1L else 1000L
                minStock = if (p.minStock == 0L) "" else java.math.BigDecimal.valueOf(p.minStock).divide(java.math.BigDecimal.valueOf(f)).stripTrailingZeros().toPlainString()
                stock = java.math.BigDecimal.valueOf(p.currentStock).divide(java.math.BigDecimal.valueOf(f)).stripTrailingZeros().toPlainString()
                daily = p.isDaily
                category = p.category
                code = p.code; emoji = p.emoji; barcode = p.barcode
                mrp = if (p.mrpPaise > 0) Fmt.moneyInput(p.mrpPaise) else ""
                lossText = if (p.lossBp >= 0) java.math.BigDecimal.valueOf(p.lossBp.toLong()).movePointLeft(2).stripTrailingZeros().toPlainString() else ""
                comp = if (p.compPaise > 0) Fmt.moneyInput(p.compPaise) else ""
                expiry = p.expiryDay
                wholesale = if (p.wholesalePaise > 0) Fmt.moneyInput(p.wholesalePaise) else ""
            }
            loaded = true
        }
    }

    val costP = Parse.money(cost)
    // Fair price: real cost after the usual loss, then the group's profit range
    val rule = rules[category] ?: com.mks.store.domain.PriceEngine.defaultFor(category)
    val mrpP = Parse.money(mrp)?.takeIf { it > 0 } ?: 0L
    val ownLoss = lossText.takeIf { it.isNotBlank() }?.let { Parse.percentBp(it)?.toInt() }
    val lossUsed = ownLoss ?: id?.let { learned[it] } ?: rule.lossBp
    val suggestions = if (costP != null) com.mks.store.domain.PriceEngine.suggest(costP, lossUsed, rule, mrpP) else emptyList()
    val balanced = suggestions.getOrNull(minOf(1, suggestions.size - 1))
    // selling price left empty = the balanced fair price
    val defaultMargin = marginMode == 2 && margin.isBlank()
    val marginPercent = marginMode == 0
    val marginV: Long? = when {
        defaultMargin -> balanced?.let { it.price - (costP ?: 0L) }
        marginMode == 0 -> Parse.percentBp(margin)
        marginMode == 1 -> Parse.money(margin)
        else -> {
            val sp = Parse.money(margin)
            if (sp != null && costP != null && sp >= costP) sp - costP else null
        }
    }
    val sell = if (costP != null && marginV != null) Pricing.sellRate(costP, if (marginPercent) MarginType.PERCENT else MarginType.FIXED, marginV) else null
    val unitLabel = when (unit) {
        UnitType.WEIGHT -> "kg"
        UnitType.VOLUME -> "L"
        else -> "pcs"
    }

    fun save() {
        if (nameTa.isBlank() && nameEn.isBlank()) { error = t("பெயர் போடுங்க", "Enter a name"); return }
        if (costP == null) { error = t("வாங்கின விலை போடுங்க", "Enter the cost price"); return }
        if (marginV == null) {
            error = if (marginMode == 2) t("விக்கிற விலை போடுங்க (வாங்கின விலையை விட கம்மியா இருக்கக்கூடாது)", "Enter a selling price not below cost")
            else t("லாபம் போடுங்க (0 கூட போடலாம்)", "Enter margin (0 is fine)")
            return
        }
        if (mrpP > 0 && sell != null && sell > mrpP) { error = t("விலை MRP ${Fmt.rupees(mrpP)}-ஐ விட அதிகமா இருக்கக்கூடாது", "Price cannot be above MRP ${Fmt.rupees(mrpP)}"); return }
        if (lossText.isNotBlank() && ownLoss == null) { error = t("இழப்பு % சரியில்ல", "Loss % is not valid"); return }
        val minV = if (minStock.isBlank()) 0L else Parse.decimal(minStock, factor)
        if (minV == null) { error = t("Min stock சரியில்ல", "Min stock is not valid"); return }
        val stockV: Long? = if (stock.isBlank()) null else {
            val sign = if (stock.trim().startsWith("-")) -1L else 1L
            val v = Parse.decimal(stock.trim().removePrefix("-"), factor)
            if (v == null) { error = t("Stock சரியில்ல", "Stock is not valid"); return }
            v * sign
        }
        val base = original
        val p = Product(
            id = base?.id ?: 0L,
            nameTa = nameTa.trim(), nameEn = nameEn.trim(),
            aliases = aliases.split(',').map { it.trim() }.filter { it.isNotEmpty() }.joinToString(","),
            unitType = unit, costPaise = costP,
            marginType = if (marginPercent) MarginType.PERCENT else MarginType.FIXED, marginValue = marginV,
            minStock = minV, currentStock = base?.currentStock ?: 0L, isDaily = daily, isActive = true,
            category = category,
            code = code, emoji = emoji, barcode = barcode.filter { it.isLetterOrDigit() },
            mrpPaise = mrpP, lossBp = ownLoss?.coerceIn(0, com.mks.store.domain.PriceEngine.MAX_LOSS_BP) ?: -1,
            compPaise = Parse.money(comp)?.takeIf { it > 0 } ?: 0L,
            expiryDay = expiry,
            wholesalePaise = Parse.money(wholesale)?.takeIf { it > 0 } ?: 0L
        )
        scope.launch {
            try {
                val others = app.db.dao().allProducts().filter { it.id != p.id }
                val c = com.mks.store.domain.ItemCode.normalize(code)
                if (code.isNotBlank() && c == null) { error = t("Code இப்படி இருக்கணும்: V01, G12", "Code should look like V01, G12"); return@launch }
                if (c != null && others.any { it.code == c }) { error = t("$c வேற பொருளுக்கு இருக்கு", "$c is used by another item"); return@launch }
                val bc = p.barcode
                if (bc.isNotEmpty()) others.firstOrNull { it.barcode == bc }?.let { o ->
                    error = t("இந்த barcode ${displayName(o, true)}-க்கு இருக்கு", "This barcode belongs to ${o.nameEn.ifBlank { o.nameTa }}"); return@launch
                }
                if (base != null && stockV != null && stockV != base.currentStock && reason.isBlank()) {
                    error = t("Stock ஏன் மாறுதுன்னு காரணம் தேர்ந்தெடுங்க", "Pick why the stock is changing"); return@launch
                }
                app.repo.saveProduct(p.copy(code = c ?: (original?.code ?: "")), stockV, reason)
                nav.back()
            } catch (e: Exception) {
                error = e.message ?: "Error"
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Header(if (id == null) t("புது பொருள்", "New item") else t("பொருள் மாற்று", "Edit item"), onBack = { nav.back() }) {
            if (id != null) IconBtn(Icons.Filled.Delete, t("நீக்கு", "Delete"), { confirmDelete = true }, tint = mk.dangerText)
        }
        if (!loaded) return@Column
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 1. Speak
            MkCard(Modifier.fillMaxWidth(), color = mk.primary, shape = RoundedCornerShape(28.dp), onClick = { listen() }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(60.dp).clip(androidx.compose.foundation.shape.CircleShape).background(mk.onPrimary), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.Icon(Icons.Filled.Mic, contentDescription = null, tint = mk.primary, modifier = Modifier.size(32.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t("தட்டி பேசுங்க", "Tap and speak"), color = mk.onPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(t("\"கத்திரிக்காய் 2.5 கிலோ 250 ரூபா, 300-க்கு விக்கணும்\"", "\"brinjal 2.5 kg 250, sell for 300\""), color = mk.onPrimary, fontSize = 13.sp)
                    }
                }
            }

            // 2. What was understood
            if (heardText.isNotBlank()) {
                MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Text("🗣 \"" + heardText + "\"", color = mk.sub, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(nameTa.ifBlank { nameEn.ifBlank { "—" } }, color = mk.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    val q = lotQty
                    Row {
                        Text(t("வாங்கினது", "Bought"), color = mk.sub, fontSize = 16.sp, modifier = Modifier.width(90.dp))
                        Text(
                            when {
                                costP == null -> "—"
                                q > 0 && lotCostTotal != null -> Fmt.qty(q, unit) + " = " + Fmt.rupees(lotCostTotal!!) + "  →  " + Fmt.rupees(costP) + "/" + unitLabel
                                else -> Fmt.rupees(costP) + "/" + unitLabel
                            },
                            color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row {
                        Text(t("விக்கிறது", "Sells at"), color = mk.sub, fontSize = 16.sp, modifier = Modifier.width(90.dp))
                        Text(
                            when {
                                sell == null -> "—"
                                q > 0 && lotSellTotal != null -> Fmt.qty(q, unit) + " = " + Fmt.rupees(lotSellTotal!!) + "  →  " + Fmt.rupees(sell) + "/" + unitLabel
                                defaultMargin -> Fmt.rupees(sell) + "/" + unitLabel + t(" (நியாய விலை)", " (fair price)")
                                else -> Fmt.rupees(sell) + "/" + unitLabel
                            },
                            color = mk.successText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (sell != null) {
                        val pv = amountPreview(sell, unit, s.gramStep)
                        if (pv.isNotEmpty()) Text(pv, color = mk.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (missing != null) {
                        Spacer(Modifier.height(10.dp))
                        PillButton(
                            slotQuestion(t, missing, lotQty, unit), onClick = { listenSlot() }, icon = Icons.Filled.Mic,
                            color = mk.primaryBg, textColor = mk.primary, modifier = Modifier.fillMaxWidth(), height = 48.dp, fontSize = 15
                        )
                    }
                }
            }

            // 3. The few fields that matter
            MkField(nameTa, { nameTa = it }, t("பெயர்", "Name"))
            Segmented(listOf(t("கிலோ", "Kilo"), t("லிட்டர்", "Litre"), t("எண்ணிக்கை", "Pieces")),
                when (unit) { UnitType.WEIGHT -> 0; UnitType.VOLUME -> 1; else -> 2 },
                { unit = listOf(UnitType.WEIGHT, UnitType.VOLUME, UnitType.PIECE)[it] })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MkField(cost, { cost = it; lotCostTotal = null }, t("வாங்கின விலை", "Bought at"), keyboard = KeyboardType.Decimal, suffix = "₹/$unitLabel", modifier = Modifier.weight(1f))
                MkField(
                    margin, { margin = it; lotSellTotal = null },
                    when (marginMode) {
                        0 -> t("லாபம்", "Margin")
                        1 -> t("லாபம் ₹", "Margin ₹")
                        else -> t("விக்கிற விலை", "Sell at")
                    },
                    keyboard = KeyboardType.Decimal,
                    suffix = if (marginMode == 0) "%" else "₹/$unitLabel",
                    modifier = Modifier.weight(1f)
                )
            }
            if (heardText.isBlank() && sell != null) {
                Text(
                    t("விக்கிறது ", "Sells at ") + Fmt.rupees(sell) + "/" + unitLabel + (if (defaultMargin) t(" (நியாய விலை)", " (fair price)") else "") +
                        amountPreview(sell, unit, s.gramStep).let { if (it.isEmpty()) "" else "\n" + it },
                    color = mk.sub, fontSize = 14.sp
                )
            }
            if (costP != null && costP > 0) FairPricePanel(
                cost = costP, lossBp = lossUsed, lossSource = when { ownLoss != null -> 0; id != null && learned[id] != null -> 1; else -> 2 },
                rule = rule, mrp = mrpP, comp = Parse.money(comp) ?: 0L, sell = sell, unitLabel = unitLabel, suggestions = suggestions
            ) { price -> marginMode = 2; margin = Fmt.moneyInput(price); lotSellTotal = null }

            // 4. Everything else, out of the way
            Text(
                if (more) t("▲ குறைவா காட்டு", "▲ Show less") else t("▼ மேலும் விவரம்", "▼ More details"),
                color = mk.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { more = !more }.padding(vertical = 6.dp)
            )
            if (more) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MkField(mrp, { mrp = it }, "MRP", keyboard = KeyboardType.Decimal, suffix = "₹/$unitLabel", modifier = Modifier.weight(1f))
                    MkField(comp, { comp = it }, t("பக்கத்து கடை விலை", "Nearby shop price"), keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipBtn(if (expiry > 0) "📅 " + t("காலாவதி ", "Expires ") + com.mks.store.ui.Expiry.fmt(expiry) else t("📅 காலாவதி தேதி", "📅 Expiry date"), selected = expiry > 0) {
                        com.mks.store.ui.Expiry.pick(ctx, expiry) { expiry = it }
                    }
                    if (expiry > 0) ChipBtn("✕") { expiry = 0L }
                }
                MkField(wholesale, { wholesale = it }, t("மொத்த விலை (ஹோட்டல், கடைக்காரங்களுக்கு)", "Wholesale price (hotels, shops)"), keyboard = KeyboardType.Decimal, suffix = "₹/$unitLabel")
                MkField(lossText, { lossText = it }, t("இழப்பு % (காலி = தானா)", "Loss % (empty = automatic)"), keyboard = KeyboardType.Decimal, suffix = "%")
                Label(t("கெட்டது, உடைஞ்சது, பிரிக்கும்போது குறைஞ்சது. உதா: தேங்காய் 10-ல 1 கெட்டா 10%.", "Spoiled, broken or lost while splitting. E.g. 1 bad coconut in 10 = 10%."))
                MkField(nameEn, { nameEn = it }, t("English பெயர்", "English name"))
                MkField(aliases, { aliases = it }, t("வேறு பெயர்கள் (comma போட்டு)", "Other names, comma separated"), singleLine = false)
                Label(t("வகை", "Group"))
                com.mks.store.ui.CategoryChips(category.takeIf { it.isNotEmpty() } ?: "", { category = it ?: "" })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    MkField(code, { code = it.uppercase().take(4) }, t("பில் Code (V01)", "Bill code (V01)"), modifier = Modifier.weight(1f))
                    MkField(barcode, { barcode = it.filter { ch -> ch.isLetterOrDigit() } }, "Barcode", keyboard = KeyboardType.Number, modifier = Modifier.weight(1.4f))
                    IconBtn(Icons.Filled.QrCodeScanner, "Scan", { com.mks.store.ui.Scan.barcode(ctx, t.ta) { barcode = it } }, tint = mk.primary, bg = mk.primaryBg)
                }
                if (id == null && code.isBlank()) Label(t("Code போடலைன்னா app தானா கொடுக்கும்", "Leave code empty and the app picks one"))
                Label(t("Tile படம்", "Tile picture"))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EMOJIS.size) { i ->
                        val e = EMOJIS[i]
                        val sel = e == emoji || (i == 0 && emoji.isBlank())
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(if (sel) mk.primaryBg else mk.card)
                                .clickable { emoji = if (i == 0) "" else e },
                            contentAlignment = Alignment.Center
                        ) { Text(if (i == 0) "Auto" else e, fontSize = if (i == 0) 11.sp else 22.sp, color = mk.text) }
                    }
                }
                Label(t("லாபம் எப்படி போடணும்?", "Set margin as"))
                Segmented(listOf(t("% லாபம்", "% Margin"), t("₹ லாபம்", "₹ Margin"), t("விக்கிற விலை", "Sell price")), marginMode, { marginMode = it; margin = "" })
                ChipBtn(t("மொத்த விலையில இருந்து கணக்கு", "Work out from lot price")) { lotDialog = true }
                MkField(minStock, { minStock = it }, t("இதுக்கு கீழே போனா alert ($unitLabel)", "Low stock alert at ($unitLabel)"), keyboard = KeyboardType.Decimal)
                MkField(stock, { stock = it }, if (id == null) t("இப்போ இருக்கிற stock ($unitLabel)", "Opening stock ($unitLabel)") else t("உண்மையான stock ($unitLabel)", "Actual stock ($unitLabel)"), keyboard = KeyboardType.Decimal)
                // stock changed by hand: say why (kept in the history)
                val orig = original
                val newStock = if (stock.isBlank()) null else Parse.decimal(stock.trim().removePrefix("-"), factor)?.let { if (stock.trim().startsWith("-")) -it else it }
                if (orig != null && newStock != null && newStock != orig.currentStock) {
                    Label(t("ஏன் மாறுது?", "Why is it changing?"))
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(t("எண்ணி பார்த்தது", "Counted"), t("கெட்டுப்போனது", "Spoiled"), t("தப்பா போட்டது", "Entry mistake"), t("பிரிக்கும்போது குறைஞ்சது", "Lost while splitting"), t("வேற", "Other"))
                            .forEach { r -> ChipBtn(r, selected = reason == r) { reason = r } }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(t("தினசரி விலை மாறும்", "Price changes daily"), color = mk.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Switch(checked = daily, onCheckedChange = { daily = it })
                }
            }
            if (id != null) original?.let { UnitsEditor(app, it, nav) }
            if (id != null) {
                Text(
                    if (showHistory) t("▲ வரலாறு மறை", "▲ Hide history") else t("▼ Stock / விலை வரலாறு", "▼ Stock / price history"),
                    color = mk.primary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { showHistory = !showHistory }.padding(vertical = 6.dp)
                )
                if (showHistory) ItemHistory(app, id, unit)
            }
            if (error.isNotEmpty()) Text(error, color = mk.dangerText, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
        }
        PillButton(t("சேமி", "Save"), onClick = { save() }, icon = Icons.Filled.Check, height = 60.dp, modifier = Modifier.fillMaxWidth().padding(16.dp))
    }

    if (lotDialog) {
        LotRateDialog(
            nameTa.ifBlank { nameEn }.ifBlank { t("பொருள்", "Item") }, unit,
            if (marginPercent) MarginType.PERCENT else MarginType.FIXED, marginV ?: 0L, s.gramStep,
            onDismiss = { lotDialog = false }
        ) { c, sellPerUnit ->
            cost = Fmt.moneyInput(c)
            if (sellPerUnit != null) {
                marginMode = 2
                margin = Fmt.moneyInput(sellPerUnit)
            }
            lotDialog = false
        }
    }

    if (confirmDelete && id != null) {
        ConfirmDialog(
            t("நீக்கவா?", "Remove item?"),
            t("பழைய பில்கள் அப்படியே இருக்கும்", "Old bills stay as they are"),
            t("நீக்கு", "Remove"),
            onYes = {
                scope.launch {
                    app.repo.deactivateProduct(id); confirmDelete = false; nav.back()
                    com.mks.store.ui.UndoState.show(t("பொருள் நீக்கியாச்சு", "Item deleted")) { app.repo.restoreProduct(id) }
                }
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

// ---------------------------------------------------------------- Today's price

@Composable
fun TodayPriceScreen(app: MksApp, s: AppSettings, nav: Nav, missingOnly: Boolean = false) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val allP by app.products.collectAsStateWithLifecycle()
    val products = s.visible(allP)
    // 0 = daily items, 1 = items with no price yet, 2 = all
    var mode by remember { mutableStateOf(if (missingOnly) 1 else 0) }
    val edits = remember { mutableStateMapOf<Long, String>() }
    // productId -> selling price per unit, when the owner gave one
    val sellEdits = remember { mutableStateMapOf<Long, Long>() }
    var lotFor by remember { mutableStateOf<Product?>(null) }

    // Voice: a whole price list in one go —
    // "தக்காளி 5 கிலோ 150, 200-க்கு விக்கணும், வெங்காயம் 40, கத்திரி 2 கிலோ 100"
    var heardText by remember { mutableStateOf("") }
    val heardLines = remember { mutableStateListOf<VoiceParser.PriceLine>() }
    var addNew by remember { mutableStateOf<VoiceParser.PriceLine?>(null) }
    val listen = rememberVoice { heard ->
        // the hearing that gives the most items wins
        val best = heard.map { it to VoiceParser.priceList(it, products) }.maxByOrNull { (_, l) -> l.count { it.product != null } * 10 + l.size }
        heardText = best?.first ?: heard.firstOrNull() ?: ""
        heardLines.clear()
        val got = best?.second ?: emptyList()
        heardLines.addAll(got)
        for (line in got) {
            val p = line.product ?: continue
            val c = line.costPerUnit ?: p.costPaise
            edits[p.id] = Fmt.moneyInput(c)
            val sellU = line.sellPerUnit
            if (sellU != null && sellU >= c) sellEdits[p.id] = sellU else sellEdits.remove(p.id)
            if (mode == 0 && !p.isDaily) mode = 2
        }
        if (got.isEmpty()) Toast.makeText(ctx, t("புரியல. உதா: \"தக்காளி 5 கிலோ 150, வெங்காயம் 40\"", "Didn't get it. e.g. \"tomato 5 kg 150, onion 40\""), Toast.LENGTH_LONG).show()
    }

    var search by remember { mutableStateOf("") }
    val list = when (mode) {
        0 -> products.filter { it.isDaily }
        1 -> products.filter { it.costPaise == 0L || edits.containsKey(it.id) }
        else -> products
    }.filter { search.isBlank() || it.nameTa.contains(search, true) || it.nameEn.contains(search, true) || it.aliases.contains(search, true) }
    val changes = edits.mapNotNull { (id, txt) ->
        val v = Parse.money(txt) ?: return@mapNotNull null
        val p = products.firstOrNull { it.id == id } ?: return@mapNotNull null
        if (v == p.costPaise && !sellEdits.containsKey(id)) null else id to v
    }.toMap()

    Column(Modifier.fillMaxSize()) {
        Header(t("இன்றைய விலை", "Today's price"), onBack = { nav.back() }, subtitle = t("வாங்கின விலை போடுங்க, இல்ல பேசுங்க", "Type the buying price, or speak")) {
            IconBtn(Icons.Filled.Mic, t("பேசு", "Speak"), { listen() }, tint = mk.onPrimary, bg = mk.primary)
        }
        Segmented(
            listOf(t("தினசரி", "Daily"), t("விலை இல்ல", "No price"), t("எல்லாம்", "All")), mode, { mode = it },
            Modifier.padding(horizontal = 16.dp)
        )
        MkField(search, { search = it }, t("பொருள் தேடு", "Search item"), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp))
        if (heardText.isNotBlank()) {
            MkCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), padding = 14.dp, shape = RoundedCornerShape(22.dp)) {
                HeardText(heardText, inCard = true) { heardText = ""; heardLines.clear() }
                for (line in heardLines) {
                    val u = Fmt.rateUnit(line.unitType)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(line.product?.let { displayName(it, t.ta) } ?: line.name, color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            val buy = line.costPerUnit?.let {
                                t("வாங்க ", "Buy ") + (line.costTotal?.let { tot -> Fmt.qty(line.qty, line.unitType) + " = " + Fmt.rupees(tot) + " → " } ?: "") + Fmt.rupees(it) + u
                            }
                            val sell = line.sellPerUnit?.let { t("விக்க ", "Sell ") + Fmt.rupees(it) + u }
                            Text(listOfNotNull(buy, sell).joinToString("  ·  "), color = mk.sub, fontSize = 13.sp)
                        }
                        if (line.product == null) ChipBtn(t("+ சேர்", "+ Add")) { addNew = line }
                        else Icon(Icons.Filled.Check, contentDescription = null, tint = mk.successText, modifier = Modifier.size(22.dp))
                    }
                }
                Text(
                    if (heardLines.isEmpty()) t("எந்த பொருளும் புரியல. 🎤 தட்டி மறுபடி சொல்லுங்க", "Didn't understand any item. Tap 🎤 and say it again")
                    else t("சரியா இருந்தா கீழ சேமி தட்டுங்க", "If it's right, tap Save below"),
                    color = if (heardLines.isEmpty()) mk.dangerText else mk.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)
                )
            }
        } else {
            Text(
                t("Mic தட்டி எல்லா விலையும் ஒரே தடவை சொல்லுங்க: \"தக்காளி 5 கிலோ 150, 200-க்கு விக்கணும், வெங்காயம் 40\"", "Tap mic and say all prices at once: \"tomato 5 kg 150, sell 200, onion 40\""),
                color = mk.sub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (list.isEmpty()) item {
                if (mode == 1) EmptyState(t("எல்லா பொருளுக்கும் விலை இருக்கு", "Every item has a price"), " ")
                else EmptyState(t("தினசரி பொருள் இல்ல", "No daily items"), t("பொருள் edit-ல \"தினசரி விலை மாறும்\" on பண்ணுங்க", "Turn on \"Price changes daily\" in an item"))
            }
            items(list, key = { it.id }) { p ->
                val txt = edits[p.id] ?: Fmt.moneyInput(p.costPaise)
                val newCost = Parse.money(txt)
                val newSell = sellEdits[p.id] ?: if (newCost != null) Pricing.sellRate(newCost, p.marginType, p.marginValue) else null
                MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(18.dp), color = if (changes.containsKey(p.id)) mk.primaryBg else mk.card) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(displayName(p, t.ta), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (newSell != null && newSell > 0) t("விக்க ", "Sell ") + Fmt.rupees(newSell) + Fmt.rateUnit(p.unitType)
                                else t("விலை இன்னும் இல்ல", "No price yet"),
                                color = if (newSell != null && newSell > 0) mk.successText else mk.sub, fontSize = 13.sp, maxLines = 1
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.width(112.dp)) {
                            MkField(txt, { edits[p.id] = it; sellEdits.remove(p.id) }, "₹" + Fmt.rateUnit(p.unitType), keyboard = KeyboardType.Decimal)
                        }
                        Spacer(Modifier.width(6.dp))
                        IconBtn(Icons.Filled.Calculate, t("மொத்த விலை", "Lot price"), { lotFor = p }, tint = mk.primary, bg = mk.primaryBg, size = 44.dp)
                    }
                }
            }
        }
        PillButton(
            t("சேமி", "Save") + if (changes.isNotEmpty()) " (${changes.size})" else "",
            onClick = {
                scope.launch {
                    app.repo.updateCosts(changes, sellEdits.toMap())
                    edits.clear()
                    sellEdits.clear()
                    Toast.makeText(ctx, t("விலை மாத்தியாச்சு", "Prices updated"), Toast.LENGTH_SHORT).show()
                }
            },
            enabled = changes.isNotEmpty(), icon = Icons.Filled.Check, height = 60.dp,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
    }

    addNew?.let { line ->
        QuickProductDialog(app, line.name, line.heard, s.gramStep, onDismiss = { addNew = null }) { _, _, _ ->
            heardLines.remove(line)
            addNew = null
        }
    }

    lotFor?.let { p ->
        LotRateDialog(displayName(p, t.ta), p.unitType, p.marginType, p.marginValue, s.gramStep, onDismiss = { lotFor = null }) { cost, sellPerUnit ->
            edits[p.id] = Fmt.moneyInput(cost)
            if (sellPerUnit != null) sellEdits[p.id] = sellPerUnit else sellEdits.remove(p.id)
            lotFor = null
        }
    }
}

// ---------------------------------------------------------------- Purchase entry

@Composable
fun PurchaseScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines = remember { mutableStateListOf<PurchaseLine>() }
    var supplier by remember { mutableStateOf<Party?>(null) }
    var pickSupplier by remember { mutableStateOf(false) }
    var pickProduct by remember { mutableStateOf(false) }
    var lineFor by remember { mutableStateOf<Product?>(null) }
    var prefillQty by remember { mutableStateOf(0L) }
    var prefillAmount by remember { mutableStateOf(0L) }
    var newItem by remember { mutableStateOf<VoiceParser.Heard?>(null) }
    var paid by remember { mutableStateOf("") }
    var discText by remember { mutableStateOf("") }
    var transText by remember { mutableStateOf("") }
    var showCosts by remember { mutableStateOf(false) }
    var paidUpi by remember { mutableStateOf(false) }
    val products by app.products.collectAsStateWithLifecycle()

    // Voice: "கத்திரிக்காய் 2.5 கிலோ 100 ரூபா" adds the line straight away
    var heardText by remember { mutableStateOf("") }
    val listen = rememberVoice { heard ->
        var added = false
        heardText = heard.firstOrNull() ?: ""
        for (h in heard) {
            heardText = h
            for (part in VoiceParser.splitByItems(h, products)) {
                val r = VoiceParser.understand(part, products)
                val p = r.product
                if (p == null) {
                    // Not in Stock yet: add it right here; missing details are asked one by one
                    if (r.name.isNotBlank()) {
                        newItem = r; added = true; break
                    }
                    continue
                }
                val total = r.cost ?: r.amounts.firstOrNull()
                if (r.qty > 0 && total != null && total > 0) {
                    val lineTotal = if (r.costIsPerUnit) Pricing.amountFor(total, r.qty, p.unitType) else total
                    lines.add(PurchaseLine(p, r.qty, lineTotal, r.sellPerUnit)); added = true
                } else {
                    prefillQty = r.qty
                    prefillAmount = total ?: 0L
                    lineFor = p; added = true
                }
            }
            if (added) break
        }
        if (!added) Toast.makeText(ctx, t("புரியல. உதா: \"கத்திரிக்காய் 2.5 கிலோ 100 ரூபா\"", "Didn't get it. e.g. \"brinjal 2.5 kg 100 rupees\""), Toast.LENGTH_LONG).show()
    }
    var updateCost by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    val linesTotal = lines.sumOf { it.amount }
    val discP = (Parse.money(discText) ?: 0L).coerceIn(0L, linesTotal)
    val transP = Parse.money(transText) ?: 0L
    // what the supplier gets; transport is paid separately and goes into the item cost
    val total = linesTotal - discP
    val paidV = if (paid.isBlank()) total else Parse.money(paid)
    val credit = if (paidV != null && paidV < total) total - paidV else 0L
    val extra = if (paidV != null && paidV > total) paidV - total else 0L
    var keepExtra by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Header(t("சரக்கு வாங்கினது", "Purchase"), onBack = { nav.back() }) {
            IconBtn(Icons.Filled.History, t("பழைய சரக்கு", "Past purchases"), { nav.go(Screen.Purchases) })
            IconBtn(Icons.Filled.Mic, t("பேசு", "Speak"), { listen() }, tint = mk.onPrimary, bg = mk.primary)
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (heardText.isNotBlank()) item { HeardText(heardText) { heardText = "" } }
            item {
                PillButton(
                    supplier?.name ?: t("Supplier தேர்வு (விருப்பம்)", "Pick supplier (optional)"),
                    onClick = { pickSupplier = true }, color = mk.card, textColor = mk.text, height = 52.dp, fontSize = 15,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            items(lines, key = { it.key }) { l ->
                MkCard(Modifier.fillMaxWidth().animateItem(), padding = 14.dp, shape = RoundedCornerShape(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(displayName(l.product, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            val rate = if (l.qty > 0) Pricing.roundDiv(l.amount * Pricing.divisor(l.product.unitType), l.qty) else 0L
                            Label(Fmt.qty(l.qty, l.product.unitType) + " · " + Fmt.rupees(rate) + Fmt.rateUnit(l.product.unitType) +
                                (l.sellPerUnit?.let { t(" · விற்பனை ", " · sell ") + Fmt.rupees(it) + Fmt.rateUnit(l.product.unitType) } ?: ""))
                        }
                        Text(Fmt.rupees(l.amount), color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        IconBtn(Icons.Filled.Close, t("நீக்கு", "Remove"), { lines.remove(l) }, tint = mk.sub, bg = mk.card2, size = 40.dp)
                    }
                }
            }
            item {
                PillButton(t("பொருள் சேர்", "Add item"), onClick = { pickProduct = true }, icon = Icons.Filled.Add, color = mk.primaryBg, textColor = mk.primary, modifier = Modifier.fillMaxWidth())
            }
            if (lines.isNotEmpty()) item {
                Spacer(Modifier.height(6.dp))
                if (showCosts || discText.isNotBlank() || transText.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MkField(discText, { discText = it; error = "" }, t("Supplier தள்ளுபடி", "Supplier discount"), keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
                        MkField(transText, { transText = it; error = "" }, t("போக்குவரத்து / கூலி", "Transport / loading"), keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
                    }
                    Label(t("இவை பொருள் அடக்க விலையில சேரும் (செலவுல சேராது). போக்குவரத்து கல்லாவுல இருந்து போனதா கணக்கு.",
                        "These go into each item's cost (not into expenses). Transport is taken as paid from the drawer."))
                    if (discP > 0) Text(t("Supplier-க்கு: ", "To supplier: ") + Fmt.rupees(total), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                } else {
                    ChipBtn(t("+ தள்ளுபடி / போக்குவரத்து", "+ Discount / transport")) { showCosts = true }
                    Spacer(Modifier.height(6.dp))
                }
                MkField(paid, { paid = it; error = "" }, t("கொடுத்த பணம் (காலி = முழுசா)", "Paid now (empty = full)"), keyboard = KeyboardType.Decimal, suffix = "₹")
                Spacer(Modifier.height(6.dp))
                Segmented(listOf(t("💵 கல்லாவுல இருந்து", "💵 From drawer"), "📱 UPI"), if (paidUpi) 1 else 0, { paidUpi = it == 1 })
                if (credit > 0) Text(t("Supplier-க்கு பாக்கி ", "Due to supplier ") + Fmt.rupees(credit), color = mk.dangerText, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
                if (extra > 0) {
                    Text(t("Supplier தர வேண்டிய சில்லறை ", "Change due from supplier ") + Fmt.rupees(extra), color = mk.successText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(6.dp))
                    Segmented(listOf(t("✅ வாங்கிட்டேன்", "✅ Got it"), t("📥 அவரிடம் வரவு", "📥 They keep it")), if (keepExtra) 1 else 0, { keepExtra = it == 1 })
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text(t("வாங்கின விலையை update பண்ணு", "Update cost price"), color = mk.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Switch(checked = updateCost, onCheckedChange = { updateCost = it })
                }
                if (error.isNotEmpty()) Text(error, color = mk.dangerText, fontSize = 15.sp)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(32.dp)).background(mk.card).padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Label(t("மொத்தம்", "Total"))
                Text(Fmt.rupees(total), color = mk.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            PillButton(t("சேமி", "Save"), enabled = lines.isNotEmpty() && paidV != null && !saving, height = 60.dp, onClick = {
                if (credit > 0 && supplier == null) {
                    error = t("பாக்கிக்கு Supplier தேர்வு பண்ணுங்க", "Pick a supplier for the balance"); return@PillButton
                }
                if (extra > 0 && keepExtra && supplier == null) {
                    error = t("வரவுக்கு Supplier தேர்வு பண்ணுங்க", "Pick the supplier who keeps the change"); return@PillButton
                }
                saving = true
                scope.launch {
                    try {
                        app.repo.savePurchase(supplier?.id, lines.toList(), paidV ?: total, updateCost, keepChange = keepExtra && extra > 0,
                            discountPaise = discP, extraPaise = transP.coerceAtLeast(0), paidUpi = paidUpi)
                        Toast.makeText(ctx, t("Stock-ல சேர்த்தாச்சு", "Added to stock"), Toast.LENGTH_SHORT).show()
                        nav.back()
                    } catch (e: Exception) {
                        error = e.message ?: "Error"; saving = false
                    }
                }
            })
        }
    }

    if (pickSupplier) PartyPickerDialog(app, PartyType.SUPPLIER, onPick = { supplier = it; pickSupplier = false }, onDismiss = { pickSupplier = false })
    if (pickProduct) ProductPickerDialog(app, onPick = { prefillQty = 0; prefillAmount = 0; lineFor = it; pickProduct = false }, onDismiss = { pickProduct = false })
    lineFor?.let { p ->
        PurchaseLineDialog(p, s.gramStep, prefillQty, prefillAmount, app.units.value[p.id].orEmpty().filter { it.forBuy }, onDismiss = { lineFor = null }) { lines.add(it); lineFor = null }
    }
    newItem?.let { r ->
        QuickProductDialog(app, r.name, r, s.gramStep, onDismiss = { newItem = null }) { p, qty, total ->
            newItem = null
            if (qty > 0 && total != null && total > 0) {
                lines.add(PurchaseLine(p, qty, total))
            } else {
                prefillQty = qty; prefillAmount = 0L; lineFor = p
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PurchaseLineDialog(p: Product, gramStep: Long, initialQty: Long, initialAmount: Long, packs: List<com.mks.store.data.ProductUnit>, onDismiss: () -> Unit, onAdd: (PurchaseLine) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val factor = if (p.unitType == UnitType.PIECE) 1L else 1000L
    val unitLabel = when (p.unitType) { UnitType.WEIGHT -> "kg"; UnitType.VOLUME -> "L"; else -> "pcs" }
    var qty by remember {
        mutableStateOf(if (initialQty > 0) java.math.BigDecimal.valueOf(initialQty).divide(java.math.BigDecimal.valueOf(factor)).stripTrailingZeros().toPlainString() else "")
    }
    var amount by remember { mutableStateOf(Fmt.moneyInput(initialAmount)) }
    var expiry by remember { mutableStateOf(0L) }
    // bought in bags / boxes: count them, the app works out the kg / pieces
    var pack by remember { mutableStateOf<com.mks.store.data.ProductUnit?>(null) }
    val dctx = androidx.compose.ui.platform.LocalContext.current
    val q = pack?.let { pk -> Parse.decimal(qty, 1000L)?.let { it * pk.qty / 1000 } } ?: Parse.decimal(qty, factor)
    val a = Parse.money(amount)
    val rate = if (q != null && q > 0 && a != null) Pricing.roundDiv(a * factor, q) else null
    MkDialog(onDismiss) {
        DialogTitle(displayName(p, t.ta))
        if (packs.isNotEmpty()) {
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChipBtn(unitLabel, selected = pack == null) { pack = null; qty = "" }
                packs.forEach { pk -> ChipBtn(pk.name + " (" + Fmt.qty(pk.qty, p.unitType) + ")", selected = pack == pk) { pack = pk; qty = "" } }
            }
            Spacer(Modifier.height(8.dp))
        }
        MkField(qty, { qty = it }, pack?.let { t("எத்தனை ${it.name}", "How many ${it.name}") } ?: t("எவ்வளவு வாங்கினீங்க", "Quantity bought"), keyboard = KeyboardType.Decimal, suffix = pack?.name ?: unitLabel)
        if (pack != null && q != null) Label("= " + Fmt.qty(q, p.unitType))
        Spacer(Modifier.height(8.dp))
        MkField(amount, { amount = it }, t("மொத்த விலை", "Total price"), keyboard = KeyboardType.Decimal, suffix = "₹")
        Spacer(Modifier.height(8.dp))
        Text(if (rate != null) Fmt.rupees(rate) + " / $unitLabel" else " ", color = mk.primary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (rate != null) {
            val sell = Pricing.sellRate(rate, p.marginType, p.marginValue)
            Label(t("விக்கிற விலை ", "Sells at ") + Fmt.rupees(sell) + " / $unitLabel")
            val pv = amountPreview(sell, p.unitType, gramStep)
            if (pv.isNotEmpty()) Text(pv, color = mk.text, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(10.dp))
        // packet items: the date printed on the pack
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChipBtn(if (expiry > 0) "📅 " + com.mks.store.ui.Expiry.fmt(expiry) else t("📅 காலாவதி தேதி (இருந்தா)", "📅 Expiry date (if any)"), selected = expiry > 0) {
                com.mks.store.ui.Expiry.pick(dctx, expiry) { expiry = it }
            }
            if (expiry > 0) ChipBtn("✕") { expiry = 0L }
        }
        Spacer(Modifier.height(12.dp))
        PillButton(t("சேர்", "Add"), onClick = { if (q != null && q > 0 && a != null) onAdd(PurchaseLine(p, q, a, expiryDay = expiry)) }, enabled = q != null && q > 0 && a != null, modifier = Modifier.fillMaxWidth())
    }
}

// ---------------------------------------------------------------- Home use

@Composable
fun HomeUseScreen(app: MksApp, s: AppSettings, nav: Nav, waste: Boolean = false) {
    val moveType = if (waste) com.mks.store.data.MoveType.WASTE else com.mks.store.data.MoveType.HOME_USE
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var product by remember { mutableStateOf<Product?>(null) }
    var pick by remember { mutableStateOf(false) }
    var qty by remember { mutableStateOf("") }
    var bigUnit by remember { mutableStateOf(true) }

    val p = product
    val factor = when {
        p == null -> 1L
        p.unitType == UnitType.PIECE -> 1L
        bigUnit -> 1000L
        else -> 1L
    }
    val q = Parse.decimal(qty, factor)
    val value = if (p != null && q != null) Pricing.amountFor(p.costPaise, q, p.unitType) else null
    val month = remember { com.mks.store.domain.Days.month() }
    val recent by rememberFlow(moveType, initial = emptyList<com.mks.store.data.StockMove>()) { app.db.dao().observeMovesOfType(moveType, month.first, month.second) }
    val products by app.products.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        Header(
            if (waste) t("வீணானது / கெட்டுப்போனது", "Spoiled / damaged") else t("வீட்டுக்கு எடுத்தது", "Taken home"),
            onBack = { nav.back() }, subtitle = t("Stock-லயும் லாபத்துலயும் கழியும்", "Comes off stock and profit")
        )
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(
                p?.let { displayName(it, t.ta) } ?: t("பொருள் தேர்வு", "Pick item"),
                onClick = { pick = true }, color = mk.card, textColor = mk.text, height = 56.dp, modifier = Modifier.fillMaxWidth()
            )
            if (p != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        MkField(qty, { qty = it }, t("அளவு", "Quantity"), keyboard = KeyboardType.Decimal,
                            suffix = when { p.unitType == UnitType.PIECE -> "pcs"; p.unitType == UnitType.VOLUME -> if (bigUnit) "L" else "ml"; else -> if (bigUnit) "kg" else "g" })
                    }
                    if (p.unitType != UnitType.PIECE) {
                        Spacer(Modifier.width(8.dp))
                        ChipBtn(if (bigUnit) (if (p.unitType == UnitType.VOLUME) "ml" else "g") else (if (p.unitType == UnitType.VOLUME) "L" else "kg")) { bigUnit = !bigUnit; qty = "" }
                    }
                }
                MkCard(Modifier.fillMaxWidth(), color = mk.warningBg, shape = RoundedCornerShape(24.dp)) {
                    Label(t("வாங்கின விலையில் மதிப்பு", "Value at cost"))
                    Text(value?.let { Fmt.rupees(it) } ?: "—", color = mk.warningText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (recent.isNotEmpty()) {
                Label(t("இந்த மாதம் எடுத்தது · ", "This month · ") + Fmt.rupees(recent.sumOf { it.valuePaise }))
                for (m in recent) {
                    val prod = products.firstOrNull { it.id == m.productId }
                    MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(prod?.let { displayName(it, t.ta) } ?: "—", color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Label(Fmt.qty(-m.qtyChange, prod?.unitType ?: UnitType.WEIGHT) + " · " + Fmt.dateTime(m.createdAt))
                            }
                            Text(Fmt.rupees(m.valuePaise), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            IconBtn(Icons.Filled.Delete, t("நீக்கு", "Delete"), {
                                scope.launch {
                                    val gone = app.repo.deleteHomeUse(m.id)
                                    if (gone != null) com.mks.store.ui.UndoState.show(t("நீக்கியாச்சு", "Deleted")) { app.repo.restoreHomeUse(gone) }
                                }
                            }, tint = mk.dangerText, bg = mk.dangerBg, size = 40.dp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        PillButton(
            t("சேமி", "Save"), icon = Icons.Filled.Check, height = 60.dp,
            enabled = p != null && q != null && q > 0,
            onClick = {
                val prod = product ?: return@PillButton
                val qq = q ?: return@PillButton
                scope.launch {
                    app.repo.homeUse(prod.id, qq, moveType)
                    Toast.makeText(ctx, t("சேமிச்சாச்சு", "Saved"), Toast.LENGTH_SHORT).show()
                    qty = ""
                    product = null
                }
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
    }
    if (pick) ProductPickerDialog(app, onPick = { product = it; pick = false; qty = "" }, onDismiss = { pick = false })
}

/**
 * The owner's own units for an item: selling (1 தேங்காய் ≈ 350 g, அரை மூடி, சில்லு ₹5, டஜன் 12, கட்டு, முழம்)
 * and buying packs (மூட்டை 25 kg, பெட்டி 12, tray 30).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun UnitsEditor(app: MksApp, p: Product, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by app.units.collectAsStateWithLifecycle()
    val list = all[p.id].orEmpty()
    var adding by remember { mutableStateOf<Triple<String, Long, Boolean>?>(null) } // name, qty, forBuy
    var convert by remember { mutableStateOf(false) }
    val baseWord = when (p.unitType) { UnitType.WEIGHT -> t("கிராம்", "grams"); UnitType.VOLUME -> "ml"; else -> t("எண்ணிக்கை", "pieces") }
    val name = p.nameTa.ifBlank { p.nameEn }
    MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp)) {
        Text(t("அலகுகள் (விக்க / வாங்க)", "Units (sell / buy)"), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Label(t("உதா: 1 தேங்காய் ≈ 350 கிராம், சில்லு ₹5, டஜன் = 12, மூட்டை = 25 கிலோ", "E.g. 1 coconut ≈ 350 g, slice ₹5, dozen = 12, bag = 25 kg"))
        list.forEach { u ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    (if (u.forBuy) "📦 " else "🛒 ") + u.name + " = " + Fmt.qty(u.qty, p.unitType) + (if (u.pricePaise > 0) " · " + Fmt.rupees(u.pricePaise) else "") +
                        (if (u.forBuy) t(" (வாங்க)", " (buying)") else ""),
                    color = mk.text, fontSize = 15.sp, modifier = Modifier.weight(1f)
                )
                IconBtn(Icons.Filled.Delete, t("நீக்கு", "Delete"), { scope.launch { app.repo.deleteUnit(u.id) } }, tint = mk.dangerText, size = 40.dp)
            }
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (p.unitType) {
                UnitType.WEIGHT -> {
                    ChipBtn("+ 1 $name") { adding = Triple("1 $name", 0L, false) }
                    ChipBtn(t("+ அரை", "+ Half")) { adding = Triple(t("அரை", "Half"), 0L, false) }
                    ChipBtn(t("+ சில்லு / கீற்று", "+ Slice")) { adding = Triple(t("சில்லு", "Slice"), 0L, false) }
                    ChipBtn(t("+ மூட்டை (வாங்க)", "+ Bag (buy)")) { adding = Triple(t("மூட்டை", "Bag"), 25_000L, true) }
                }
                UnitType.VOLUME -> {
                    ChipBtn(t("+ கேன் (வாங்க)", "+ Can (buy)")) { adding = Triple(t("கேன்", "Can"), 15_000L, true) }
                }
                else -> {
                    ChipBtn(t("+ டஜன்", "+ Dozen")) { adding = Triple(t("டஜன்", "Dozen"), 12L, false) }
                    ChipBtn(t("+ சீப்பு / கட்டு", "+ Bunch")) { adding = Triple(t("சீப்பு", "Bunch"), 0L, false) }
                    ChipBtn(t("+ முழம்", "+ Muzham")) { adding = Triple(t("முழம்", "Muzham"), 1L, false) }
                    ChipBtn(t("+ Tray (வாங்க)", "+ Tray (buy)")) { adding = Triple("Tray", 30L, true) }
                    ChipBtn(t("+ பெட்டி (வாங்க)", "+ Box (buy)")) { adding = Triple(t("பெட்டி", "Box"), 12L, true) }
                }
            }
            ChipBtn(t("+ வேற", "+ Other")) { adding = Triple("", 0L, false) }
        }
        if (p.unitType == UnitType.PIECE) {
            Spacer(Modifier.height(10.dp))
            PillButton(t("⚖️ எடைக்கு விலையா மாத்து (தேங்காய் மாதிரி)", "⚖️ Price by weight instead (like coconut)"), onClick = { convert = true },
                color = mk.card2, textColor = mk.text, height = 46.dp, fontSize = 14, modifier = Modifier.fillMaxWidth())
        }
    }

    adding?.let { (n0, q0, buy0) ->
        var n by remember(n0) { mutableStateOf(n0) }
        var buy by remember(n0) { mutableStateOf(buy0) }
        val factor = if (p.unitType == UnitType.PIECE) 1L else 1L
        var qText by remember(n0) { mutableStateOf(if (q0 > 0) q0.toString() else "") }
        var price by remember(n0) { mutableStateOf("") }
        var msg by remember(n0) { mutableStateOf("") }
        MkDialog({ adding = null }) {
            DialogTitle(t("புது அலகு", "New unit"))
            Segmented(listOf(t("🛒 விக்க", "🛒 Selling"), t("📦 வாங்க", "📦 Buying")), if (buy) 1 else 0, { buy = it == 1 })
            Spacer(Modifier.height(8.dp))
            MkField(n, { n = it; msg = "" }, t("பெயர் (உதா: சில்லு)", "Name (e.g. slice)"))
            Spacer(Modifier.height(8.dp))
            MkField(qText, { qText = it.filter { c -> c.isDigit() }; msg = "" }, t("ஒண்ணுக்கு எவ்வளவு ($baseWord)", "How much in one ($baseWord)"), keyboard = KeyboardType.Number, suffix = baseWord)
            if (!buy) {
                Spacer(Modifier.height(8.dp))
                MkField(price, { price = it; msg = "" }, t("நிலையான விலை (காலி = எடைக்கு கணக்கு)", "Fixed price (empty = by weight / rate)"), keyboard = KeyboardType.Decimal, suffix = "₹")
                val q = qText.toLongOrNull()
                val fixed = Parse.money(price)
                if (q != null && q > 0 && fixed != null && fixed > 0) {
                    val byRate = Pricing.amountFor(sellRateOf(p), q, p.unitType)
                    if (byRate > 0) Label(t("எடைக்கு கணக்குப்படி ", "By rate it would be ") + Fmt.rupees(byRate) + if (fixed > byRate * 13 / 10) t(" · நிலையான விலை ரொம்ப அதிகம், நியாயமா பாருங்க", " · fixed price is much higher, check it is fair") else "")
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = mk.dangerText, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            PillButton(t("சேர்", "Add"), onClick = {
                val q = qText.toLongOrNull()?.times(factor)
                if (n.isBlank() || q == null || q <= 0) { msg = t("பெயரும் அளவும் வேணும்", "Name and amount needed"); return@PillButton }
                scope.launch {
                    app.repo.addUnit(com.mks.store.data.ProductUnit(productId = p.id, name = n, qty = q, pricePaise = if (buy) 0 else (Parse.money(price) ?: 0L), forBuy = buy))
                    adding = null
                }
            }, modifier = Modifier.fillMaxWidth())
        }
    }

    if (convert) {
        var g by remember { mutableStateOf("") }
        MkDialog({ convert = false }) {
            DialogTitle(t("எடைக்கு விலையா மாத்து", "Switch to price by weight"))
            Text(t("ஒரு $name சராசரி எவ்வளவு கிராம்? Stock, விலை எல்லாம் கிலோவுக்கு மாறும். பில்லுல \"1 $name\" பட்டன் வரும்.",
                "Average grams of one? Stock and price switch to kg. Billing gets a \"1 $name\" button."), color = mk.sub, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            MkField(g, { g = it.filter { c -> c.isDigit() } }, t("ஒண்ணுக்கு கிராம்", "Grams each"), keyboard = KeyboardType.Number, suffix = t("கிராம்", "g"))
            Spacer(Modifier.height(12.dp))
            PillButton(t("மாத்து", "Switch"), onClick = {
                val v = g.toLongOrNull() ?: return@PillButton
                if (v <= 0) return@PillButton
                scope.launch {
                    app.repo.convertToWeight(p.id, v)
                    convert = false
                    android.widget.Toast.makeText(ctx, t("மாத்தியாச்சு. விலையை சரிபாருங்க.", "Done. Please check the price."), android.widget.Toast.LENGTH_LONG).show()
                    nav.back()
                }
            }, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Last stock movements (before → after, why) and price changes of one item. */
@Composable
private fun ItemHistory(app: MksApp, id: Long, unit: String) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val data by androidx.compose.runtime.produceState(initialValue = null as Triple<Long, List<com.mks.store.data.StockMove>, List<com.mks.store.data.PriceHistory>>?, id) {
        val p = app.db.dao().product(id)
        value = Triple(p?.currentStock ?: 0L, app.db.dao().movesOf(id, 20), app.db.dao().pricesOf(id, 10))
    }
    val d = data ?: return
    MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp)) {
        Text(t("Stock மாற்றங்கள்", "Stock changes"), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        // walk back from today's stock to get "before → after" for each change
        var after = d.first
        for (m in d.second) {
            val before = after - m.qtyChange
            val kind = when (m.type) {
                MoveType.SALE -> t("விற்பனை", "Sale")
                MoveType.PURCHASE -> if (m.qtyChange < 0) t("Supplier-க்கு திருப்பி", "Returned to supplier") else t("வாங்கினது", "Bought")
                MoveType.WASTE -> t("வீணானது", "Spoiled")
                MoveType.HOME_USE -> t("வீட்டுக்கு", "Taken home")
                MoveType.ADJUST -> t("கையால மாத்தினது", "Changed by hand")
                MoveType.CANCEL -> t("பில் cancel", "Bill cancelled")
                MoveType.RETURN -> t("Customer திருப்பி", "Customer return")
                MoveType.REPACK -> t("பாக்கெட் போட்டது", "Repacked")
                else -> m.type
            }
            Text(
                Fmt.dateTime(m.createdAt) + " · " + kind + (if (m.note.isNotBlank()) " (${m.note})" else "") + "\n   " +
                    Fmt.qty(before, unit) + " → " + Fmt.qty(after, unit),
                color = mk.text, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )
            after = before
        }
        if (d.second.isEmpty()) Label(t("இன்னும் எதுவும் இல்ல", "Nothing yet"))
        Spacer(Modifier.height(10.dp))
        Text(t("விலை மாற்றங்கள்", "Price changes"), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        for (h in d.third) {
            Text(
                Fmt.dateTime(h.createdAt) + " · " + t("வாங்கினது ", "cost ") + Fmt.rupees(h.costPaise) +
                    (if (h.sellPaise > 0) " · " + t("விற்பனை ", "sell ") + Fmt.rupees(h.sellPaise) else ""),
                color = mk.text, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/**
 * The fair-price card: bought price → loss → real cost → three prices to pick from.
 * Shows the sums so the owner sees exactly where the price comes from.
 */
@Composable
private fun FairPricePanel(
    cost: Long, lossBp: Int, lossSource: Int, rule: com.mks.store.domain.PriceEngine.Rule, mrp: Long, comp: Long,
    sell: Long?, unitLabel: String, suggestions: List<com.mks.store.domain.PriceEngine.Suggestion>, onPick: (Long) -> Unit
) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val pe = com.mks.store.domain.PriceEngine
    val rc = pe.realCost(cost, lossBp)
    fun pct(bp: Int) = java.math.BigDecimal.valueOf(bp.toLong()).movePointLeft(2).stripTrailingZeros().toPlainString() + "%"
    MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(24.dp)) {
        Text("💡 " + t("நியாய விலை", "Fair price"), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Label(
            t("வாங்கினது ", "Bought ") + Fmt.rupees(cost) + " · " + t("இழப்பு ", "loss ") + pct(lossBp) +
                when (lossSource) { 0 -> t(" (நீங்க போட்டது)", " (yours)"); 1 -> t(" (கடை data)", " (shop data)"); else -> t(" (ஆரம்ப அளவு)", " (starting value)") } +
                " → " + t("உண்மை அடக்கம் ", "real cost ") + Fmt.rupees(rc) + "/" + unitLabel
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val names = listOf(t("🟢 மலிவு", "🟢 Friendly"), t("🔵 சரியான", "🔵 Balanced"), t("🟠 அதிக", "🟠 Higher"))
            suggestions.forEach { sg ->
                val picked = sell == sg.price
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (picked) mk.primary else mk.primaryBg)
                        .clickable { onPick(sg.price) }.padding(vertical = 10.dp, horizontal = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(names[sg.label], color = if (picked) mk.onPrimary else mk.primary, fontSize = 12.sp, maxLines = 1)
                    Text(Fmt.rupees(sg.price), color = if (picked) mk.onPrimary else mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(t("லாபம் ", "profit ") + Fmt.rupees(sg.profit) + " · " + pct(sg.marginBp), color = if (picked) mk.onPrimary else mk.sub, fontSize = 11.sp, maxLines = 1)
                }
            }
        }
        if (sell != null && sell > 0) {
            Spacer(Modifier.height(10.dp))
            val m = pe.marginBp(sell, rc)
            Label(
                t("உங்க விலை ", "Your price ") + Fmt.rupees(sell) + ": " + t("லாபம் ", "profit ") + Fmt.rupees(sell - rc) +
                    " · margin " + pct(m) + " · markup " + pct(pe.markupBp(sell, rc))
            )
            val flags = pe.check(sell, cost, lossBp, rule, mrp)
            val (msg, color) = when {
                com.mks.store.domain.PriceEngine.Flag.OVER_MRP in flags -> t("⛔ MRP ${Fmt.rupees(mrp)}-ஐ விட அதிகம். வைக்க முடியாது.", "⛔ Above MRP ${Fmt.rupees(mrp)}. Not allowed.") to mk.dangerText
                com.mks.store.domain.PriceEngine.Flag.LOSS in flags -> t("⚠️ இழப்பை சேர்த்தா நஷ்டம் ${Fmt.rupees(rc - sell)}/$unitLabel", "⚠️ After loss this sells at ${Fmt.rupees(rc - sell)}/$unitLabel below cost") to mk.dangerText
                com.mks.store.domain.PriceEngine.Flag.LOW in flags -> t("லாபம் குறைவு (இந்த வகைக்கு ${pct(rule.minBp)}–${pct(rule.maxBp)})", "Low profit (this group: ${pct(rule.minBp)}–${pct(rule.maxBp)})") to mk.warningText
                com.mks.store.domain.PriceEngine.Flag.HIGH in flags -> t("லாபம் அதிகம் (இந்த வகைக்கு ${pct(rule.maxBp)} வரை). வாடிக்கையாளருக்கு நியாயமா பாருங்க.", "High profit (this group: up to ${pct(rule.maxBp)}). Check it is fair to customers.") to mk.warningText
                else -> "✓ " + t("நியாயமான விலை", "Fair price") to mk.successText
            }
            Text(msg, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        if (comp > 0) Label(t("பக்கத்து கடை ", "Nearby shop ") + Fmt.rupees(comp) + (if (sell != null && sell > 0) " · " + t("நம்ம விலை ", "ours ") + (if (sell > comp) "+" + Fmt.rupees(sell - comp) else if (sell < comp) "−" + Fmt.rupees(comp - sell) else "=") else ""))
        if (mrp > 0) Label("MRP " + Fmt.rupees(mrp))
    }
}

/** Printable code list, grouped by letter: "V01  தக்காளி  ₹30/kg". */
fun codeListText(products: List<Product>, ta: Boolean): String {
    val sb = StringBuilder(if (ta) "MKS Store — பொருள் Code list" else "MKS Store — Item codes").append('\n')
    for (g in com.mks.store.domain.ItemCode.groups) {
        val items = products.filter { it.isActive && it.code.firstOrNull() == g.letter }.sortedBy { it.code.substring(1).toIntOrNull() ?: 0 }
        if (items.isEmpty()) continue
        sb.append('\n').append("${g.letter} — ").append(if (ta) g.ta else g.en).append('\n')
        for (p in items) {
            val rate = sellRateOf(p)
            sb.append("   ").append(p.code).append("    ").append(displayName(p, ta))
            if (rate > 0) sb.append("    ").append(Fmt.rupees(rate)).append(Fmt.rateUnit(p.unitType))
            sb.append('\n')
        }
    }
    return sb.toString().trimEnd()
}

private val EMOJIS = listOf("", "🍅", "🧅", "🥔", "🥕", "🍆", "🌶", "🧄", "🥒", "🥬", "🫛", "🥥", "🍋", "🍌", "🍎", "🍊", "🍇", "🥭",
    "🥛", "🥣", "🧈", "🥚", "🍚", "🫘", "🌾", "🫓", "🫗", "🍬", "🧂", "🍵", "☕", "🍪", "🍞", "🧼", "🧴", "🏠", "📦")

/** null = every item, "" = items outside the default groups, else that group. */
fun inCategory(p: Product, cat: String?): Boolean = when (cat) {
    null -> true
    "" -> p.category !in com.mks.store.domain.Catalog.categories
    else -> p.category == cat
}


/** What the voice heard, word for word, so a wrong hearing is seen at once. */
@Composable
fun HeardText(text: String, inCard: Boolean = false, onClear: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val body: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🗣 \"" + text + "\"", color = mk.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
            IconBtn(Icons.Filled.Close, t("மூடு", "Close"), onClear, tint = mk.sub, bg = mk.card2, size = 32.dp)
        }
    }
    if (inCard) body()
    else MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(18.dp)) { body() }
}


/** Past purchases. A wrong one can be removed: stock and supplier due go back. */
@Composable
fun PurchasesScreen(app: MksApp, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    val list by rememberFlow(initial = emptyList<com.mks.store.data.Purchase>()) { app.db.dao().observePurchaseList() }
    val products by app.products.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf<com.mks.store.data.Purchase?>(null) }
    var items by remember { mutableStateOf<List<com.mks.store.data.PurchaseItem>>(emptyList()) }
    var supplier by remember { mutableStateOf<Party?>(null) }
    var confirm by remember { mutableStateOf(false) }
    var returning by remember { mutableStateOf(false) }
    LaunchedEffect(open) {
        val o = open ?: return@LaunchedEffect
        items = app.db.dao().purchaseItems(o.id)
        supplier = o.partyId?.let { app.db.dao().party(it) }
    }

    Column(Modifier.fillMaxSize()) {
        Header(t("பழைய சரக்கு", "Past purchases"), onBack = { nav.back() })
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (list.isEmpty()) item { EmptyState(t("இன்னும் சரக்கு வாங்கல", "No purchases yet"), " ") }
            items(list, key = { it.id }) { pu ->
                MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp), onClick = { open = pu }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("#${pu.id}" + if (pu.returnOf != null) t(" · ↩ Supplier-க்கு திருப்பி (#${pu.returnOf})", " · ↩ returned (#${pu.returnOf})") else "", color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Label(Fmt.dateTime(pu.createdAt))
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(Fmt.rupees(pu.totalPaise), color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            if (pu.creditPaise > 0) Text(t("பாக்கி ", "Due ") + Fmt.rupees(pu.creditPaise), color = mk.dangerText, fontSize = 13.sp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    open?.let { pu ->
        MkDialog({ open = null }) {
            DialogTitle(t("சரக்கு #${pu.id}", "Purchase #${pu.id}"))
            Label(Fmt.dateTime(pu.createdAt) + (supplier?.let { " · " + it.name } ?: ""))
            Spacer(Modifier.height(8.dp))
            for (i in items) {
                val p = products.firstOrNull { it.id == i.productId }
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(p?.let { displayName(it, t.ta) } ?: "—", color = mk.text, fontSize = 16.sp)
                        Label(Fmt.qty(i.qty, p?.unitType ?: UnitType.WEIGHT) + " · " + Fmt.rupees(i.costRatePaise) + Fmt.rateUnit(p?.unitType ?: UnitType.WEIGHT))
                    }
                    Text(Fmt.rupees(i.amountPaise), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
            }
            if (pu.discountPaise > 0 || pu.extraPaise > 0) Label(
                (if (pu.discountPaise > 0) t("தள்ளுபடி ", "Discount ") + Fmt.rupees(pu.discountPaise) + "  " else "") +
                    (if (pu.extraPaise > 0) t("போக்குவரத்து ", "Transport ") + Fmt.rupees(pu.extraPaise) else "")
            )
            Spacer(Modifier.height(12.dp))
            if (pu.returnOf == null) {
                PillButton(t("↩ Supplier-க்கு திருப்பி அனுப்பு", "↩ Return goods to supplier"), color = mk.card2, textColor = mk.text,
                    modifier = Modifier.fillMaxWidth(), onClick = { returning = true })
                Spacer(Modifier.height(8.dp))
            }
            PillButton(t("இந்த சரக்கை நீக்கு", "Delete this purchase"), icon = Icons.Filled.Delete, color = mk.dangerBg, textColor = mk.dangerText,
                modifier = Modifier.fillMaxWidth(), onClick = { confirm = true })
        }
    }
    if (returning) open?.let { pu ->
        val qtys = remember(pu.id) { items.map { mutableStateOf("") } }
        var cash by remember { mutableStateOf(pu.partyId == null) }
        var msg by remember { mutableStateOf("") }
        MkDialog({ returning = false }) {
            DialogTitle(t("Supplier-க்கு திருப்பி", "Return to supplier"))
            items.forEachIndexed { k, i ->
                val p = products.firstOrNull { it.id == i.productId } ?: return@forEachIndexed
                val unit = when (p.unitType) { UnitType.WEIGHT -> "kg"; UnitType.VOLUME -> "L"; else -> "pcs" }
                MkField(qtys[k].value, { qtys[k].value = it; msg = "" }, displayName(p, t.ta) + " (" + t("வாங்கினது ", "bought ") + Fmt.qty(i.qty, p.unitType) + ")",
                    keyboard = KeyboardType.Decimal, suffix = unit)
                Spacer(Modifier.height(6.dp))
            }
            if (pu.partyId != null) Segmented(listOf(t("💵 பணம் திரும்ப வந்தது", "💵 Got cash back"), t("📒 பாக்கியில் கழி", "📒 Take off our due")), if (cash) 0 else 1, { cash = it == 0 })
            if (msg.isNotEmpty()) Text(msg, color = mk.dangerText, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            PillButton(t("திருப்பி அனுப்பு", "Return"), onClick = {
                val map = HashMap<Long, Long>()
                items.forEachIndexed { k, i ->
                    val p = products.firstOrNull { it.id == i.productId } ?: return@forEachIndexed
                    if (qtys[k].value.isNotBlank()) {
                        val q = Parse.decimal(qtys[k].value, if (p.unitType == UnitType.PIECE) 1L else 1000L)
                        if (q == null || q <= 0) { msg = t("அளவு சரியில்ல", "Quantity not valid"); return@PillButton }
                        map[i.productId] = q
                    }
                }
                scope.launch {
                    try { app.repo.returnToSupplier(pu.id, map, cash); returning = false; open = null }
                    catch (e: Exception) { msg = t("வாங்கினதை விட அதிகம், அல்லது ஒண்ணும் போடல", "More than bought, or nothing entered") }
                }
            }, modifier = Modifier.fillMaxWidth())
        }
    }
    if (confirm) {
        ConfirmDialog(
            t("நீக்கவா?", "Delete?"),
            t("Stock குறையும், supplier பாக்கி இருந்தா அதுவும் போகும்.", "Stock goes down and any supplier due is removed."),
            t("நீக்கு", "Delete"),
            onYes = {
                val pu = open
                confirm = false
                if (pu != null) scope.launch { app.repo.deletePurchase(pu.id); open = null }
            },
            onDismiss = { confirm = false }
        )
    }
}

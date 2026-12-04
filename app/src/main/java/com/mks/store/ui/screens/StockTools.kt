package com.mks.store.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mks.store.MksApp
import com.mks.store.data.Product
import com.mks.store.data.UnitType
import com.mks.store.domain.Fmt
import com.mks.store.domain.Parse
import com.mks.store.domain.Pricing
import com.mks.store.domain.VoiceParser
import com.mks.store.ui.AppSettings
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkField
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import kotlinx.coroutines.launch

/** Stock-take day: every item in a list, type what is really on the shelf, save once. */
@Composable
fun StockTakeScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by app.products.collectAsStateWithLifecycle()
    val products = s.visible(all).sortedWith(compareBy({ it.category }, { displayName(it, t.ta) }))
    var q by remember { mutableStateOf("") }
    val typed = remember { mutableStateMapOf<Long, String>() }
    val shown = if (q.isBlank()) products else VoiceParser.search(q, products, 300)
    fun parse(p: Product, v: String): Long? = Parse.decimal(v, if (p.unitType == UnitType.PIECE) 1L else 1000L)
    val changes = products.mapNotNull { p -> typed[p.id]?.takeIf { it.isNotBlank() }?.let { v -> parse(p, v)?.let { p.id to it } } }
        .filter { (id, v) -> products.first { it.id == id }.currentStock != v }

    Column(Modifier.fillMaxSize()) {
        Header(t("Stock எண்ணும் நாள்", "Stock take"), onBack = { nav.back() })
        Column(Modifier.padding(horizontal = 16.dp)) {
            Label(t("கடையில இருக்கிறதை எண்ணி போடுங்க (கிலோ / லிட்டர் / எண்). காலியா விட்டா மாறாது. இழப்பு கணக்கு இதுல இருந்து தான் வரும்.",
                "Count what is on the shelf (kg / litre / pieces). Empty = unchanged. Loss figures come from this."))
            Spacer(Modifier.height(8.dp))
            MkField(q, { q = it }, t("தேடு", "Search"))
            Spacer(Modifier.height(8.dp))
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.id }) { p ->
                val v = typed[p.id].orEmpty()
                val n = if (v.isBlank()) null else parse(p, v)
                MkCard(Modifier.fillMaxWidth(), padding = 12.dp, shape = RoundedCornerShape(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(displayName(p, t.ta), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Label(t("கணக்குல ", "Book ") + Fmt.qty(p.currentStock, p.unitType) +
                                if (n != null && n != p.currentStock) "  →  " + (if (n > p.currentStock) "+" else "") + Fmt.qty(n - p.currentStock, p.unitType) else "")
                        }
                        Spacer(Modifier.width(8.dp))
                        MkField(v, { typed[p.id] = it }, unitLabelOf(p.unitType), keyboard = KeyboardType.Decimal, modifier = Modifier.width(130.dp))
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        PillButton(
            t("சேமி (${changes.size} மாற்றம்)", "Save (${changes.size} changes)"), enabled = changes.isNotEmpty(),
            onClick = {
                scope.launch {
                    app.repo.countStock(changes.toMap(), t("எண்ணி பார்த்தது", "Counted"))
                    typed.clear()
                    android.widget.Toast.makeText(ctx, t("Stock சரி பண்ணியாச்சு", "Stock updated"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }, height = 60.dp, modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
    }
}

/** Loose stock into packets: 25 kg sugar → 24 one-kg packets (and see what was lost). */
@Composable
fun RepackScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf<Product?>(null) }
    var to by remember { mutableStateOf<Product?>(null) }
    var pick by remember { mutableStateOf(0) } // 1 from, 2 to
    var used by remember { mutableStateOf("") }
    var made by remember { mutableStateOf("") }
    var packG by remember { mutableStateOf("") }
    var packCost by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val f = from
    val tt = to
    val usedQ = f?.let { Parse.decimal(used, if (it.unitType == UnitType.PIECE) 1L else 1000L) }
    val madeQ = tt?.let { Parse.decimal(made, if (it.unitType == UnitType.PIECE) 1L else 1000L) }

    Column(Modifier.fillMaxSize()) {
        Header(t("பிரிச்சு பாக்கெட் போடு", "Pack loose stock"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Label(t("உதா: 25 கிலோ சர்க்கரை மூட்டை → 24 × 1 கிலோ பாக்கெட். Loose stock குறையும், பாக்கெட் stock கூடும், அடக்க விலையும் சரியா போகும்.",
                "E.g. a 25 kg sugar bag → 24 × 1 kg packets. Loose stock goes down, packets go up, and their cost follows."))
            PillButton(f?.let { "📦 " + displayName(it, t.ta) + " · Stock " + Fmt.qty(it.currentStock, it.unitType) } ?: t("1. Loose பொருள் தேர்வு", "1. Pick the loose item"),
                onClick = { pick = 1 }, color = mk.card, textColor = mk.text, height = 52.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
            if (f != null) MkField(used, { used = it; msg = "" }, t("எவ்வளவு எடுத்தீங்க", "How much was used"), keyboard = KeyboardType.Decimal, suffix = unitLabelOf(f.unitType))
            PillButton(tt?.let { "🛍 " + displayName(it, t.ta) } ?: t("2. பாக்கெட் பொருள் தேர்வு", "2. Pick the packet item"),
                onClick = { pick = 2 }, color = mk.card, textColor = mk.text, height = 52.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
            if (tt != null) {
                MkField(made, { made = it; msg = "" }, t("எத்தனை வந்தது", "How many made"), keyboard = KeyboardType.Decimal, suffix = unitLabelOf(tt.unitType))
                if (tt.unitType == UnitType.PIECE) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MkField(packG, { packG = it.filter { c -> c.isDigit() } }, t("ஒரு பாக்கெட் (கிராம்)", "One packet (g)"), keyboard = KeyboardType.Number, modifier = Modifier.weight(1f))
                    MkField(packCost, { packCost = it }, t("கவர் செலவு / பாக்கெட்", "Packing cost each"), keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
                }
            }
            if (f != null && tt != null && usedQ != null && madeQ != null && usedQ > 0 && madeQ > 0) {
                val g = packG.toLongOrNull()
                val value = Pricing.amountFor(f.costPaise, usedQ, f.unitType) + (Parse.money(packCost) ?: 0L) * (if (tt.unitType == UnitType.PIECE) madeQ else 0L)
                MkCard(Modifier.fillMaxWidth(), color = mk.primaryBg, padding = 14.dp, shape = RoundedCornerShape(18.dp)) {
                    Text(t("ஒரு பாக்கெட் அடக்கம் ", "Cost per packet ") + Fmt.rupees(Pricing.roundDiv(value * Pricing.divisor(tt.unitType), madeQ)) + Fmt.rateUnit(tt.unitType),
                        color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (g != null && g > 0 && tt.unitType == UnitType.PIECE) {
                        val lost = usedQ - g * madeQ
                        Label(if (lost > 0) t("பிரிக்கும்போது குறைஞ்சது ", "Lost while packing ") + Fmt.qty(lost, f.unitType) + " (" + (lost * 100 / usedQ) + "%)" else t("இழப்பு இல்ல", "No loss"))
                    }
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = mk.dangerText, fontSize = 15.sp)
        }
        PillButton(t("சேமி", "Save"), enabled = f != null && tt != null && (usedQ ?: 0) > 0 && (madeQ ?: 0) > 0, onClick = {
            val a = f ?: return@PillButton; val b = tt ?: return@PillButton
            scope.launch {
                try {
                    app.repo.repack(a.id, usedQ!!, b.id, madeQ!!, Parse.money(packCost) ?: 0L)
                    android.widget.Toast.makeText(ctx, t("சேமிச்சாச்சு", "Saved"), android.widget.Toast.LENGTH_SHORT).show()
                    nav.back()
                } catch (e: Exception) { msg = t("சரிபாருங்க: இரண்டும் வேற பொருளா இருக்கணும்", "Check: the two items must be different") }
            }
        }, height = 60.dp, modifier = Modifier.fillMaxWidth().padding(16.dp))
    }
    if (pick != 0) ProductPickerDialog(app, onPick = { p -> if (pick == 1) from = p else to = p; pick = 0 }, onDismiss = { pick = 0 })
}

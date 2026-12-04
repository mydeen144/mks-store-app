package com.mks.store.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.Product
import com.mks.store.domain.Fmt
import com.mks.store.domain.PriceEngine
import com.mks.store.ui.AppSettings
import com.mks.store.ui.EmptyState
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import kotlinx.coroutines.launch

/**
 * Price advice from the shop's own data: items sold below real cost, with too little or too much profit,
 * or above MRP. Each comes with the reason and the fair price; nothing changes until the owner taps.
 */
@Composable
fun PriceAdviceScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    val all by app.products.collectAsStateWithLifecycle()
    val products = s.visible(all)
    var skipped by remember { mutableStateOf(setOf<Long>()) }
    var refresh by remember { mutableStateOf(0) }

    data class Advice(val p: Product, val flag: PriceEngine.Flag, val sell: Long, val fair: Long, val why: String)

    val list by produceState(initialValue = null as List<Advice>?, products, refresh) {
        val rules = app.repo.priceRules()
        val learned = app.repo.learnedLoss(products)
        fun pct(bp: Int) = java.math.BigDecimal.valueOf(bp.toLong()).movePointLeft(2).stripTrailingZeros().toPlainString() + "%"
        value = products.mapNotNull { p ->
            if (p.costPaise <= 0) return@mapNotNull null
            val rule = rules[p.category] ?: PriceEngine.defaultFor(p.category)
            val loss = app.repo.lossFor(p, rule, learned[p.id])
            val sell = sellRateOf(p)
            val flags = PriceEngine.check(sell, p.costPaise, loss, rule, p.mrpPaise)
            val flag = flags.firstOrNull() ?: return@mapNotNull null
            val fair = PriceEngine.suggest(p.costPaise, loss, rule, p.mrpPaise).let { it.getOrNull(minOf(1, it.size - 1)) }?.price ?: return@mapNotNull null
            if (fair == sell) return@mapNotNull null
            val rc = PriceEngine.realCost(p.costPaise, loss)
            val lossNote = learned[p.id]?.takeIf { p.lossBp < 0 }?.let { t(" · கடையில உண்மையான இழப்பு ${pct(it)}", " · real loss in your shop ${pct(it)}") } ?: ""
            val why = when (flag) {
                PriceEngine.Flag.OVER_MRP -> t("MRP ${Fmt.rupees(p.mrpPaise)}-ஐ விட அதிகம்", "Above MRP ${Fmt.rupees(p.mrpPaise)}")
                PriceEngine.Flag.LOSS -> t("இழப்பை சேர்த்தா நஷ்டம்: அடக்கம் ${Fmt.rupees(rc)}", "Selling below real cost ${Fmt.rupees(rc)}")
                PriceEngine.Flag.LOW -> t("லாபம் ${pct(PriceEngine.marginBp(sell, rc))} தான் (குறைந்தது ${pct(rule.minBp)})", "Profit only ${pct(PriceEngine.marginBp(sell, rc))} (min ${pct(rule.minBp)})")
                PriceEngine.Flag.HIGH -> t("லாபம் ${pct(PriceEngine.marginBp(sell, rc))}: அதிகம் (${pct(rule.maxBp)} வரை போதும்)", "Profit ${pct(PriceEngine.marginBp(sell, rc))}: high (up to ${pct(rule.maxBp)} is enough)")
                PriceEngine.Flag.NO_COST -> ""
            } + lossNote
            Advice(p, flag, sell, fair, why)
        }.sortedBy { it.flag.ordinal }
    }

    Column(Modifier.fillMaxSize()) {
        Header(t("விலை ஆலோசனை", "Price advice"), onBack = { nav.back() })
        val shown = list?.filter { it.p.id !in skipped }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Label(t("கடைசி 30 நாள் data, ஒவ்வொரு வகையின் லாப அளவு வச்சு. நீங்க ஏத்துக்கிட்டா தான் விலை மாறும்.",
                    "From the last 30 days and each group's profit range. Prices change only when you accept."))
            }
            when {
                shown == null -> item { Label(t("கணக்கு போடுது…", "Working it out…")) }
                shown.isEmpty() -> item { EmptyState(t("எல்லா விலையும் சரி ✓", "All prices look fair ✓"), t("மாத்த வேண்டியது எதுவும் இல்ல", "Nothing to change")) }
                else -> items(shown, key = { it.p.id }) { a ->
                    val bad = a.flag == PriceEngine.Flag.LOSS || a.flag == PriceEngine.Flag.OVER_MRP
                    MkCard(Modifier.fillMaxWidth(), color = if (bad) mk.dangerBg else mk.card, padding = 14.dp, shape = RoundedCornerShape(20.dp)) {
                        Text(displayName(a.p, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(a.why, color = if (bad) mk.dangerText else mk.warningText, fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                        Label(t("இப்போ ", "Now ") + Fmt.rupees(a.sell) + Fmt.rateUnit(a.p.unitType) + "  →  " + t("நியாய விலை ", "fair ") + Fmt.rupees(a.fair) + Fmt.rateUnit(a.p.unitType))
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillButton("✅ " + Fmt.rupees(a.fair), onClick = {
                                scope.launch { runCatching { app.repo.setSellPrice(a.p.id, a.fair) }; refresh++ }
                            }, height = 46.dp, fontSize = 15, modifier = Modifier.weight(1f))
                            PillButton(t("மாத்து", "Edit"), onClick = { nav.go(Screen.ProductEdit(a.p.id)) }, color = mk.card2, textColor = mk.text, height = 46.dp, fontSize = 15, modifier = Modifier.weight(1f))
                            PillButton(t("விடு", "Skip"), onClick = { skipped = skipped + a.p.id }, color = mk.card2, textColor = mk.sub, height = 46.dp, fontSize = 15, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

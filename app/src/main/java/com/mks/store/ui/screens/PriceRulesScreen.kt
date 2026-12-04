package com.mks.store.ui.screens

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.domain.Parse
import com.mks.store.domain.PriceEngine
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkField
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import kotlinx.coroutines.launch

/** Loss and profit range per group. Starting values are business settings, not rules of religion. */
@Composable
fun PriceRulesScreen(app: MksApp, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    val rules by produceState(initialValue = emptyList<PriceEngine.Rule>(), refresh) {
        val m = app.repo.priceRules()
        value = PriceEngine.defaults.map { m[it.category] ?: it }
    }
    fun pct(bp: Int) = java.math.BigDecimal.valueOf(bp.toLong()).movePointLeft(2).stripTrailingZeros().toPlainString()

    Column(Modifier.fillMaxSize()) {
        Header(t("விலை விதிகள்", "Price rules"), onBack = { nav.back() })
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Label(t("இழப்பு: கெட்டது, உடைஞ்சது, பிரிக்கும்போது குறைஞ்சது. லாபம் %: விற்பனை விலையில எவ்வளவு லாபம். இவை கடை settings தான், மார்க்க தீர்ப்பு இல்ல.",
                    "Loss: spoiled, broken, lost while splitting. Profit %: share of the selling price. These are shop settings, not religious rulings."))
            }
            items(rules, key = { it.category }) { r ->
                var loss by remember(r) { mutableStateOf(pct(r.lossBp)) }
                var min by remember(r) { mutableStateOf(pct(r.minBp)) }
                var rec by remember(r) { mutableStateOf(pct(r.recBp)) }
                var max by remember(r) { mutableStateOf(pct(r.maxBp)) }
                var msg by remember(r) { mutableStateOf("") }
                MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp)) {
                    Text(r.category.ifBlank { t("மற்றவை", "Others") }, color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MkField(loss, { loss = it; msg = "" }, t("இழப்பு", "Loss"), keyboard = KeyboardType.Decimal, suffix = "%", modifier = Modifier.weight(1f))
                        MkField(min, { min = it; msg = "" }, t("குறைந்த", "Min"), keyboard = KeyboardType.Decimal, suffix = "%", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MkField(rec, { rec = it; msg = "" }, t("சரியான", "Normal"), keyboard = KeyboardType.Decimal, suffix = "%", modifier = Modifier.weight(1f))
                        MkField(max, { max = it; msg = "" }, t("அதிக", "Max"), keyboard = KeyboardType.Decimal, suffix = "%", modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    PillButton(t("சேமி", "Save"), onClick = {
                        val v = listOf(loss, min, rec, max).map { Parse.percentBp(it)?.toInt() }
                        if (v.any { it == null }) { msg = t("எண் சரியில்ல", "Not a valid number"); return@PillButton }
                        scope.launch {
                            try {
                                app.repo.savePriceRule(PriceEngine.Rule(r.category, v[0]!!, v[1]!!, v[2]!!, v[3]!!))
                                msg = "✓"; refresh++
                            } catch (e: Exception) {
                                msg = t("குறைந்த ≤ சரியான ≤ அதிக, இழப்பு 25% வரை", "Min ≤ normal ≤ max, loss up to 25%")
                            }
                        }
                    }, height = 44.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
                    if (msg.isNotEmpty()) Text(msg, color = if (msg == "✓") mk.successText else mk.dangerText, fontSize = 14.sp)
                }
            }
            item {
                PillButton(t("ஆரம்ப அளவுக்கு திருப்பு", "Reset to starting values"), onClick = {
                    scope.launch { app.repo.resetPriceRules(); refresh++ }
                }, color = mk.card2, textColor = mk.text, height = 48.dp, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

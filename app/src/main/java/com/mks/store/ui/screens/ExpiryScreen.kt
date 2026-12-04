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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.Product
import com.mks.store.domain.Fmt
import com.mks.store.ui.EmptyState
import com.mks.store.ui.Expiry
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import com.mks.store.ui.rememberFlow

/** Stock with an expiry date, soonest first. Expired items can't be billed until sorted out. */
@Composable
fun ExpiryScreen(app: MksApp, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val list by rememberFlow(initial = emptyList<Product>()) { app.db.dao().observeExpiring() }
    Column(Modifier.fillMaxSize()) {
        Header(t("காலாவதி list", "Expiry list"), onBack = { nav.back() })
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Label(t("சரக்கு வாங்கும்போது அல்லது பொருள் page-ல தேதி போட்டா இங்கே வரும்.", "Dates come from purchases or the item page.")) }
            if (list.isEmpty()) item { EmptyState(t("காலாவதி தேதி உள்ள பொருள் இல்ல", "No items with an expiry date"), "") }
            items(list, key = { it.id }) { p ->
                val left = Expiry.daysLeft(p.expiryDay) ?: 0
                val bad = left < 0
                val soon = left in 0..7
                MkCard(Modifier.fillMaxWidth(), color = if (bad) mk.dangerBg else if (soon) mk.warningBg else mk.card, padding = 14.dp, shape = RoundedCornerShape(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(displayName(p, t.ta), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                Expiry.fmt(p.expiryDay) + " · " + when {
                                    bad -> t("காலாவதி ஆச்சு", "expired")
                                    left == 0L -> t("இன்று கடைசி", "last day today")
                                    else -> t("இன்னும் $left நாள்", "$left days left")
                                } + " · Stock " + Fmt.qty(p.currentStock, p.unitType),
                                color = if (bad) mk.dangerText else if (soon) mk.warningText else mk.sub, fontSize = 14.sp
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (bad) PillButton(t("வீணானது-ல போடு", "Mark spoiled"), onClick = { nav.go(Screen.Waste) }, height = 44.dp, fontSize = 14, modifier = Modifier.weight(1f))
                        PillButton(t("தேதி மாத்து", "Change date"), onClick = { nav.go(Screen.ProductEdit(p.id)) }, color = mk.card2, textColor = mk.text, height = 44.dp, fontSize = 14, modifier = Modifier.weight(1f))
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

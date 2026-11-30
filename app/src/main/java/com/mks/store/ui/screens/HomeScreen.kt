package com.mks.store.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.PartyType
import com.mks.store.data.Product
import com.mks.store.domain.Days
import com.mks.store.domain.Fmt
import com.mks.store.ui.AppSettings
import com.mks.store.ui.BottomNav
import com.mks.store.ui.IconBtn
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MoneyCounter
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import com.mks.store.ui.Tab
import com.mks.store.ui.bounceClick
import com.mks.store.ui.rememberFlow
import com.mks.store.ui.riseIn

@Composable
fun HomeScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val dao = app.db.dao()
    val range = remember { Days.today() }
    val (start, end) = range

    val sales by rememberFlow(initial = 0L) { dao.observeSales(start, end) }
    val count by rememberFlow(initial = 0) { dao.observeBillCount(start, end) }
    val margin by rememberFlow(initial = 0L) { dao.observeItemMargin(start, end) }
    val roundOff by rememberFlow(initial = 0L) { dao.observeRoundOff(start, end) }
    val homeUse by rememberFlow(initial = 0L) { dao.observeHomeUse(start, end) }
    val cashSales by rememberFlow(initial = 0L) { dao.observeCashSales(start, end) }
    val collected by rememberFlow(initial = 0L) { dao.observePayments(PartyType.CUSTOMER, start, end) }
    val receivable by rememberFlow(initial = 0L) { dao.observeOutstanding(PartyType.CUSTOMER) }
    val recvCount by rememberFlow(initial = 0) { dao.observeOutstandingCount(PartyType.CUSTOMER) }
    val payable by rememberFlow(initial = 0L) { dao.observeOutstanding(PartyType.SUPPLIER) }
    val payCount by rememberFlow(initial = 0) { dao.observeOutstandingCount(PartyType.SUPPLIER) }
    val low by rememberFlow(initial = emptyList<Product>()) { dao.observeLowStock() }
    val noPrice by rememberFlow(initial = 0) { dao.observeMissingPriceCount() }

    val profit = margin + roundOff - homeUse
    val cashIn = cashSales + collected

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(t("வணக்கம்", "Welcome"))
                    Text(s.shopName, color = mk.text, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconBtn(Icons.Filled.Settings, "Settings", { nav.go(Screen.Settings) })
            }

            com.mks.store.ui.UpdateCard(Modifier.padding(bottom = 10.dp))

            // Hero
            MkCard(
                modifier = Modifier.fillMaxWidth().riseIn(),
                color = mk.primary,
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomEnd = 32.dp, bottomStart = 12.dp),
                padding = 22.dp,
                onClick = { nav.go(Screen.Bills) }
            ) {
                Text(t("இன்றைய விற்பனை", "Today's sales"), color = Color.White.copy(alpha = 0.85f), fontSize = 16.sp)
                MoneyCounter(sales, TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold), Color.White)
                Text(
                    t("$count பில்கள்", "$count bills"),
                    color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp
                )
            }
            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(t("லாபம்", "Profit"), profit, mk.successText, null, Modifier.weight(1f).riseIn(60), mk.card) { nav.go(Screen.Reports) }
                Tile(t("கையில் வந்த பணம்", "Cash in"), cashIn, mk.text, null, Modifier.weight(1f).riseIn(100), mk.card) { nav.go(Screen.Reports) }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile(t("வர வேண்டியது", "To receive"), receivable, mk.warningText, t("$recvCount பேர்", "$recvCount people"), Modifier.weight(1f).riseIn(140), mk.warningBg) { nav.tab(Tab.CREDIT) }
                Tile(t("கொடுக்க வேண்டியது", "To pay"), payable, mk.dangerText, t("$payCount supplier", "$payCount suppliers"), Modifier.weight(1f).riseIn(180), mk.dangerBg) { nav.tab(Tab.CREDIT) }
            }

            if (low.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                MkCard(Modifier.fillMaxWidth().riseIn(220), onClick = { nav.go(Screen.Stock(lowOnly = true)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(mk.warningBg), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Warning, contentDescription = null, tint = mk.warning)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t("${low.size} பொருள் குறைவா இருக்கு", "${low.size} items running low"), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                low.take(3).joinToString(" · ") { (if (t.ta) it.nameTa.ifBlank { it.nameEn } else it.nameEn.ifBlank { it.nameTa }) + " " + Fmt.qty(it.currentStock, it.unitType) },
                                color = mk.sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = mk.sub)
                    }
                }
            }

            if (noPrice > 0) {
                Spacer(Modifier.height(10.dp))
                MkCard(Modifier.fillMaxWidth().riseIn(240), onClick = { nav.go(Screen.TodayPrice(missingOnly = true)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(mk.primaryBg), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.LocalOffer, contentDescription = null, tint = mk.primary)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t("$noPrice பொருளுக்கு விலை போடணும்", "$noPrice items need a price"), color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(t("தட்டி, voice-ல விலை சொல்லுங்க", "Tap and say the prices"), color = mk.sub, fontSize = 14.sp)
                        }
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = mk.sub)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickAction(Icons.Filled.ShoppingCart, t("சரக்கு வாங்கினது", "Purchase"), Modifier.weight(1f)) { nav.go(Screen.Purchase) }
                QuickAction(Icons.Filled.LocalOffer, t("இன்றைய விலை", "Today's price"), Modifier.weight(1f)) { nav.go(Screen.TodayPrice()) }
                QuickAction(Icons.Filled.Kitchen, t("வீட்டுக்கு", "Home use"), Modifier.weight(1f)) { nav.go(Screen.HomeUse) }
            }

            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton(
                    text = t("புது பில்", "New bill"),
                    onClick = { nav.go(Screen.Billing()) },
                    modifier = Modifier.weight(1f),
                    icon = Icons.Filled.Add,
                    height = 64.dp,
                    fontSize = 19
                )
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(mk.primaryBg).bounceClick { nav.go(Screen.Billing(voice = true)) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = t("பேசி பில் போடு", "Voice bill"), tint = mk.primary, modifier = Modifier.size(28.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        BottomNav(Tab.HOME) { nav.tab(it) }
    }
}

@Composable
private fun Tile(label: String, value: Long, valueColor: Color, sub: String?, modifier: Modifier, bg: Color, onClick: () -> Unit) {
    val mk = LocalMk.current
    MkCard(modifier = modifier, color = bg, shape = RoundedCornerShape(28.dp), onClick = onClick) {
        Text(label, color = mk.sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(2.dp))
        MoneyCounter(value, TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold), valueColor)
        if (sub != null) Text(sub, color = mk.sub, fontSize = 13.sp)
    }
}

@Composable
private fun QuickAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val mk = LocalMk.current
    MkCard(modifier = modifier.height(96.dp), shape = RoundedCornerShape(24.dp), padding = 14.dp, onClick = onClick) {
        Icon(icon, contentDescription = null, tint = mk.primary, modifier = Modifier.size(26.dp))
        Spacer(Modifier.weight(1f))
        Text(label, color = mk.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 2, lineHeight = 17.sp)
    }
}

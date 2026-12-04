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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.ui.BottomNav
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.Nav
import com.mks.store.ui.Screen
import com.mks.store.ui.Tab
import com.mks.store.ui.bounceClick

/** Everything that is not on the home screen, in three plain groups. */
@Composable
fun MoreMenuScreen(nav: Nav) {
    val t = LocalTx.current
    Column(Modifier.fillMaxSize()) {
        Header(t("மேலும்", "More"))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(t("தினமும்", "Daily"))
            Item(Icons.Filled.CalendarMonth, t("Day In / இன்றைய நாள்", "Day In / today")) { nav.go(Screen.DayIn) }
            Item(Icons.Filled.LocalOffer, t("இன்றைய விலை", "Today's prices")) { nav.go(Screen.TodayPrice()) }
            Item(Icons.Filled.ShoppingCart, t("சரக்கு வாங்கு", "Purchase")) { nav.go(Screen.Purchase) }
            Item(Icons.Filled.Checklist, t("வாங்க வேண்டிய list", "To-buy list")) { nav.go(Screen.ToBuy) }
            Item(Icons.Filled.Inventory, t("பிரிச்சு பாக்கெட் போடு", "Pack loose stock")) { nav.go(Screen.Repack) }
            Item(Icons.Filled.Checklist, t("Stock எண்ணும் நாள்", "Stock take")) { nav.go(Screen.StockTake) }
            Spacer(Modifier.height(6.dp))
            Label(t("கழிவு", "Money out"))
            Item(Icons.Filled.Payments, t("கடை செலவு", "Shop expenses")) { nav.go(Screen.Expenses) }
            Item(Icons.Filled.Payments, t("கல்லா: சொந்த பணம் எடுத்தது / போட்டது", "Drawer: owner's money in / out")) { nav.go(Screen.CashMoves) }
            Item(Icons.Filled.DeleteSweep, t("வீணானது / கெட்டது மாத்தி கொடுத்தது", "Spoiled / replaced for a customer")) { nav.go(Screen.Waste) }
            Item(Icons.Filled.CalendarMonth, t("காலாவதி list", "Expiry list")) { nav.go(Screen.Expiry) }
            Item(Icons.Filled.Kitchen, t("வீட்டுக்கு எடுத்தது", "Taken home")) { nav.go(Screen.HomeUse) }
            Spacer(Modifier.height(6.dp))
            Label(t("பார்க்க", "Look up"))
            Item(Icons.Filled.Inventory, "Stock") { nav.tab(Tab.STOCK) }
            Item(Icons.Filled.BarChart, "Report") { nav.tab(Tab.REPORTS) }
            Item(Icons.Filled.BarChart, t("📊 வியாபார நிலை (மாத லாப நஷ்டம், supplier)", "📊 Business status (monthly P&L, suppliers)")) { nav.go(Screen.Business) }
            Item(Icons.Filled.LocalOffer, t("💡 விலை ஆலோசனை", "💡 Price advice")) { nav.go(Screen.PriceAdvice) }
            Item(Icons.Filled.ReceiptLong, t("பழைய பில்", "Past bills")) { nav.go(Screen.Bills) }
            Item(Icons.Filled.History, t("பழைய சரக்கு", "Past purchases")) { nav.go(Screen.Purchases) }
            Spacer(Modifier.height(6.dp))
            Item(Icons.Filled.Settings, t("விலை விதிகள் (இழப்பு, லாப அளவு)", "Price rules (loss, profit range)")) { nav.go(Screen.PriceRules) }
            Item(Icons.Filled.Settings, "Settings") { nav.go(Screen.Settings) }
            Spacer(Modifier.height(12.dp))
        }
        BottomNav(Tab.MORE) { nav.tab(it) }
    }
}

@Composable
private fun Item(icon: ImageVector, label: String, onClick: () -> Unit) {
    val mk = LocalMk.current
    Row(
        Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(18.dp)).background(mk.card).bounceClick(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(mk.primaryBg), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = mk.primary, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(label, color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = mk.sub)
    }
}

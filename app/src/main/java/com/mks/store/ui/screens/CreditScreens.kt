package com.mks.store.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.mks.store.data.LedgerEntry
import com.mks.store.data.LedgerType
import com.mks.store.data.Party
import com.mks.store.data.PartyBalance
import com.mks.store.data.PartyType
import com.mks.store.domain.Fmt
import com.mks.store.ui.AppSettings
import com.mks.store.ui.Avatar
import com.mks.store.ui.BottomNav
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
import com.mks.store.ui.MoneyCounter
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import com.mks.store.ui.Segmented
import com.mks.store.ui.Tab
import com.mks.store.ui.rememberFlow
import kotlinx.coroutines.launch
import androidx.compose.ui.text.TextStyle

@Composable
fun CreditScreen(app: MksApp, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    val type = if (tab == 0) PartyType.CUSTOMER else PartyType.SUPPLIER
    val list by rememberFlow(type, initial = emptyList<PartyBalance>()) { app.db.dao().observePartyBalances(type) }
    val total = list.filter { it.balance > 0 }.sumOf { it.balance }
    val count = list.count { it.balance > 0 }
    val shown = if (q.isBlank()) list else list.filter { it.party.name.contains(q, true) || it.party.phone.contains(q) }

    Column(Modifier.fillMaxSize()) {
        Header(t("கடன் கணக்கு", "Credit book")) {
            IconBtn(Icons.Filled.PersonAdd, t("சேர்", "Add"), { adding = true }, tint = mk.onPrimary, bg = mk.primary)
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Segmented(listOf(t("வர வேண்டியது", "To receive"), t("கொடுக்க வேண்டியது", "To pay")), tab, { tab = it })
                Spacer(Modifier.height(10.dp))
                MkCard(
                    Modifier.fillMaxWidth(), color = if (tab == 0) mk.warningBg else mk.dangerBg, padding = 20.dp,
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomEnd = 12.dp, bottomStart = 32.dp)
                ) {
                    Text(
                        if (tab == 0) t("மொத்த பாக்கி · $count பேர்", "Total due · $count people") else t("நாம் கொடுக்க வேண்டியது · $count", "We owe · $count"),
                        color = if (tab == 0) mk.warningText else mk.dangerText, fontSize = 15.sp
                    )
                    MoneyCounter(total, TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold), if (tab == 0) mk.warningText else mk.dangerText)
                }
                Spacer(Modifier.height(10.dp))
                MkField(q, { q = it }, t("பெயர் / phone தேடு", "Search name / phone"))
                Spacer(Modifier.height(2.dp))
            }
            if (shown.isEmpty()) item {
                EmptyState(t("யாரும் இல்ல", "No one yet"), t("மேல + தட்டி சேருங்க", "Tap + above to add"))
            }
            items(shown, key = { it.party.id }) { pb ->
                MkCard(Modifier.fillMaxWidth().animateItem(), padding = 12.dp, shape = RoundedCornerShape(22.dp), onClick = { nav.go(Screen.Ledger(pb.party.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(pb.party.name, pb.party.id)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pb.party.name, color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (pb.party.phone.isNotBlank()) Label(pb.party.phone)
                        }
                        Text(
                            Fmt.rupees(pb.balance), fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            color = when {
                                pb.balance > 0 && tab == 0 -> mk.warningText
                                pb.balance > 0 -> mk.dangerText
                                pb.balance < 0 -> mk.successText
                                else -> mk.sub
                            }
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
        BottomNav(Tab.CREDIT) { nav.tab(it) }
    }

    if (adding) {
        PartyEditDialog(null, onDismiss = { adding = false }) { name, phone ->
            adding = false
            val scopeType = type
            scope.launch {
                val id = app.repo.addParty(name, phone, scopeType)
                nav.go(Screen.Ledger(id))
            }
        }
    }
}

@Composable
fun PartyEditDialog(party: Party?, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    val t = LocalTx.current
    var name by remember { mutableStateOf(party?.name ?: "") }
    var phone by remember { mutableStateOf(party?.phone ?: "") }
    MkDialog(onDismiss) {
        DialogTitle(if (party == null) t("புதுசா சேர்", "Add person") else t("மாற்று", "Edit"))
        MkField(name, { name = it }, t("பெயர்", "Name"))
        Spacer(Modifier.height(8.dp))
        MkField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(13) }, t("Phone (WhatsApp)", "Phone (WhatsApp)"), keyboard = KeyboardType.Phone)
        Spacer(Modifier.height(14.dp))
        PillButton(t("சேமி", "Save"), onClick = { onSave(name.trim(), phone.trim()) }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun LedgerScreen(app: MksApp, s: AppSettings, nav: Nav, partyId: Long) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val party by rememberFlow(partyId, initial = null as Party?) { app.db.dao().observeParty(partyId) }
    val balance by rememberFlow(partyId, initial = 0L) { app.db.dao().observeBalance(partyId) }
    val entries by rememberFlow(partyId, initial = emptyList<LedgerEntry>()) { app.db.dao().observeLedger(partyId) }
    var payDialog by remember { mutableStateOf(false) }
    var creditDialog by remember { mutableStateOf(false) }
    var editDialog by remember { mutableStateOf(false) }

    val p = party ?: return
    val isCustomer = p.type == PartyType.CUSTOMER

    Column(Modifier.fillMaxSize()) {
        Header(p.name, onBack = { nav.back() }, subtitle = p.phone.ifBlank { null }) {
            if (p.phone.isNotBlank()) IconBtn(Icons.Filled.Call, "Call", {
                try {
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + p.phone)))
                } catch (e: Exception) { }
            })
            IconBtn(Icons.Filled.Edit, t("மாற்று", "Edit"), { editDialog = true })
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                val owe = balance > 0
                MkCard(
                    Modifier.fillMaxWidth(),
                    color = when { !owe -> mk.successBg; isCustomer -> mk.warningBg; else -> mk.dangerBg },
                    padding = 20.dp, shape = RoundedCornerShape(32.dp)
                ) {
                    val label = when {
                        balance == 0L -> t("கணக்கு சரி", "All settled")
                        balance < 0 -> t("முன்பணம்", "Advance")
                        isCustomer -> t("இவங்க தர வேண்டியது", "They owe you")
                        else -> t("நாம் தர வேண்டியது", "You owe them")
                    }
                    val color = when { !owe -> mk.successText; isCustomer -> mk.warningText; else -> mk.dangerText }
                    Text(label, color = color, fontSize = 15.sp)
                    MoneyCounter(if (balance < 0) -balance else balance, TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold), color)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(
                        if (isCustomer) t("பணம் வந்தது", "Got paid") else t("பணம் கொடுத்தேன்", "Paid"),
                        onClick = { payDialog = true }, modifier = Modifier.weight(1f), height = 52.dp, fontSize = 15
                    )
                    PillButton(
                        t("கடன் சேர்", "Add due"), onClick = { creditDialog = true }, icon = Icons.Filled.Add,
                        color = mk.card, textColor = mk.text, modifier = Modifier.weight(1f), height = 52.dp, fontSize = 15
                    )
                }
                if (isCustomer && balance > 0 && p.phone.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    PillButton(
                        t("WhatsApp-ல நினைவூட்டு", "Remind on WhatsApp"),
                        onClick = {
                            if (!openWhatsApp(ctx, p.phone, reminderText(t, s.shopName, p.name, balance))) {
                                Toast.makeText(ctx, t("WhatsApp திறக்க முடியல", "Could not open WhatsApp"), Toast.LENGTH_SHORT).show()
                            }
                        },
                        icon = Icons.AutoMirrored.Filled.Send, color = mk.successBg, textColor = mk.successText,
                        modifier = Modifier.fillMaxWidth(), height = 52.dp, fontSize = 15
                    )
                }
                Spacer(Modifier.height(6.dp))
                Label(t("கணக்கு விவரம்", "History"))
            }
            if (entries.isEmpty()) item { EmptyState(t("இன்னும் entry இல்ல", "No entries yet"), " ") }
            items(entries, key = { it.id }) { e ->
                MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val title = when (e.type) {
                                LedgerType.PAYMENT -> if (isCustomer) t("பணம் வந்தது", "Payment received") else t("பணம் கொடுத்தது", "Payment made")
                                LedgerType.CANCEL -> t("பில் cancel", "Bill cancelled")
                                LedgerType.OPENING -> t("கடன் சேர்த்தது", "Due added")
                                else -> if (isCustomer) t("கடன் பில்", "Credit bill") else t("கடன் சரக்கு", "Credit purchase")
                            }
                            Text(title, color = mk.text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                            Label(Fmt.dateTime(e.createdAt) + if (e.note.isNotBlank()) " · " + e.note else "")
                        }
                        Text(
                            (if (e.amountPaise > 0) "+ " else "− ") + Fmt.rupees(if (e.amountPaise < 0) -e.amountPaise else e.amountPaise),
                            color = if (e.amountPaise > 0) (if (isCustomer) mk.warningText else mk.dangerText) else mk.successText,
                            fontSize = 17.sp, fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    if (payDialog) {
        AmountDialog(
            if (isCustomer) t("பணம் வந்தது", "Payment received") else t("பணம் கொடுத்தேன்", "Payment made"),
            t("சேமி", "Save"),
            initial = if (balance > 0) balance else 0,
            onSave = { amt, note -> scope.launch { app.repo.addPayment(partyId, amt, note); payDialog = false } },
            onDismiss = { payDialog = false }
        )
    }
    if (creditDialog) {
        AmountDialog(
            t("கடன் சேர் (பழைய பாக்கி)", "Add due (old balance)"), t("சேமி", "Save"),
            onSave = { amt, note -> scope.launch { app.repo.addCredit(partyId, amt, note); creditDialog = false } },
            onDismiss = { creditDialog = false }
        )
    }
    if (editDialog) {
        PartyEditDialog(p, onDismiss = { editDialog = false }) { name, phone ->
            scope.launch { app.repo.updateParty(p.copy(name = name, phone = phone)); editDialog = false }
        }
    }
}

package com.mks.store.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.Delete
import com.mks.store.domain.Aging
import com.mks.store.ui.ChipBtn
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
import androidx.compose.material.icons.filled.Description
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
import com.mks.store.domain.Parse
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

/** partyId -> days since the oldest unpaid money (only for people who still owe). */
@Composable
fun rememberCreditAge(app: MksApp, type: String): Map<Long, Int> {
    val all by rememberFlow(type, initial = emptyList<LedgerEntry>()) { app.db.dao().observeLedgerOfType(type) }
    return remember(all) {
        val now = System.currentTimeMillis()
        all.groupBy { it.partyId }.mapNotNull { (id, list) ->
            val since = Aging.oldestUnpaidAt(list.map { Aging.Move(it.createdAt, it.amountPaise) }) ?: return@mapNotNull null
            id to Aging.days(since, now)
        }.toMap()
    }
}

/** Yellow 7+, orange 15+, red 30+ days. */
@Composable
fun ageColors(bucket: Int): Pair<Color, Color> {
    val mk = LocalMk.current
    return when (bucket) {
        3 -> mk.dangerBg to mk.dangerText
        2 -> Color(0xFFFFEDD5) to Color(0xFF9A3412)
        1 -> Color(0xFFFEF3C7) to Color(0xFF7A5A00)
        else -> mk.card2 to mk.sub
    }
}

@Composable
fun AgeChip(days: Int, label: String) {
    val (bg, fg) = ageColors(Aging.bucket(days))
    Text(
        label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

@Composable
fun CreditScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    // 0 = everyone, 1 = 7+ days, 2 = 15+, 3 = 30+
    var ageFilter by remember { mutableStateOf(0) }
    // 0 = customers owe us, 1 = we owe suppliers, 2 = வரவு we hold for customers
    val type = if (tab == 1) PartyType.SUPPLIER else PartyType.CUSTOMER
    val all by rememberFlow(type, initial = emptyList<PartyBalance>()) { app.db.dao().observePartyBalances(type) }
    val list = if (tab == 2) all.filter { it.balance < 0 } else all
    val age = rememberCreditAge(app, type)
    val total = if (tab == 2) -list.sumOf { it.balance } else list.filter { it.balance > 0 }.sumOf { it.balance }
    val count = if (tab == 2) list.size else list.count { it.balance > 0 }
    val counts = (1..3).map { b -> list.count { it.balance > 0 && Aging.bucket(age[it.party.id] ?: 0) >= b } }
    val shown = list
        .filter { q.isBlank() || it.party.name.contains(q, true) || it.party.phone.contains(q) }
        .filter { ageFilter == 0 || (it.balance > 0 && Aging.bucket(age[it.party.id] ?: 0) >= ageFilter) }
        // oldest dues first, then the rest
        .sortedWith(compareByDescending<PartyBalance> { if (it.balance > 0) (age[it.party.id] ?: 0) else -1 }.thenByDescending { it.balance })

    Column(Modifier.fillMaxSize()) {
        Header(t("கடன் கணக்கு", "Credit book")) {
            IconBtn(Icons.Filled.PersonAdd, t("சேர்", "Add"), { adding = true }, tint = mk.onPrimary, bg = mk.primary)
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Segmented(listOf(t("🔴 கடன்", "🔴 Credit"), t("Supplier", "Supplier"), t("🟢 வரவு", "🟢 வரவு")), tab, { tab = it; ageFilter = 0 })
                Spacer(Modifier.height(10.dp))
                val (cardBg, cardFg) = when (tab) { 0 -> mk.warningBg to mk.warningText; 1 -> mk.dangerBg to mk.dangerText; else -> mk.successBg to mk.successText }
                MkCard(
                    Modifier.fillMaxWidth(), color = cardBg, padding = 20.dp,
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp, bottomEnd = 12.dp, bottomStart = 32.dp)
                ) {
                    Text(
                        when (tab) {
                            0 -> t("நமக்கு வர வேண்டியது · $count பேர்", "Customers owe us · $count")
                            1 -> t("நாம் Supplier-க்கு கொடுக்க வேண்டியது · $count", "We owe suppliers · $count")
                            else -> t("நாம கொடுக்க வேண்டிய வரவு (சில்லறை / முன்பணம்) · $count", "வரவு we hold (change / advance) · $count")
                        },
                        color = cardFg, fontSize = 15.sp
                    )
                    MoneyCounter(total, TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold), cardFg)
                }
                Spacer(Modifier.height(10.dp))
                if (tab != 2) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipBtn(t("எல்லாம்", "All"), selected = ageFilter == 0) { ageFilter = 0 }
                    ChipBtn("🟡 7+ · ${counts[0]}", selected = ageFilter == 1) { ageFilter = 1 }
                    ChipBtn("🟠 15+ · ${counts[1]}", selected = ageFilter == 2) { ageFilter = 2 }
                    ChipBtn("🔴 30+ · ${counts[2]}", selected = ageFilter == 3) { ageFilter = 3 }
                }
                Spacer(Modifier.height(10.dp))
                MkField(q, { q = it }, t("பெயர் / phone தேடு", "Search name / phone"))
                Spacer(Modifier.height(2.dp))
            }
            if (shown.isEmpty()) item {
                EmptyState(t("யாரும் இல்ல", "No one yet"), t("மேல + தட்டி சேருங்க", "Tap + above to add"))
            }
            items(shown, key = { it.party.id }) { pb ->
                val days = age[pb.party.id]
                MkCard(Modifier.fillMaxWidth().animateItem(), padding = 12.dp, shape = RoundedCornerShape(22.dp), onClick = { nav.go(Screen.Ledger(pb.party.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(pb.party.name, pb.party.id)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pb.party.name, color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (pb.balance > 0 && days != null) {
                                    AgeChip(days, if (days == 0) t("இன்று", "today") else t("$days நாள்", "$days days"))
                                    Spacer(Modifier.width(6.dp))
                                    // past the agreed days (a reminder only; never interest)
                                    if (pb.party.dueDays > 0 && days > pb.party.dueDays) {
                                        Text("⏰ " + t("தவணை தாண்டியது", "overdue"), color = mk.dangerText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(Modifier.width(6.dp))
                                    }
                                }
                                if (pb.balance > 0 && pb.party.limitPaise > 0 && pb.balance > pb.party.limitPaise) {
                                    Text(t("எல்லை தாண்டியது", "over limit"), color = mk.dangerText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.width(6.dp))
                                }
                                if (pb.party.phone.isNotBlank()) Label(pb.party.phone)
                            }
                        }
                        Text(
                            Fmt.rupees(if (pb.balance < 0) -pb.balance else pb.balance) + if (pb.balance < 0) t(" வரவு", " held") else "", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                            color = when {
                                pb.balance > 0 && tab == 0 -> mk.warningText
                                pb.balance > 0 -> mk.dangerText
                                pb.balance < 0 -> mk.successText
                                else -> mk.sub
                            }
                        )
                        if (tab == 0 && pb.balance > 0 && pb.party.phone.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            IconBtn(Icons.AutoMirrored.Filled.Send, t("WhatsApp நினைவூட்டு", "Remind on WhatsApp"), {
                                if (!com.mks.store.ui.Reminder.send(ctx, s, pb.party, pb.balance, reminderText(t, s.shopName, pb.party.name, pb.balance), t.ta)) {
                                    Toast.makeText(ctx, t("WhatsApp திறக்க முடியல", "Could not open WhatsApp"), Toast.LENGTH_SHORT).show()
                                }
                            }, tint = mk.successText, bg = mk.successBg, size = 40.dp)
                        }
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
fun PartyEditDialog(party: Party?, onDismiss: () -> Unit, onDelete: (() -> Unit)? = null, onTerms: ((Long, Int, Boolean) -> Unit)? = null, onSave: (String, String) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var name by remember { mutableStateOf(party?.name ?: "") }
    var phone by remember { mutableStateOf(party?.phone ?: "") }
    var limit by remember { mutableStateOf(party?.limitPaise?.takeIf { it > 0 }?.let { Fmt.moneyInput(it) } ?: "") }
    var days by remember { mutableStateOf(party?.dueDays?.takeIf { it > 0 }?.toString() ?: "") }
    var bulk by remember { mutableStateOf(party?.wholesale == true) }
    val pickContact = com.mks.store.ui.rememberContactPicker { n, ph -> if (name.isBlank() || party == null) name = n; phone = ph }
    MkDialog(onDismiss) {
        DialogTitle(if (party == null) t("புதுசா சேர்", "Add person") else t("மாற்று", "Edit"))
        ChipBtn(t("📇 Contacts-ல இருந்து எடு", "📇 Pick from contacts")) { pickContact() }
        Spacer(Modifier.height(8.dp))
        MkField(name, { name = it }, t("பெயர்", "Name"))
        Spacer(Modifier.height(8.dp))
        MkField(phone, { phone = it.filter { c -> c.isDigit() || c == '+' }.take(13) }, t("Phone (WhatsApp)", "Phone (WhatsApp)"), keyboard = KeyboardType.Phone)
        if (onTerms != null) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MkField(limit, { limit = it }, t("கடன் எல்லை", "Credit limit"), keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
                MkField(days, { days = it.filter { c -> c.isDigit() }.take(3) }, t("கட்ட நாள்", "Pay within"), keyboard = KeyboardType.Number, suffix = t("நாள்", "days"), modifier = Modifier.weight(1f))
            }
            Label(t("பேசி ஒத்துக்கிட்டது. காலி = இல்ல. தாமதத்துக்கு வட்டி எப்பவும் கிடையாது.", "As agreed together. Empty = none. Never any interest for late payment."))
            if (party?.type != com.mks.store.data.PartyType.SUPPLIER) Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("மொத்த வியாபாரி (மொத்த விலை)", "Bulk buyer (wholesale price)"), color = mk.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = bulk, onCheckedChange = { bulk = it })
            }
        }
        Spacer(Modifier.height(14.dp))
        PillButton(t("சேமி", "Save"), onClick = {
            onTerms?.invoke(Parse.money(limit) ?: 0L, days.toIntOrNull() ?: 0, bulk)
            onSave(name.trim(), phone.trim())
        }, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth())
        if (onDelete != null) {
            Spacer(Modifier.height(8.dp))
            PillButton(t("இவரை நீக்கு", "Delete this person"), onClick = onDelete, icon = Icons.Filled.Delete, color = mk.dangerBg, textColor = mk.dangerText, modifier = Modifier.fillMaxWidth())
        }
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
    var advanceDialog by remember { mutableStateOf(false) }
    var refundDialog by remember { mutableStateOf(false) }
    var creditDialog by remember { mutableStateOf(false) }
    var editDialog by remember { mutableStateOf(false) }
    var editEntry by remember { mutableStateOf<LedgerEntry?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val p = party ?: return
    val isCustomer = p.type == PartyType.CUSTOMER

    Column(Modifier.fillMaxSize()) {
        Header(p.name, onBack = { nav.back() }, subtitle = p.phone.ifBlank { null }) {
            if (p.phone.isNotBlank()) IconBtn(Icons.Filled.Call, "Call", {
                try {
                    ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + p.phone)))
                } catch (e: Exception) { }
            })
            IconBtn(Icons.Filled.Description, t("கணக்கு அறிக்கை", "Statement"), {
                scope.launch {
                    val f = com.mks.store.ui.ListPdf.write(ctx, "MKS_statement_${p.id}", statementText(s, p, entries, balance, t.ta))
                    com.mks.store.ui.ListPdf.share(ctx, f)
                }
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
                        balance < 0 && isCustomer -> t("நாம கொடுக்க வேண்டிய வரவு", "வரவு we hold for them")
                        balance < 0 -> t("அவங்க நமக்கு தர வேண்டியது (வரவு)", "They hold our money (வரவு)")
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
                        onClick = { com.mks.store.ui.DayState.needOpen { payDialog = true } }, modifier = Modifier.weight(1f), height = 52.dp, fontSize = 15
                    )
                    PillButton(
                        t("கடன் சேர்", "Add due"), onClick = { com.mks.store.ui.DayState.needOpen { creditDialog = true } }, icon = Icons.Filled.Add,
                        color = mk.card, textColor = mk.text, modifier = Modifier.weight(1f), height = 52.dp, fontSize = 15
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(
                        if (isCustomer) t("+ முன்பணம் வாங்கினேன்", "+ Took advance") else t("+ முன்பணம் கொடுத்தேன்", "+ Gave advance"),
                        onClick = { com.mks.store.ui.DayState.needOpen { advanceDialog = true } },
                        color = mk.successBg, textColor = mk.successText, modifier = Modifier.weight(1f), height = 48.dp, fontSize = 14
                    )
                    if (balance < 0) PillButton(
                        if (isCustomer) t("வரவு திருப்பி கொடுத்தேன்", "Gave வரவு back") else t("சில்லறை வாங்கிட்டேன்", "Got our money back"),
                        onClick = { com.mks.store.ui.DayState.needOpen { refundDialog = true } },
                        color = mk.card, textColor = mk.text, modifier = Modifier.weight(1f), height = 48.dp, fontSize = 14
                    )
                }
                if (isCustomer && balance > 0 && p.phone.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    PillButton(
                        t("WhatsApp-ல நினைவூட்டு", "Remind on WhatsApp"),
                        onClick = {
                            if (!com.mks.store.ui.Reminder.send(ctx, s, p, balance, reminderText(t, s.shopName, p.name, balance), t.ta)) {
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
                val editable = e.billId == null && e.purchaseId == null
                MkCard(Modifier.fillMaxWidth(), padding = 14.dp, shape = RoundedCornerShape(20.dp), onClick = if (editable) ({ editEntry = e }) else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            val title = when (e.type) {
                                LedgerType.ADVANCE, LedgerType.ADVANCE_UPI -> if (e.amountPaise < 0) (if (isCustomer) t("வரவு வச்சது", "வரவு kept") else t("Supplier-கிட்ட வரவு", "வரவு with supplier")) else t("வரவு ரத்து", "வரவு reversed")
                                LedgerType.PRETURN -> t("சரக்கு திருப்பி அனுப்பினது", "Goods returned")
                                LedgerType.REFUND -> if (isCustomer) t("வரவு திருப்பி கொடுத்தது", "வரவு given back") else t("Supplier சில்லறை கொடுத்தார்", "Supplier gave it back")
                                LedgerType.USE -> if (e.amountPaise > 0) t("வரவில் பில் கழிப்பு", "Bill paid from வரவு") else t("வரவு திரும்ப வந்தது (பில் cancel)", "வரவு back (bill cancelled)")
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
            onSaveUpi = { amt, note, upi -> scope.launch { app.repo.addPayment(partyId, amt, note, upi); payDialog = false } },
            onDismiss = { payDialog = false }
        )
    }
    if (advanceDialog) {
        AmountDialog(
            if (isCustomer) t("முன்பணம் வாங்கினேன் (வரவு)", "Advance received (வரவு)") else t("முன்பணம் கொடுத்தேன்", "Advance paid"),
            t("சேமி", "Save"),
            onSave = { amt, note -> scope.launch { app.repo.addAdvance(partyId, amt, note.ifBlank { "முன்பணம்" }); advanceDialog = false } },
            onDismiss = { advanceDialog = false }
        )
    }
    if (refundDialog) {
        AmountDialog(
            if (isCustomer) t("வரவு திருப்பி கொடுத்தேன்", "Gave வரவு back") else t("Supplier சில்லறை கொடுத்தார்", "Supplier gave it back"),
            t("சேமி", "Save"),
            initial = if (balance < 0) -balance else 0,
            onSave = { amt, note ->
                scope.launch {
                    try { app.repo.refundVaravu(partyId, amt, note); refundDialog = false }
                    catch (e: Exception) { Toast.makeText(ctx, t("வரவை விட அதிகம்", "More than the வரவு"), Toast.LENGTH_SHORT).show() }
                }
            },
            onDismiss = { refundDialog = false }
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
        var terms by remember { mutableStateOf(Triple(p.limitPaise, p.dueDays, p.wholesale)) }
        PartyEditDialog(p, onDismiss = { editDialog = false }, onDelete = {
            if (balance != 0L) Toast.makeText(ctx, t("பாக்கி இருக்கு. முதல்ல கணக்கை முடிங்க", "There is a balance. Settle it first"), Toast.LENGTH_LONG).show()
            else { editDialog = false; confirmDelete = true }
        }, onTerms = { l, d, w -> terms = Triple(l, d, w) }) { name, phone ->
            scope.launch { app.repo.updateParty(p.copy(name = name, phone = phone, limitPaise = terms.first, dueDays = terms.second, wholesale = terms.third)); editDialog = false }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            t("${p.name}-ஐ நீக்கவா?", "Delete ${p.name}?"),
            t("இவரோட கணக்கு விவரமும் போயிடும்.", "Their history is removed too."),
            t("நீக்கு", "Delete"),
            onYes = {
                confirmDelete = false
                scope.launch { if (app.repo.deleteParty(p.id)) nav.back() }
            },
            onDismiss = { confirmDelete = false }
        )
    }
    editEntry?.let { e ->
        val amt = if (e.amountPaise < 0) -e.amountPaise else e.amountPaise
        MkDialog({ editEntry = null }) {
            DialogTitle(if (e.type == LedgerType.PAYMENT) t("பணம் entry மாற்று", "Edit payment") else t("கடன் entry மாற்று", "Edit due"))
            var text by remember(e.id) { mutableStateOf(Fmt.moneyInput(amt)) }
            var note by remember(e.id) { mutableStateOf(e.note) }
            MkField(text, { text = it }, t("தொகை", "Amount"), keyboard = KeyboardType.Decimal, suffix = "₹")
            Spacer(Modifier.height(8.dp))
            MkField(note, { note = it }, t("குறிப்பு", "Note"))
            Spacer(Modifier.height(14.dp))
            val v = com.mks.store.domain.Parse.money(text)
            PillButton(t("சேமி", "Save"), enabled = v != null && v > 0, modifier = Modifier.fillMaxWidth(), onClick = {
                val nv = v ?: return@PillButton
                scope.launch { app.repo.editLedgerEntry(e.id, nv, note.trim()); editEntry = null }
            })
            Spacer(Modifier.height(8.dp))
            PillButton(t("நீக்கு", "Delete"), icon = Icons.Filled.Delete, color = mk.dangerBg, textColor = mk.dangerText, modifier = Modifier.fillMaxWidth(), onClick = {
                scope.launch {
                    val gone = app.repo.deleteLedgerEntry(e.id)
                    editEntry = null
                    if (gone != null) com.mks.store.ui.UndoState.show(t("Entry நீக்கியாச்சு", "Entry deleted")) { app.repo.restoreLedgerEntry(gone) }
                }
            })
        }
    }
}


/** Customer / supplier statement: every entry with the running balance. Plain, no interest. */
fun statementText(s: AppSettings, p: Party, entries: List<LedgerEntry>, balance: Long, ta: Boolean): String {
    fun t(a: String, b: String) = if (ta) a else b
    val isCustomer = p.type == PartyType.CUSTOMER
    val sb = StringBuilder()
    sb.append(s.shopName).append(" — ").append(t("கணக்கு அறிக்கை", "Statement")).append('\n')
    sb.append(p.name).append(if (p.phone.isNotBlank()) " · " + p.phone else "").append('\n')
    sb.append(t("தேதி: ", "Date: ")).append(Fmt.dateTime(System.currentTimeMillis())).append('\n')
    if (p.limitPaise > 0 || p.dueDays > 0) sb.append(
        (if (p.limitPaise > 0) t("கடன் எல்லை ", "Limit ") + Fmt.rupees(p.limitPaise) + "  " else "") +
            (if (p.dueDays > 0) t("கட்ட வேண்டிய நாள் ", "Pay within ") + p.dueDays + t(" நாள்", " days") else "")
    ).append('\n')
    sb.append('\n')
    var run = 0L
    for (e in entries.sortedWith(compareBy({ it.createdAt }, { it.id }))) {
        run += e.amountPaise
        val what = when (e.type) {
            LedgerType.CREDIT -> if (isCustomer) t("கடன் (பில்)", "Credit (bill)") else t("சரக்கு கடன்", "Goods on credit")
            LedgerType.PAYMENT -> if (isCustomer) t("பணம் வந்தது", "Paid") else t("பணம் கொடுத்தது", "Paid to them")
            LedgerType.CANCEL -> t("பில் ரத்து", "Bill cancelled")
            LedgerType.ADVANCE, LedgerType.ADVANCE_UPI -> t("வரவு / முன்பணம்", "Advance / change kept")
            LedgerType.REFUND -> t("வரவு திருப்பி", "Advance returned")
            LedgerType.USE -> t("வரவில் பில்", "Bill from advance")
            LedgerType.PRETURN -> t("சரக்கு திருப்பி", "Goods returned")
            else -> e.type
        }
        val amt = (if (e.amountPaise >= 0) "+ " else "− ") + Fmt.rupees(kotlin.math.abs(e.amountPaise))
        sb.append(Fmt.dateTime(e.createdAt)).append("   ").append(what)
        if (e.note.isNotBlank()) sb.append(" (").append(e.note).append(")")
        sb.append("   ").append(amt).append("   = ").append(Fmt.rupees(run)).append('\n')
    }
    sb.append('\n')
    sb.append(
        when {
            balance > 0 && isCustomer -> t("மொத்த பாக்கி: ", "Total due: ") + Fmt.rupees(balance)
            balance > 0 -> t("நாம் கொடுக்க வேண்டியது: ", "We owe: ") + Fmt.rupees(balance)
            balance < 0 && isCustomer -> t("உங்கள் வரவு: ", "Your advance: ") + Fmt.rupees(-balance)
            balance < 0 -> t("அவர்களிடம் நம் வரவு: ", "They hold for us: ") + Fmt.rupees(-balance)
            else -> t("கணக்கு சரி ✓", "All settled ✓")
        }
    ).append('\n')
    sb.append(t("வட்டி எதுவும் சேர்க்கப்படவில்லை.", "No interest is ever added."))
    return sb.toString()
}

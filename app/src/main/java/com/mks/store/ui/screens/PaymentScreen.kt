package com.mks.store.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.data.Party
import com.mks.store.data.PartyType
import com.mks.store.domain.Fmt
import com.mks.store.domain.Parse
import com.mks.store.domain.Pricing
import com.mks.store.ui.AppSettings
import com.mks.store.ui.BillingState
import com.mks.store.ui.ChipBtn
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkField
import com.mks.store.ui.Nav
import com.mks.store.ui.rememberFlow
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentScreen(app: MksApp, s: AppSettings, nav: Nav, bill: BillingState) {
    val ctx = LocalContext.current
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var discText by remember { mutableStateOf("") }
    var showDisc by remember { mutableStateOf(false) }
    val discount = (Parse.money(discText) ?: 0L).coerceIn(0L, bill.subtotal)
    val total = Pricing.roundBill(bill.subtotal - discount, s.roundStep)
    val roundOff = total - (bill.subtotal - discount)

    var text by remember { mutableStateOf("") }
    var pickParty by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var upi by remember { mutableStateOf(false) }
    // Cash + UPI on one bill
    var split by remember { mutableStateOf(false) }
    var cashPart by remember { mutableStateOf("") }
    var upiPart by remember { mutableStateOf("") }
    var keep by remember { mutableStateOf(false) }
    var useVaravu by remember { mutableStateOf(true) }
    val upiId = s.raw["upi_id"].orEmpty()

    // The customer's balance: < 0 means the shop holds வரவு for them
    val partyId = bill.party?.id
    val balance by rememberFlow(partyId, initial = 0L) {
        if (partyId == null) kotlinx.coroutines.flow.flowOf(0L) else app.db.dao().observeBalance(partyId)
    }
    val varavu = if (balance < 0) -balance else 0L
    val use = if (useVaravu) minOf(varavu, total) else 0L
    val payable = total - use

    // Empty box = customer gave exact money.
    val received = if (split) {
        val c = if (cashPart.isBlank()) 0L else Parse.money(cashPart)
        val u = if (upiPart.isBlank()) 0L else Parse.money(upiPart)
        if (c == null || u == null) null else c + u
    } else if (text.isBlank()) payable else Parse.money(text)
    val change = if (received != null && received > payable) received - payable else 0L
    val credit = if (received != null && received < payable) payable - received else 0L
    val keeping = keep && change > 0

    val notes = remember(payable) {
        listOf(5000L, 10000L, 20000L, 50000L, 100000L, 200000L).filter { it > payable }.take(4)
    }

    fun save() {
        val r = received ?: return
        if ((credit > 0 || keeping) && bill.party == null) {
            error = if (credit > 0) t("கடனுக்கு Customer பெயர் வேணும்", "Pick a customer for credit")
            else t("வரவு வைக்க Customer அல்லது Token வேணும்", "Pick a customer or token to keep the change")
            if (credit > 0) pickParty = true
            return
        }
        if (saving) return
        saving = true
        scope.launch {
            try {
                val before = bill.lines.map { it.product.id }.distinct().mapNotNull { app.db.dao().product(it) }
                val res = app.repo.saveBill(
                    bill.lines.toList(), bill.party?.id, s.roundStep, r, upi = !split && upi && r > 0, discountPaise = discount, keepChange = keeping, useVaravu = use,
                    upiAmount = if (split) Parse.money(upiPart) ?: 0L else null
                )
                val pid = bill.party?.id
                val crossed = before.mapNotNull { old ->
                    val now = app.db.dao().product(old.id) ?: return@mapNotNull null
                    val wasLow = com.mks.store.domain.StockLevel.isLow(old.currentStock, old.minStock, old.fullStock, s.lowPct)
                    val isLow = com.mks.store.domain.StockLevel.isLow(now.currentStock, now.minStock, now.fullStock, s.lowPct)
                    if (!wasLow && isLow) displayName(now, t.ta) else null
                }
                com.mks.store.work.Reminders.lowStock(ctx, crossed, s.lowPct, t.ta)
                bill.clear()
                nav.resetTo(listOf(Screen.Home, Screen.Success(res.billId, res.total, res.received, res.change, res.credit, pid, res.kept, res.fromVaravu)))
            } catch (e: Exception) {
                error = t("சேமிக்க முடியல: ", "Could not save: ") + (e.message ?: "")
                saving = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Header(t("பணம்", "Payment"), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 1. How much
            MkCard(Modifier.fillMaxWidth(), padding = 20.dp, shape = RoundedCornerShape(28.dp)) {
                Label(t("மொத்தம்", "Total"))
                Text(Fmt.rupees(total), color = mk.text, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                if (discount > 0) Label(t("தள்ளுபடி ", "Discount ") + "− " + Fmt.rupees(discount) + " · " + t("பொருள் ", "items ") + Fmt.rupees(bill.subtotal))
                if (roundOff != 0L) Label("Round off " + Fmt.rupees(roundOff))
                Spacer(Modifier.height(8.dp))
                if (showDisc || discText.isNotBlank()) {
                    MkField(discText, { discText = it; error = "" }, t("தள்ளுபடி (₹)", "Discount (₹)"), keyboard = KeyboardType.Decimal, suffix = "₹")
                } else {
                    ChipBtn(t("− தள்ளுபடி", "− Discount")) { showDisc = true }
                }
            }

            // 2. Who (optional, needed for credit / வரவு)
            val p = bill.party
            PillButton(
                p?.name ?: t("Customer (தேவைன்னா)", "Customer (optional)"),
                onClick = { pickParty = true },
                color = if (p != null) mk.primaryBg else mk.card, textColor = if (p != null) mk.primary else mk.text,
                icon = Icons.Filled.Person, height = 52.dp, fontSize = 16, modifier = Modifier.fillMaxWidth()
            )
            if (varavu > 0) {
                MkCard(Modifier.fillMaxWidth(), color = mk.successBg, padding = 16.dp, shape = RoundedCornerShape(24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("இவருக்கு ", "They have ") + Fmt.rupees(varavu) + t(" வரவு இருக்கு", " வரவு with you"), color = mk.successText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (useVaravu) t("பில்லில் ", "Taking ") + Fmt.rupees(use) + t(" கழிக்கிறோம்", " off this bill") else t("இந்த பில்லில் கழிக்கல", "Not used on this bill"), color = mk.successText, fontSize = 14.sp)
                        }
                        androidx.compose.material3.Switch(checked = useVaravu, onCheckedChange = { useVaravu = it; text = "" })
                    }
                }
            }
            if (use > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("இன்னும் வாங்க வேண்டியது", "Still to collect"), color = mk.sub, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    Text(Fmt.rupees(payable), color = mk.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
            }

            // 3. Cash or UPI, and how much they gave
            if (payable > 0 || text.isNotBlank()) {
                com.mks.store.ui.Segmented(listOf(t("ரொக்கம்", "Cash"), "UPI / GPay", t("இரண்டும்", "Both")), if (split) 2 else if (upi) 1 else 0, {
                    split = it == 2; upi = it == 1
                    if (split && upiPart.isBlank()) upiPart = Fmt.moneyInput(payable)
                })
                if (split) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MkField(cashPart, { cashPart = it; error = "" }, t("ரொக்கம்", "Cash"), keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
                        MkField(upiPart, { upiPart = it; error = "" }, "UPI", keyboard = KeyboardType.Decimal, suffix = "₹", modifier = Modifier.weight(1f))
                    }
                    val upiNow = Parse.money(upiPart) ?: 0L
                    if (upiNow > 0 && com.mks.store.domain.Upi.valid(upiId)) MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            com.mks.store.ui.QrCode(com.mks.store.domain.Upi.link(upiId, s.shopName, upiNow, "MKS bill"), 180.dp)
                            Text("UPI " + Fmt.rupees(upiNow), color = mk.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else if (upi && com.mks.store.domain.Upi.valid(upiId)) {
                    val amt = (received ?: payable).coerceAtLeast(0)
                    if (amt > 0) MkCard(Modifier.fillMaxWidth(), padding = 16.dp, shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            com.mks.store.ui.QrCode(com.mks.store.domain.Upi.link(upiId, s.shopName, amt, "MKS bill"), 200.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(Fmt.rupees(amt), color = mk.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(t("பணம் வந்த message பார்த்துட்டு கீழ தட்டுங்க", "Check the payment alert, then tap below"), color = mk.sub, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                } else if (upi) {
                    Text(t("QR காட்ட Settings-ல UPI ID போடுங்க", "Add your UPI ID in Settings to show a QR"), color = mk.primary, fontSize = 14.sp,
                        modifier = Modifier.clickable { nav.go(Screen.Settings) })
                }
                if (!split) MkField(text, { text = it; error = "" }, if (upi) t("UPI-ல வந்தது (காலி = சரியா)", "Paid by UPI (empty = exact)") else t("Customer கொடுத்தது (காலி = சரியா)", "Customer gave (empty = exact)"), keyboard = KeyboardType.Decimal, suffix = "₹")
                if (!split) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipBtn(t("சரியா", "Exact"), selected = text.isBlank()) { text = "" }
                    if (!upi) notes.forEach { n -> ChipBtn(Fmt.rupees(n), selected = received == n && text.isNotBlank()) { text = (n / 100).toString() } }
                    ChipBtn(t("முழு கடன்", "Full credit"), selected = text == "0") { text = "0" }
                }
            }

            // 4. Result: credit, change (give or keep), or exact
            when {
                received == null -> Label(t("சரியான தொகை போடுங்க", "Enter a valid amount"))
                credit > 0 -> MkCard(Modifier.fillMaxWidth(), color = mk.warningBg, padding = 18.dp, shape = RoundedCornerShape(24.dp)) {
                    Text(t("கடன் (பாக்கி)", "Credit (balance)"), color = mk.warningText, fontSize = 16.sp)
                    Text(Fmt.rupees(credit), color = mk.warningText, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                    if (p == null) Text(t("மேல Customer தேர்ந்தெடுங்க", "Pick the customer above"), color = mk.warningText, fontSize = 14.sp)
                    if (p != null && p.limitPaise > 0 && balance + credit > p.limitPaise) {
                        Spacer(Modifier.height(6.dp))
                        com.mks.store.ui.WarnBox(t("கடன் எல்லை ${Fmt.rupees(p.limitPaise)} தாண்டுது (மொத்தம் ${Fmt.rupees(balance + credit)})", "Over the credit limit ${Fmt.rupees(p.limitPaise)} (total ${Fmt.rupees(balance + credit)})"))
                    }
                }
                change > 0 -> MkCard(Modifier.fillMaxWidth(), color = mk.successBg, padding = 18.dp, shape = RoundedCornerShape(24.dp)) {
                    Text(t("சில்லறை", "Change"), color = mk.successText, fontSize = 16.sp)
                    Text(Fmt.rupees(change), color = mk.successText, fontSize = 44.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    com.mks.store.ui.Segmented(listOf(t("✅ கொடுத்தாச்சு", "✅ Given"), t("📥 சில்லறை இல்ல, வரவில் வை", "📥 No change, keep it")), if (keep) 1 else 0, { keep = it == 1; error = "" })
                    if (keep) {
                        Spacer(Modifier.height(8.dp))
                        if (p == null) {
                            Text(t("யாருக்கு வரவு?", "Kept for whom?"), color = mk.successText, fontSize = 14.sp)
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillButton(t("Customer தேர்வு", "Pick customer"), onClick = { pickParty = true }, color = mk.card, textColor = mk.text, height = 48.dp, fontSize = 14, modifier = Modifier.weight(1f))
                                PillButton(t("🎟 Token கொடு", "🎟 Give token"), onClick = {
                                    scope.launch { bill.party = app.repo.newTokenParty(); error = "" }
                                }, color = mk.card, textColor = mk.text, height = 48.dp, fontSize = 14, modifier = Modifier.weight(1f))
                            }
                        } else {
                            val toDue = if (balance > 0 && !upi) minOf(change, balance) else 0L
                            Text(
                                if (toDue > 0) Fmt.rupees(toDue) + t(" பழைய பாக்கியில் கழியும்", " goes to the old due") +
                                    (if (change > toDue) " · " + Fmt.rupees(change - toDue) + t(" வரவு", " வரவு") else "")
                                else p.name + t("-க்கு ", " gets ") + Fmt.rupees(change) + t(" வரவு. அடுத்த பில்லில் கழியும்.", " வரவு, used on the next bill."),
                                color = mk.successText, fontSize = 14.sp
                            )
                        }
                    }
                }
                else -> Text("✓ " + t("சரியான தொகை", "Exact amount"), color = mk.successText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            if (error.isNotEmpty()) Text(error, color = mk.dangerText, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
        }
        PillButton(
            text = when {
                credit > 0 -> t("கடனில் சேமி", "Save as credit")
                keeping -> t("வரவில் வச்சு சேமி", "Save, keep change")
                else -> t("பணம் பெற்றோம்", "Payment received")
            },
            onClick = { save() },
            enabled = received != null && !saving && bill.lines.isNotEmpty(),
            icon = Icons.Filled.Check,
            height = 60.dp,
            fontSize = 18,
            color = if (credit > 0) mk.warning else mk.primary,
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        )
    }

    if (pickParty) {
        PartyPickerDialog(app, PartyType.CUSTOMER, onPick = { bill.party = it; pickParty = false; error = "" }, onDismiss = { pickParty = false })
    }
}

@Composable
fun SuccessScreen(app: MksApp, s: AppSettings, nav: Nav, data: Screen.Success) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var party by remember { mutableStateOf<Party?>(null) }
    var balance by remember { mutableStateOf(0L) }
    // Printer set up: print straight away, no preview
    LaunchedEffect(data.billId) {
        if (s.raw["auto_print"] != "0" && com.mks.store.ui.PrintShow.canPrintDirect(ctx, s)) {
            com.mks.store.ui.PrintShow.printBill(ctx, app, s, data.billId, t.ta)
        }
    }

    val scale = remember { Animatable(0f) }
    val rotation = remember { Animatable(-120f) }
    val corner = remember { Animatable(50f) }
    val tick = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val content = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        data.partyId?.let { id ->
            party = app.db.dao().party(id)
            balance = app.db.dao().balance(id)
        }
    }

    LaunchedEffect(Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        launch { scale.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 180f)) }
        launch { rotation.animateTo(0f, spring(dampingRatio = 0.5f, stiffness = 120f)) }
        launch { corner.animateTo(30f, tween(800, easing = FastOutSlowInEasing)) }
        launch {
            delay(220)
            burst.animateTo(1f, tween(1100, easing = LinearOutSlowInEasing))
        }
        delay(380)
        tick.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        content.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 220f))
    }

    val isCredit = data.credit > 0
    val color = if (isCredit) mk.warning else mk.success
    val coinColors = listOf(mk.primary, mk.warning, mk.success, Color(0xFFFBBC04), mk.danger)

    Column(Modifier.fillMaxSize().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(40.dp))
        Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val b = burst.value
                if (b > 0f && b < 1f) {
                    val c = Offset(size.width / 2, size.height / 2)
                    for (i in 0 until 12) {
                        val ang = (i * 30.0 + 15.0) * PI / 180.0
                        val dist = (60.dp.toPx() + 70.dp.toPx() * b) * (if (i % 2 == 0) 1f else 0.8f)
                        val pos = Offset(c.x + (cos(ang) * dist).toFloat(), c.y + (sin(ang) * dist).toFloat())
                        drawCircle(coinColors[i % coinColors.size], radius = 7.dp.toPx() * (1f - b * 0.5f), center = pos, alpha = 1f - b)
                    }
                }
            }
            Box(
                Modifier.size(150.dp)
                    .graphicsLayer { scaleX = scale.value; scaleY = scale.value; rotationZ = rotation.value }
                    .clip(RoundedCornerShape(percent = corner.value.toInt()))
                    .background(color),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(84.dp)) {
                    val w = size.width
                    val h = size.height
                    val path = Path().apply {
                        moveTo(w * 0.18f, h * 0.52f)
                        lineTo(w * 0.42f, h * 0.76f)
                        lineTo(w * 0.84f, h * 0.28f)
                    }
                    val pm = PathMeasure()
                    pm.setPath(path, false)
                    val seg = Path()
                    pm.getSegment(0f, pm.length * tick.value, seg, true)
                    drawPath(seg, Color.White, style = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }

        Column(
            Modifier.fillMaxWidth().weight(1f).graphicsLayer { alpha = content.value; translationY = (1f - content.value) * 60f },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                if (isCredit) t("கடனில் சேமிச்சாச்சு", "Saved as credit") else t("பணம் பெற்றோம்", "Payment received"),
                color = mk.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
            )
            Label(t("பில் #${data.billId} · ${Fmt.rupees(data.total)}", "Bill #${data.billId} · ${Fmt.rupees(data.total)}"))
            Spacer(Modifier.height(20.dp))
            MkCard(Modifier.fillMaxWidth(), padding = 20.dp, shape = RoundedCornerShape(32.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Label(t("மொத்தம்", "Total"), Modifier.weight(1f)); Text(Fmt.rupees(data.total), color = mk.text, fontSize = 17.sp)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth()) {
                    Label(t("கொடுத்தது", "Received"), Modifier.weight(1f)); Text(Fmt.rupees(data.received), color = mk.text, fontSize = 17.sp)
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = mk.line)
                if (isCredit) {
                    Text(t("பாக்கி", "Balance due"), color = mk.warningText, fontSize = 16.sp)
                    Text(Fmt.rupees(data.credit), color = mk.warningText, fontSize = 46.sp, fontWeight = FontWeight.Bold)
                    party?.let { Label(it.name + t(" · மொத்த பாக்கி ", " · total due ") + Fmt.rupees(balance)) }
                } else if (data.kept > 0) {
                    Text(t("சில்லறை வரவில் வச்சது", "Change kept as வரவு"), color = mk.successText, fontSize = 16.sp)
                    Text(Fmt.rupees(data.kept), color = mk.successText, fontSize = 46.sp, fontWeight = FontWeight.Bold)
                    party?.let { Label(it.name + t(" · மொத்த வரவு ", " · total வரவு ") + Fmt.rupees(if (balance < 0) -balance else 0)) }
                } else {
                    Text(t("திருப்பி கொடுங்க", "Give back"), color = mk.successText, fontSize = 16.sp)
                    Text(Fmt.rupees(data.change), color = mk.successText, fontSize = 52.sp, fontWeight = FontWeight.Bold)
                }
                if (data.fromVaravu > 0) Label(t("வரவில் கழித்தது ", "Paid from வரவு ") + Fmt.rupees(data.fromVaravu))
            }
        }

        com.mks.store.ui.BillActions(app, s, data.billId, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        val p = party
        if (isCredit && p != null && p.phone.isNotBlank()) {
            PillButton(
                t("WhatsApp-ல பாக்கி அனுப்பு", "Send balance on WhatsApp"),
                onClick = { com.mks.store.ui.Reminder.send(ctx, s, p, balance, reminderText(t, s.shopName, p.name, balance), t.ta) },
                color = mk.successBg, textColor = mk.successText, icon = Icons.AutoMirrored.Filled.Send,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
        }
        PillButton(t("அடுத்த பில்", "Next bill"), onClick = { nav.resetTo(listOf(Screen.Home, Screen.Billing())) }, height = 62.dp, fontSize = 18, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        PillButton(t("முகப்புக்கு போ", "Go home"), onClick = { nav.resetTo(listOf(Screen.Home)) }, color = mk.card, textColor = mk.text, modifier = Modifier.fillMaxWidth())
    }
}

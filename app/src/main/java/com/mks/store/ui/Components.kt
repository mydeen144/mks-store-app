package com.mks.store.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mks.store.domain.Fmt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** Collects a Room flow that is created once per [keys]. */
@Composable
fun <T> rememberFlow(vararg keys: Any?, initial: T, block: () -> Flow<T>): State<T> {
    val flow = remember(*keys) { block() }
    // stops reading the database while the app is in the background (saves battery)
    return flow.collectAsStateWithLifecycle(initial)
}

/** Springy press feedback (Material 3 Expressive feel). */
@Composable
fun Modifier.bounceClick(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "bounce"
    )
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled, onClick = onClick)
}

/** Rises in with a spring when first shown. */
@Composable
fun Modifier.riseIn(delayMs: Int = 0): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        p.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 260f))
    }
    return this.graphicsLayer {
        val v = p.value
        alpha = v.coerceIn(0f, 1f)
        translationY = (1f - v) * 48f
        val s = 0.94f + 0.06f * v
        scaleX = s
        scaleY = s
    }
}

@Composable
fun Header(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    val mk = LocalMk.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = mk.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = mk.sub, fontSize = 14.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

@Composable
fun IconBtn(icon: ImageVector, desc: String, onClick: () -> Unit, tint: Color? = null, bg: Color? = null, size: Dp = 48.dp) {
    val mk = LocalMk.current
    Box(
        modifier = Modifier.size(size).clip(RoundedCornerShape(16.dp)).background(bg ?: mk.card).bounceClick(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = desc, tint = tint ?: mk.text, modifier = Modifier.size(24.dp))
    }
}

@Composable
fun MkCard(
    modifier: Modifier = Modifier,
    color: Color? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val mk = LocalMk.current
    var m = modifier.clip(shape).background(color ?: mk.card)
    if (onClick != null) m = m.bounceClick(onClick = onClick)
    Column(m.padding(padding), content = content)
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color? = null,
    textColor: Color? = null,
    icon: ImageVector? = null,
    height: Dp = 56.dp,
    fontSize: Int = 17
) {
    val mk = LocalMk.current
    val bg = if (enabled) (color ?: mk.primary) else mk.card2
    val fg = if (enabled) (textColor ?: mk.onPrimary) else mk.sub
    Row(
        modifier = modifier.height(height).clip(RoundedCornerShape(50)).background(bg).bounceClick(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = fg, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val mk = LocalMk.current
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(mk.card2).padding(4.dp)) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            Box(
                modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(50))
                    .background(if (sel) mk.card else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = if (sel) mk.text else mk.sub, fontSize = 14.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
    }
}

@Composable
fun ChipBtn(text: String, selected: Boolean = false, onClick: () -> Unit) {
    val mk = LocalMk.current
    Box(
        modifier = Modifier.height(44.dp).clip(RoundedCornerShape(14.dp))
            .background(if (selected) mk.primary else mk.card2)
            .bounceClick(onClick = onClick).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (selected) mk.onPrimary else mk.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

/** Horizontal row of shelf groups. null = all, "" = items without a group. */
@Composable
fun CategoryChips(selected: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier, allLabel: String? = null) {
    val t = LocalTx.current
    androidx.compose.foundation.lazy.LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item { ChipBtn(allLabel ?: t("எல்லாம்", "All"), selected = selected == null) { onSelect(null) } }
        val cats = com.mks.store.domain.Catalog.categories.filter { Shelf.showFruit || it != com.mks.store.domain.Catalog.FRUIT }
        items(cats.size) { i ->
            val c = cats[i]
            ChipBtn(c, selected = selected == c) { onSelect(c) }
        }
        item { ChipBtn(t("மற்றவை", "Others"), selected = selected == "") { onSelect("") } }
    }
}

/** Bottom bar: Home, Bill, Credit, More. Stock and Reports live under More. */
enum class Tab { HOME, BILL, CREDIT, MORE, STOCK, REPORTS }

@Composable
fun BottomNav(current: Tab, onTab: (Tab) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val items = listOf(
        Triple(Tab.HOME, Icons.Filled.Home, t("முகப்பு", "Home")),
        Triple(Tab.BILL, Icons.Filled.Add, t("பில்", "Bill")),
        Triple(Tab.CREDIT, Icons.Filled.AccountBalanceWallet, t("கடன்", "Credit")),
        Triple(Tab.MORE, Icons.Filled.Menu, t("மேலும்", "More"))
    )
    val shown = if (current == Tab.STOCK || current == Tab.REPORTS) Tab.MORE else current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(50)).background(mk.card).padding(6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (tab, icon, label) ->
            val sel = tab == shown
            Row(
                modifier = Modifier.height(52.dp).clip(RoundedCornerShape(50))
                    .background(if (sel) mk.primary else Color.Transparent)
                    .bounceClick { onTab(tab) }
                    .padding(horizontal = if (sel) 16.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = if (sel) mk.onPrimary else mk.sub, modifier = Modifier.size(24.dp))
                if (sel) {
                    Spacer(Modifier.width(6.dp))
                    Text(label, color = mk.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun Avatar(name: String, seed: Long, size: Dp = 44.dp) {
    val mk = LocalMk.current
    val (bg, fg) = mk.avatars[(seed % mk.avatars.size).toInt().let { if (it < 0) -it else it }]
    val letter = name.trim().take(1).ifEmpty { "?" }
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(letter, color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** Counts up to the value with an animation; always ends on the exact paise. */
@Composable
fun MoneyCounter(paise: Long, style: TextStyle, color: Color) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(paise) {
        a.animateTo(paise.toFloat(), tween(durationMillis = 800, easing = FastOutSlowInEasing))
    }
    val shown = if (a.isRunning) a.value.toLong() else paise
    Text(Fmt.rupees(shown), style = style, color = color, maxLines = 1)
}

/**
 * One size standard for every page.
 * Page edge 16 · card inside 16 · card corner 20 · gap 12.
 * Text: title 22 · section 17 · body 16 · note 14 · big number 32 · total 44.
 * Buttons: main 56–60 · normal 48 · chip 44 (nothing you tap under 44).
 */
object Dim {
    val page = 16.dp
    val cardPad = 16.dp
    val corner = 20.dp
    val gap = 12.dp
    val touch = 48.dp
}

/** Expiry helpers: dates are stored as the start of the day. */
object Expiry {
    fun today(): Long = com.mks.store.domain.Days.today().first
    /** days left (negative = already expired); null = no date */
    fun daysLeft(day: Long): Long? = if (day <= 0) null else Math.floorDiv(day - today(), 86_400_000L)
    fun expired(p: com.mks.store.data.Product): Boolean = (daysLeft(p.expiryDay) ?: 1) < 0
    fun soon(p: com.mks.store.data.Product, within: Long = 7): Boolean = daysLeft(p.expiryDay)?.let { it in 0..within } == true
    fun fmt(day: Long): String = java.text.SimpleDateFormat("dd MMM yyyy", java.util.Locale.ENGLISH).format(java.util.Date(day))

    /** Android date picker; gives the start of the chosen day. */
    fun pick(ctx: android.content.Context, initial: Long, onPick: (Long) -> Unit) {
        val c = java.util.Calendar.getInstance().apply { if (initial > 0) timeInMillis = initial }
        android.app.DatePickerDialog(ctx, { _, y, m, d ->
            val r = java.util.Calendar.getInstance().apply { clear(); set(y, m, d) }
            onPick(r.timeInMillis)
        }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DAY_OF_MONTH)).show()
    }
}

/** A warning that must be seen: red box, not small grey text. */
@Composable
fun WarnBox(text: String, modifier: Modifier = Modifier) {
    val mk = LocalMk.current
    Text(
        "⚠️ $text", color = mk.dangerText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(mk.dangerBg).padding(horizontal = 12.dp, vertical = 10.dp)
    )
}

@Composable
fun MkField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    suffix: String? = null,
    password: Boolean = keyboard == KeyboardType.Password || keyboard == KeyboardType.NumberPassword,
    /** big number entry (quantity / amount) */
    big: Boolean = false
) {
    val mk = LocalMk.current
    // the unit (kg, g, ₹) is part of the value: clear and dark, not a faint note
    val suffixContent: (@Composable () -> Unit)? = if (suffix != null) {
        { Text(suffix, color = mk.primary, fontSize = if (big) 22.sp else 16.sp, fontWeight = FontWeight.Bold) }
    } else null
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = singleLine,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        shape = RoundedCornerShape(16.dp),
        suffix = suffixContent,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        textStyle = TextStyle(fontSize = if (big) 30.sp else 18.sp, color = mk.text, fontWeight = if (big) FontWeight.Bold else FontWeight.Normal),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = mk.primary,
            unfocusedBorderColor = mk.line,
            focusedContainerColor = mk.card,
            unfocusedContainerColor = mk.card
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/** Full-width rounded dialog sheet. */
@Composable
fun MkDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val mk = LocalMk.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(mk.bg).padding(20.dp),
            content = content
        )
    }
}

@Composable
fun DialogTitle(text: String) {
    val mk = LocalMk.current
    Text(text, color = mk.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 12.dp))
}

@Composable
fun EmptyState(title: String, body: String) {
    val mk = LocalMk.current
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(body, color = mk.sub, fontSize = 15.sp)
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text, color = LocalMk.current.sub, fontSize = 14.sp, modifier = modifier)
}

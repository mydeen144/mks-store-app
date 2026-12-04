package com.mks.store.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import com.mks.store.MksApp
import kotlinx.coroutines.launch
import com.mks.store.data.CartLine
import com.mks.store.data.Party
import com.mks.store.data.Setting
import com.mks.store.security.Backup
import com.mks.store.ui.screens.BillingScreen
import com.mks.store.ui.screens.BillsScreen
import com.mks.store.ui.screens.CreditScreen
import com.mks.store.ui.screens.HomeScreen
import com.mks.store.ui.screens.HomeUseScreen
import com.mks.store.ui.screens.LedgerScreen
import com.mks.store.ui.screens.LockScreen
import com.mks.store.ui.screens.PaymentScreen
import com.mks.store.ui.screens.ProductEditScreen
import com.mks.store.ui.screens.PurchaseScreen
import com.mks.store.ui.screens.PurchasesScreen
import com.mks.store.ui.screens.ReportsScreen
import com.mks.store.ui.screens.SettingsScreen
import com.mks.store.ui.screens.StockScreen
import com.mks.store.ui.screens.SuccessScreen
import com.mks.store.ui.screens.TodayPriceScreen

sealed interface Screen {
    data object Home : Screen
    data class Billing(val voice: Boolean = false) : Screen
    data object Payment : Screen
    data class Success(val billId: Long, val total: Long, val received: Long, val change: Long, val credit: Long, val partyId: Long?, val kept: Long = 0, val fromVaravu: Long = 0) : Screen
    data class Stock(val lowOnly: Boolean = false) : Screen
    data class ProductEdit(val id: Long?) : Screen
    data class TodayPrice(val missingOnly: Boolean = false) : Screen
    data object Purchase : Screen
    data object HomeUse : Screen
    data object Credit : Screen
    data class Ledger(val partyId: Long) : Screen
    data object Reports : Screen
    data object PriceAdvice : Screen
    data object Expiry : Screen
    data object Business : Screen
    data object CashMoves : Screen
    data object StockTake : Screen
    data object Repack : Screen
    data object PriceRules : Screen
    data object Bills : Screen
    data object Purchases : Screen
    data object Expenses : Screen
    data object Waste : Screen
    data object ToBuy : Screen
    data class DayClose(val day: Long) : Screen
    data object DayIn : Screen
    data object More : Screen
    data object Setup : Screen
    data class BuyList(val day: Long) : Screen
    data class History(val day: Long) : Screen
    data object Settings : Screen
}

/** Is the shop open right now (Day In done, not closed, not a leave)? Entry screens need it. */
object DayState {
    var open by mutableStateOf(true)
    /** what to do once the shop is opened (set when an entry was tried while closed) */
    var pending by mutableStateOf<(() -> Unit)?>(null)

    /** Runs [action] if the shop is open, else asks for Day In first. */
    fun needOpen(action: () -> Unit) {
        if (open) action() else pending = action
    }
}

class Nav(private val stack: SnapshotStateList<Screen>) {
    val size: Int get() = stack.size
    fun go(s: Screen) {
        val entry = s is Screen.Billing || s is Screen.Purchase || s is Screen.Expenses || s is Screen.Waste || s is Screen.HomeUse
        if (entry) DayState.needOpen { stack.add(s) } else stack.add(s)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun tab(tab: Tab) {
        val target = when (tab) {
            Tab.HOME -> null
            Tab.BILL -> { resetTo(listOf(Screen.Home)); go(Screen.Billing()); return }
            Tab.CREDIT -> Screen.Credit
            Tab.MORE -> Screen.More
            Tab.STOCK -> Screen.Stock()
            Tab.REPORTS -> Screen.Reports
        }
        resetTo(if (target == null) listOf(Screen.Home) else listOf(Screen.Home, target))
    }

    fun resetTo(screens: List<Screen>) {
        val copy = screens.toList()
        stack.clear()
        stack.addAll(copy)
    }
}

/** Voice typing language. Tamil by default, even when the screens are in English. */
/** Read by small shared widgets (group chips) that do not get the settings passed in. */
object Shelf {
    var showFruit: Boolean = false
}

object VoiceLang {
    var code: String = "ta-IN"
}

data class AppSettings(
    val ta: Boolean,
    val shopName: String,
    val roundStep: Long,
    val gramStep: Long,
    val raw: Map<String, String>,
    /** low-stock alert at this % of the stock after the last purchase */
    val lowPct: Int = com.mks.store.domain.StockLevel.DEFAULT_PCT
) {
    /** Fruit is hidden until the owner turns it on */
    val showFruit: Boolean get() = raw["show_fruit"] == "1"
    fun visible(list: List<com.mks.store.data.Product>) =
        list.filter { it.category != com.mks.store.data.MISC && (showFruit || it.category != com.mks.store.domain.Catalog.FRUIT) }
    companion object {
        fun from(map: Map<String, String>) = AppSettings(
            ta = map["lang"] != "en",
            shopName = map["shop_name"]?.takeIf { it.isNotBlank() } ?: "MKS Store",
            roundStep = map["round_step"]?.toLongOrNull() ?: 100L,
            gramStep = map["gram_step"]?.toLongOrNull() ?: 5L,
            raw = map,
            lowPct = map["low_pct"]?.toIntOrNull() ?: com.mks.store.domain.StockLevel.DEFAULT_PCT
        ).also { Shelf.showFruit = map["show_fruit"] == "1"; com.mks.store.domain.Fmt.tamil = map["lang"] != "en" }
    }
}

/** The bill being made. Lives above the screens so Billing -> Payment keeps it. */
class BillingState {
    val lines = mutableStateListOf<CartLine>()
    var party by mutableStateOf<Party?>(null)
    val subtotal: Long get() = lines.sumOf { it.amount }
    fun clear() {
        lines.clear()
        party = null
    }
}

@Composable
fun AppRoot(app: MksApp, locked: Boolean, onUnlock: () -> Unit, openTarget: String? = null, onOpened: () -> Unit = {}) {
    val settingsList by rememberFlow(initial = null as List<Setting>?) { app.db.dao().observeSettings() }
    // App's own light / dark choice (dark = pure black, cheapest on AMOLED screens)
    val themePick = settingsList?.firstOrNull { it.k == "theme" }?.v
    val systemDark = isSystemInDarkTheme()
    MksTheme(dark = when (themePick) { "dark" -> true; "light" -> false; else -> systemDark }) {
        val mk = LocalMk.current
        val list = settingsList
        Box(Modifier.fillMaxSize().background(mk.bg)) {
            if (list != null) {
                val settings = remember(list) { AppSettings.from(com.mks.store.SharedSettings.merge(app, list.associate { it.k to it.v })) }
                VoiceLang.code = if (settings.raw["voice_lang"] == "en") "en-IN" else "ta-IN"
                CompositionLocalProvider(LocalTx provides Tx(settings.ta)) {
                    // The opening animation: first open of the day only
                    val todayKey = remember { com.mks.store.domain.Days.today().first.toString() }
                    var splash by remember { mutableStateOf(settings.raw["splash_day"] != todayKey) }
                    LaunchedEffect(Unit) { if (splash) app.repo.put("splash_day", todayKey) }
                    val testing = remember { com.mks.store.TestMode.on(app) }
                    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                    if (testing) Text(
                        if (settings.ta) "🧪 TEST MODE · உண்மையான கணக்கு இல்ல" else "🧪 TEST MODE · not the real accounts",
                        color = androidx.compose.ui.graphics.Color(0xFF3D2E00), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color(0xFFFFD54F)).padding(vertical = 4.dp)
                    )
                    // Rest screen: after 3 minutes untouched, go black (screen stays on, battery barely used)
                    var lastTouch by remember { mutableStateOf(System.currentTimeMillis()) }
                    var resting by remember { mutableStateOf(false) }
                    val restOn = settings.raw["idle_screen"] != "0"
                    LaunchedEffect(lastTouch, restOn, locked) {
                        resting = false
                        if (restOn && !locked) { kotlinx.coroutines.delay(3 * 60_000L); resting = true }
                    }
                    Box(Modifier.fillMaxSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                val n = System.currentTimeMillis()
                                if (n - lastTouch > 1000) lastTouch = n
                            }
                        }
                    }) {
                        if (locked) LockScreen(app, onUnlock) else MainNav(app, settings, openTarget, onOpened)
                        if (!locked) UndoBar()
                        if (splash) SplashOverlay { splash = false }
                        if (!splash) CrashReport(app)
                        PrintOverlay()
                        if (resting) RestScreen(app) { lastTouch = System.currentTimeMillis(); resting = false }
                    }
                    }
                }
            }
        }
    }
}

/** Black screen with only today's sales and the time; any touch wakes the app. */
@Composable
private fun RestScreen(app: MksApp, onWake: () -> Unit) {
    val today = remember { com.mks.store.domain.Days.today() }
    val sales by rememberFlow(initial = 0L) { app.db.dao().observeSales(today.first, today.second) }
    val ta = LocalTx.current.ta
    Box(
        Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)
            .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { onWake() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH).format(java.util.Date()), color = androidx.compose.ui.graphics.Color(0xFF8A8A8E), fontSize = 40.sp)
            Text((if (ta) "இன்றைய விற்பனை " else "Today's sales ") + com.mks.store.domain.Fmt.rupees(sales), color = androidx.compose.ui.graphics.Color(0xFF6E6E73), fontSize = 18.sp)
            Text(if (ta) "தொட்டா திறக்கும்" else "Touch to open", color = androidx.compose.ui.graphics.Color(0xFF48484A), fontSize = 14.sp)
        }
    }
}

@Composable
private fun MainNav(app: MksApp, s: AppSettings, openTarget: String?, onOpened: () -> Unit) {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val nav = remember { Nav(stack) }
    val billing = remember { BillingState() }

    BackHandler(enabled = stack.size > 1) { nav.back() }

    // First run (and after an update that adds items): put in the default shop items
    LaunchedEffect(Unit) {
        if (app.db.dao().setting("seed_v1") == null) {
            app.repo.seedDefaults(com.mks.store.domain.Catalog.products())
            app.repo.put("seed_v1", "1")
        }
        runCatching { app.repo.ensureCodes() }
        if (app.db.dao().setting("units_v1") != "1") runCatching { app.repo.seedUnits(); app.repo.put("units_v1", "1") }
        if (com.mks.store.TestMode.on(app) && app.db.dao().setting("test_filled") != "1") {
            runCatching { app.repo.fillTestData(); app.repo.put("test_filled", "1") }
        }
    }
    // Start page: first-time setup, else Day In when today isn't started yet
    LaunchedEffect(Unit) {
        val dao = app.db.dao()
        val today = com.mks.store.domain.Days.today().first
        when {
            dao.setting("setup_done") == null && !com.mks.store.TestMode.on(app) -> nav.resetTo(listOf(Screen.Setup))
            dao.dayClose(today) == null -> nav.resetTo(listOf(Screen.DayIn))
        }
    }
    // Keep "is the shop open" up to date
    val todayStart = remember { com.mks.store.domain.Days.today().first }
    val todayRow by rememberFlow(initial = null as com.mks.store.data.DayClose?) { app.db.dao().observeDayClose(todayStart) }
    var rowLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(todayRow) { rowLoaded = true }
    val openNow = !rowLoaded || todayRow.let { it != null && !it.leave && it.closedAt == null }
    androidx.compose.runtime.SideEffect { DayState.open = openNow }
    DayState.pending?.let { action ->
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val t = LocalTx.current
        val row = todayRow
        MkDialog({ DayState.pending = null }) {
            DialogTitle(if (row?.closedAt != null) t("கடை மூடியிருக்கு", "Shop is closed") else t("இன்னும் Day In பண்ணல", "No Day In yet"))
            androidx.compose.material3.Text(
                t("Entry போட Day In வேணும். பார்க்க மட்டும்னா வேண்டாம்.", "Entries need Day In. Viewing doesn't."),
                color = LocalMk.current.text, fontSize = 15.sp
            )
            Spacer(Modifier.height(14.dp))
            PillButton(
                if (row?.closedAt != null) "🔓 " + t("மறுபடி Day In பண்ணி தொடரு", "Open again and continue") else t("Day In பண்ணு", "Do Day In"),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    DayState.pending = null
                    if (row == null || (row.leave && row.closedAt == null)) nav.resetTo(listOf(Screen.DayIn))
                    else scope.launch {
                        app.repo.dayIn(todayStart, row.openingPaise)
                        DayState.open = true
                        action()
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            PillButton(t("வேண்டாம்", "Not now"), onClick = { DayState.pending = null }, color = LocalMk.current.card2, textColor = LocalMk.current.text, modifier = Modifier.fillMaxWidth())
        }
    }

    // Opened from a reminder
    LaunchedEffect(openTarget) {
        when (openTarget) {
            com.mks.store.work.Reminders.OPEN_DAY_IN -> nav.resetTo(listOf(Screen.DayIn))
            com.mks.store.work.Reminders.OPEN_DAY_OUT -> nav.resetTo(listOf(Screen.Home, Screen.DayClose(com.mks.store.domain.Days.today().first)))
        }
        if (openTarget != null) onOpened()
    }
    LaunchedEffect(Unit) {
        // Data just came from another phone: forget that phone's backup place
        if (com.mks.store.security.Handover.takeReceived(app)) {
            for (k in listOf("backup_uri", "last_backup", "backup_error", "handed_over")) app.repo.put(k, "")
        }
        Backup.autoBackup(app)
    }
    // Look for an update once a day (and again only if one was found today)
    LaunchedEffect(Unit) {
        val dao = app.db.dao()
        val today = com.mks.store.domain.Days.today().first.toString()
        if (dao.setting("update_day") != today || dao.setting("update_found") == today) {
            val u = com.mks.store.security.Updater.check(app)
            UpdateState.available = u
            app.repo.put("update_day", today)
            app.repo.put("update_found", if (u != null) today else "")
        }
        runCatching { com.mks.store.security.DailyExport.uploadPending(app) }
    }

    // Tablets: keep a comfortable reading width, centred
    Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.TopCenter) {
    AnimatedContent(
        modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
        targetState = stack.last(),
        transitionSpec = {
            (fadeIn(tween(220)) + slideInVertically(tween(280)) { it / 14 }) togetherWith fadeOut(tween(120))
        },
        label = "nav"
    ) { screen ->
        when (screen) {
            Screen.Home -> HomeScreen(app, s, nav)
            is Screen.Billing -> BillingScreen(app, s, nav, billing, screen.voice)
            Screen.Payment -> PaymentScreen(app, s, nav, billing)
            is Screen.Success -> SuccessScreen(app, s, nav, screen)
            is Screen.Stock -> StockScreen(app, s, nav, screen.lowOnly)
            is Screen.ProductEdit -> ProductEditScreen(app, s, nav, screen.id)
            is Screen.TodayPrice -> TodayPriceScreen(app, s, nav, screen.missingOnly)
            Screen.Purchase -> PurchaseScreen(app, s, nav)
            Screen.HomeUse -> HomeUseScreen(app, s, nav)
            Screen.Waste -> HomeUseScreen(app, s, nav, waste = true)
            Screen.Expenses -> com.mks.store.ui.screens.ExpensesScreen(app, s, nav)
            Screen.ToBuy -> com.mks.store.ui.screens.ToBuyScreen(app, s, nav)
            is Screen.DayClose -> com.mks.store.ui.screens.DayCloseScreen(app, s, nav, screen.day)
            Screen.DayIn -> com.mks.store.ui.screens.DayInScreen(app, s, nav)
            Screen.More -> com.mks.store.ui.screens.MoreMenuScreen(nav)
            Screen.Setup -> com.mks.store.ui.screens.SetupScreen(app, s, nav)
            is Screen.BuyList -> com.mks.store.ui.screens.BuyListScreen(app, s, nav, screen.day)
            is Screen.History -> com.mks.store.ui.screens.HistoryScreen(app, s, nav, screen.day)
            Screen.Credit -> CreditScreen(app, s, nav)
            is Screen.Ledger -> LedgerScreen(app, s, nav, screen.partyId)
            Screen.Reports -> ReportsScreen(app, nav)
            Screen.PriceAdvice -> com.mks.store.ui.screens.PriceAdviceScreen(app, s, nav)
            Screen.Expiry -> com.mks.store.ui.screens.ExpiryScreen(app, nav)
            Screen.Business -> com.mks.store.ui.screens.BusinessScreen(app, s, nav)
            Screen.CashMoves -> com.mks.store.ui.screens.CashMovesScreen(app, nav)
            Screen.StockTake -> com.mks.store.ui.screens.StockTakeScreen(app, s, nav)
            Screen.Repack -> com.mks.store.ui.screens.RepackScreen(app, s, nav)
            Screen.PriceRules -> com.mks.store.ui.screens.PriceRulesScreen(app, nav)
            Screen.Bills -> BillsScreen(app, s, nav, billing)
            Screen.Purchases -> PurchasesScreen(app, nav)
            Screen.Settings -> SettingsScreen(app, s, nav)
        }
    }
    }
}

/** Saves one setting. */
suspend fun MksApp.putSetting(k: String, v: String) = repo.put(k, v)


/** After the app closed by itself: shows the reason once, with a button to send it on WhatsApp. */
@Composable
private fun CrashReport(app: MksApp) {
    val t = LocalTx.current
    val mk = LocalMk.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val file = remember { java.io.File(app.filesDir, com.mks.store.CRASH_FILE) }
    var text by remember { mutableStateOf(if (file.exists()) file.readText() else null) }
    val report = text ?: return
    fun close() { file.delete(); text = null }
    MkDialog({ close() }) {
        DialogTitle(t("App திடீர்னு மூடிடுச்சு", "The app closed by itself"))
        androidx.compose.material3.Text(
            t("மன்னிக்கவும். இந்த விவரத்தை developer-க்கு அனுப்புங்க, சரி பண்ணிடலாம்.", "Sorry. Send these details to the developer so it can be fixed."),
            color = mk.text, fontSize = 15.sp
        )
        Spacer(Modifier.height(12.dp))
        PillButton(t("விவரம் அனுப்பு", "Send details"), onClick = {
            try {
                ctx.startActivity(android.content.Intent.createChooser(
                    android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, report), null
                ))
            } catch (_: Exception) { }
            close()
        }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        PillButton(t("மூடு", "Close"), onClick = { close() }, color = mk.card2, textColor = mk.text, modifier = Modifier.fillMaxWidth())
    }
}

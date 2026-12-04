package com.mks.store.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.domain.Fmt
import com.mks.store.security.Backup
import com.mks.store.security.Bio
import com.mks.store.security.WrongPasswordException
import com.mks.store.ui.AppSettings
import com.mks.store.ui.DialogTitle
import com.mks.store.ui.Header
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkDialog
import com.mks.store.ui.MkField
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Segmented
import com.mks.store.ui.putSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var shopName by remember { mutableStateOf(s.shopName) }
    var shopPhone by remember { mutableStateOf(s.raw["shop_phone"].orEmpty()) }
    var shopAddress by remember { mutableStateOf(s.raw["shop_address"].orEmpty()) }
    var upiId by remember { mutableStateOf(s.raw["upi_id"].orEmpty()) }
    var hasPin by remember { mutableStateOf(runCatching { app.secure.hasPin() }.getOrDefault(false)) }
    var giveDialog by remember { mutableStateOf(false) }
    var driveForRestore by remember { mutableStateOf(false) }
    var restoreToken by remember { mutableStateOf<String?>(null) }
    val connectDrive = rememberDriveConnect { token, reason ->
        if (token == null) Toast.makeText(ctx, t("Drive இணைக்க முடியல: ", "Could not connect Drive: ") + (reason ?: ""), Toast.LENGTH_LONG).show()
        else if (driveForRestore) restoreToken = token
        else scope.launch {
            app.putSetting("drive_on", "1")
            val mail = com.mks.store.security.Drive.email(token)
            app.putSetting("drive_email", mail.orEmpty())
            Toast.makeText(ctx, t("Drive இணைஞ்சது ✓ ", "Drive connected ✓ ") + (mail ?: ""), Toast.LENGTH_SHORT).show()
            // make the "MKS Store" folder now, so it shows in Drive straight away (also in test mode)
            val folderErr = runCatching {
                com.mks.store.security.Drive.withToken(app, token) { tok -> com.mks.store.security.Drive.ensureFolder(app, tok) }
            }.exceptionOrNull()
            if (folderErr != null) {
                Toast.makeText(ctx, t("Drive folder உருவாக்க முடியல: ", "Could not make the Drive folder: ") + (folderErr.message ?: folderErr.javaClass.simpleName), Toast.LENGTH_LONG).show()
                app.putSetting("export_error", "drive: " + (folderErr.message ?: folderErr.javaClass.simpleName))
            } else if (!com.mks.store.TestMode.on(app)) {
                val err = com.mks.store.security.DailyExport.run(app, com.mks.store.domain.Days.today().first, t.ta, force = true)
                Toast.makeText(ctx, if (err == null) t("Drive-ல \"MKS Store\" folder-ல சேமிச்சாச்சு ✓", "Saved to the \"MKS Store\" folder in Drive ✓")
                    else t("சேமிப்பு பிரச்சனை: ", "Save problem: ") + err, Toast.LENGTH_LONG).show()
            } else Toast.makeText(ctx, t("Drive-ல \"MKS Store\" folder தயார் ✓ (Test mode-ல files சேமிக்காது)", "\"MKS Store\" folder ready in Drive ✓ (no files in test mode)"), Toast.LENGTH_LONG).show()
        }
    }
    var unlinkAsk by remember { mutableStateOf(false) }
    var switchAfterUnlink by remember { mutableStateOf(false) }
    var ownerPhone by remember { mutableStateOf(s.raw["owner_phone"].orEmpty()) }
    var ownerEmail by remember { mutableStateOf(s.raw["owner_email"].orEmpty()) }
    var printerDialog by remember { mutableStateOf(false) }
    val askBt = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) printerDialog = true
    }
    val takeData = com.mks.store.ui.rememberHandoverReceive(app)
    var setPinDialog by remember { mutableStateOf(false) }
    var removePinDialog by remember { mutableStateOf(false) }
    var bio by remember { mutableStateOf(runCatching { app.secure.bioEnabled }.getOrDefault(false)) }
    val bioAvailable = remember { runCatching { Bio.available(ctx) }.getOrDefault(false) }
    var pinDialog by remember { mutableStateOf(false) }
    var pwdDialog by remember { mutableStateOf(false) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var hasPwd by remember { mutableStateOf(runCatching { app.secure.backupPassword() != null }.getOrDefault(false)) }

    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_LONG).show()

    fun runBackup(uri: Uri) {
        val pwd = app.secure.backupPassword()
        if (pwd == null) { pwdDialog = true; return }
        busy = true
        scope.launch {
            try {
                Backup.export(app, uri, pwd)
                app.putSetting("last_backup", System.currentTimeMillis().toString())
                app.putSetting("backup_error", "")
                toast(t("Backup ஆச்சு", "Backup done"))
            } catch (e: Exception) {
                toast(t("Backup ஆகல: ", "Backup failed: ") + e.javaClass.simpleName)
            }
            busy = false
        }
    }

    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            } catch (e: Exception) { }
            scope.launch { app.putSetting("backup_uri", uri.toString()) }
            runBackup(uri)
        }
    }
    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) restoreUri = uri
    }

    var group by remember { mutableStateOf(-1) }
    val groupNames = listOf(
        t("🏪  கடை & மொழி", "🏪  Shop & language"),
        t("🖨  Bill & Printer", "🖨  Bill & printer"),
        t("☁  Backup & Data", "☁  Backup & data"),
        t("🔒  பாதுகாப்பு & Update", "🔒  Security & update")
    )
    androidx.activity.compose.BackHandler(enabled = group >= 0) { group = -1 }
    var askTest by remember { mutableStateOf(false) }
    if (askTest) {
        val testing = com.mks.store.TestMode.on(ctx)
        com.mks.store.ui.MkDialog({ askTest = false }) {
            com.mks.store.ui.DialogTitle(if (testing) t("உண்மையான கணக்குக்கு திரும்பவா?", "Back to the real accounts?") else t("Test mode on பண்ணவா?", "Turn on test mode?"))
            Text(t("App ஒரு தடவை மூடி திறக்கும்.", "The app will restart once."), color = mk.sub, fontSize = 15.sp)
            Spacer(Modifier.height(12.dp))
            PillButton(t("சரி", "OK"), onClick = {
                com.mks.store.TestMode.set(ctx, !testing)
                com.mks.store.security.Backup.restartApp(ctx)
            }, modifier = Modifier.fillMaxWidth())
        }
    }

    val lastBackup = s.raw["last_backup"]?.toLongOrNull()
    val backupUri = s.raw["backup_uri"]?.takeIf { it.isNotBlank() }
    val backupError = s.raw["backup_error"]?.takeIf { it.isNotBlank() }

    Column(Modifier.fillMaxSize()) {
        Header(t("Settings", "Settings"), onBack = { if (group >= 0) group = -1 else nav.back() },
            subtitle = if (group >= 0) groupNames[group] else null)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Four groups; one open at a time
            if (group < 0) {
                groupNames.forEachIndexed { i, name ->
                    PillButton(name, onClick = { group = i }, color = mk.card, textColor = mk.text, height = 60.dp, fontSize = 17, modifier = Modifier.fillMaxWidth())
                }
            }

            if (group == 0) Section(t("மொழி", "Language")) {
                Segmented(listOf("தமிழ்", "English"), if (s.ta) 0 else 1, { i -> scope.launch { app.putSetting("lang", if (i == 0) "ta" else "en") } })
            }

            if (group == 0) Section(t("பேசும் மொழி (voice)", "Voice language")) {
                Segmented(listOf("தமிழ்", "English"), if (s.raw["voice_lang"] == "en") 1 else 0, { i -> scope.launch { app.putSetting("voice_lang", if (i == 0) "ta" else "en") } })
                Label(t("தமிழ்-ல வச்சா தமிழ், English ரெண்டும் புரியும்.", "Tamil understands both Tamil and English words."))
            }

            if (group == 0) Section(t("கடை", "Shop")) {
                MkField(shopName, { shopName = it }, t("கடை பெயர்", "Shop name"))
                Spacer(Modifier.height(8.dp))
                PillButton(t("பெயர் சேமி", "Save name"), onClick = { scope.launch { app.putSetting("shop_name", shopName.trim()); toast(t("சேமிச்சாச்சு", "Saved")) } },
                    enabled = shopName.isNotBlank() && shopName.trim() != s.shopName, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
            }

            if (group == 0) Section(t("பில் மொத்தம் round off", "Round bill total")) {
                val opts = listOf(1L, 50L, 100L)
                Segmented(listOf(t("இல்லை", "None"), t("50 பைசா", "50 paise"), "₹1"), opts.indexOf(s.roundStep).coerceAtLeast(0), { i -> scope.launch { app.putSetting("round_step", opts[i].toString()) } })
            }

            if (group == 0) Section(t("₹-க்கு கொடுக்கும்போது கிராம் round", "Grams rounding for ₹ sales")) {
                val opts = listOf(1L, 5L, 10L)
                Segmented(listOf("1 g", "5 g", "10 g"), opts.indexOf(s.gramStep).coerceAtLeast(0), { i -> scope.launch { app.putSetting("gram_step", opts[i].toString()) } })
            }

            if (group == 0) Section(t("கடை விவரம் (பில்லில் வரும்)", "Shop details (shown on bills)")) {
                MkField(shopPhone, { shopPhone = it.filter { c -> c.isDigit() || c == ' ' || c == '+' }.take(16) }, t("கடை phone", "Shop phone"), keyboard = KeyboardType.Phone)
                Spacer(Modifier.height(8.dp))
                MkField(shopAddress, { shopAddress = it.take(80) }, t("முகவரி (விருப்பம்)", "Address (optional)"))
                Spacer(Modifier.height(8.dp))
                MkField(upiId, { upiId = it.trim().take(60) }, t("UPI ID (உதா: 98xxxxxx@okaxis)", "UPI ID (e.g. 98xxxxxx@okaxis)"))
                Label(t("GPay-ல உங்க பெயரை தொட்டா UPI ID தெரியும். இது இருந்தா பில்லுக்கு QR வரும்.", "In GPay tap your photo to see your UPI ID. With it, bills get a pay QR."))
                if (upiId.isNotBlank() && !com.mks.store.domain.Upi.valid(upiId)) Text(t("UPI ID சரியா இல்ல", "UPI ID doesn't look right"), color = mk.dangerText, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                val changed = shopPhone != s.raw["shop_phone"].orEmpty() || shopAddress != s.raw["shop_address"].orEmpty() || upiId != s.raw["upi_id"].orEmpty()
                PillButton(t("சேமி", "Save"), onClick = {
                    scope.launch {
                        app.putSetting("shop_phone", shopPhone.trim()); app.putSetting("shop_address", shopAddress.trim()); app.putSetting("upi_id", upiId.trim())
                        toast(t("சேமிச்சாச்சு", "Saved"))
                    }
                }, enabled = changed && (upiId.isBlank() || com.mks.store.domain.Upi.valid(upiId)), height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
            }

            if (group == 0) Section(t("Stock குறைவு alert", "Low stock alert")) {
                Label(t("கடைசியா வாங்கின stock-ல இவ்வளவு %-க்கு கீழ வந்தா alert வரும்.", "Alert when stock falls below this % of the last purchased stock."))
                Spacer(Modifier.height(6.dp))
                val opts = listOf(10, 15, 20)
                Segmented(opts.map { "$it%" }, opts.indexOf(s.lowPct).let { if (it < 0) 2 else it }, { i -> scope.launch { app.putSetting("low_pct", opts[i].toString()) } })
            }

            if (group == 0) Section(t("திரை (battery மிச்சம்)", "Screen (saves battery)")) {
                Label(t("கருப்பு = AMOLED screen-ல battery மிச்சம்", "Dark = saves battery on AMOLED screens"))
                Spacer(Modifier.height(6.dp))
                val modes = listOf("system", "dark", "light")
                Segmented(listOf(t("Phone போல", "Like phone"), t("கருப்பு", "Dark"), t("வெள்ளை", "Light")),
                    modes.indexOf(s.raw["theme"] ?: "system").coerceAtLeast(0), { i -> scope.launch { app.putSetting("theme", modes[i]) } })
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("3 நிமிஷம் தொடலைன்னா ஓய்வு திரை (கருப்பு)", "Rest screen after 3 min untouched (black)"), color = mk.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = s.raw["idle_screen"] != "0", onCheckedChange = { on -> scope.launch { app.putSetting("idle_screen", if (on) "1" else "0") } })
                }
            }

            if (group == 0) Section(t("பழம் பகுதி", "Fruit section")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("பழங்களை காட்டு (பில், Stock, விலை)", "Show fruit (bill, stock, prices)"), color = mk.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = s.showFruit, onCheckedChange = { on -> scope.launch { app.putSetting("show_fruit", if (on) "1" else "0") } })
                }
            }

            if (group == 1) Section(t("பில் போடும் முறை", "How to add items")) {
                Label(t("பில் page திறந்ததும் இது வரும். பில் page-லயும் மாத்தலாம்.", "The bill page opens with this. You can switch there too."))
                Spacer(Modifier.height(6.dp))
                val modes = listOf("voice", "code", "tiles")
                Segmented(listOf("🎤 Voice", "🔢 Code", "⭐ Tiles"), modes.indexOf(s.raw["bill_mode"] ?: "tiles").coerceAtLeast(0), { i -> scope.launch { app.putSetting("bill_mode", modes[i]) } })
            }

            if (group == 2) Section(t("Day Out report அனுப்ப", "Send Day Out report to")) {
                MkField(ownerPhone, { ownerPhone = it.filter { c -> c.isDigit() || c == '+' }.take(13) }, t("உங்க WhatsApp நம்பர்", "Your WhatsApp number"), keyboard = KeyboardType.Phone)
                Spacer(Modifier.height(8.dp))
                MkField(ownerEmail, { ownerEmail = it.trim().take(80) }, t("உங்க Email", "Your email"), keyboard = KeyboardType.Email)
                Spacer(Modifier.height(8.dp))
                PillButton(t("சேமி", "Save"), onClick = {
                    scope.launch { app.putSetting("owner_phone", ownerPhone); app.putSetting("owner_email", ownerEmail); toast(t("சேமிச்சாச்சு", "Saved")) }
                }, enabled = ownerPhone != s.raw["owner_phone"].orEmpty() || ownerEmail != s.raw["owner_email"].orEmpty(), height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
            }

            if (group == 1) Section(t("Bill printer (Bluetooth)", "Bill printer (Bluetooth)")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("பில் போட்டதும் தானா print (preview இல்லாம)", "Print right after each bill (no preview)"), color = mk.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = s.raw["auto_print"] != "0", onCheckedChange = { on -> scope.launch { app.putSetting("auto_print", if (on) "1" else "0") } })
                }
                Spacer(Modifier.height(8.dp))
                Label(t("Paper அளவு", "Paper size"))
                Spacer(Modifier.height(6.dp))
                Segmented(listOf("58 mm", "80 mm"), if (s.raw["paper"] == "80") 1 else 0, { i -> scope.launch { app.putSetting("paper", if (i == 1) "80" else "58") } })
                Spacer(Modifier.height(10.dp))
                val printerName = s.raw["printer_name"].orEmpty()
                Label(if (printerName.isBlank()) t("Printer தேர்வு பண்ணல. இப்போ phone-ஓட print screen வரும்.", "No printer chosen. The phone's print screen is used.") else t("Printer: ", "Printer: ") + printerName)
                Spacer(Modifier.height(8.dp))
                PillButton(t("Printer தேர்வு", "Choose printer"), onClick = {
                    if (com.mks.store.ui.ThermalPrinter.needsPermission(ctx)) askBt.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
                    else if (!com.mks.store.ui.ThermalPrinter.bluetoothOn(ctx)) toast(t("Bluetooth on பண்ணுங்க", "Turn on Bluetooth"))
                    else printerDialog = true
                }, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
                if (printerName.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(t("Test print", "Test print"), onClick = {
                            scope.launch {
                                try {
                                    val now = System.currentTimeMillis()
                                    val bill = com.mks.store.data.Bill(id = 0, partyId = null, subtotalPaise = 12000, roundOffPaise = 0, totalPaise = 12000, receivedPaise = 20000, changePaise = 8000, creditPaise = 0, status = "PAID", createdAt = now)
                                    val items = listOf(
                                        com.mks.store.data.BillItem(billId = 0, productId = 0, productName = "கத்திரிக்காய்", unitType = "WEIGHT", qty = 1000, entryMode = "QTY", sellRatePaise = 4000, costRatePaise = 0, amountPaise = 4000, costPaise = 0),
                                        com.mks.store.data.BillItem(billId = 0, productId = 0, productName = "ஆரோக்யா பால் ₹43", unitType = "PIECE", qty = 2, entryMode = "QTY", sellRatePaise = 4000, costRatePaise = 0, amountPaise = 8000, costPaise = 0)
                                    )
                                    val bmp = com.mks.store.ui.BillImage.render(com.mks.store.ui.shopInfo(s), bill, items, null, t.ta, null, com.mks.store.ui.ThermalPrinter.dots(s.raw["paper"]))
                                    com.mks.store.ui.ThermalPrinter.print(ctx, s.raw["printer_mac"].orEmpty(), bmp)
                                } catch (e: Exception) {
                                    toast(t("Printer கிடைக்கல. Printer on-ஆ இருக்கா பாருங்க", "Printer not reachable. Is it on?"))
                                }
                            }
                        }, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
                        PillButton(t("நீக்கு", "Remove"), onClick = {
                            scope.launch { app.putSetting("printer_mac", ""); app.putSetting("printer_name", "") }
                        }, color = mk.dangerBg, textColor = mk.dangerText, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
                    }
                }
            }

            if (group == 3) Section(t("பாதுகாப்பு", "Security")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t("PIN பூட்டு", "PIN lock"), color = mk.text, fontSize = 16.sp)
                        Label(if (hasPin) t("App திறக்க PIN கேக்கும்", "PIN asked when the app opens") else t("Off · App நேரா திறக்கும்", "Off · app opens directly"))
                    }
                    Switch(checked = hasPin, onCheckedChange = { on -> if (on) setPinDialog = true else removePinDialog = true })
                }
                if (hasPin) {
                    if (bioAvailable) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t("Fingerprint-ல திற", "Unlock with fingerprint"), color = mk.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Switch(checked = bio, onCheckedChange = { bio = it; app.secure.bioEnabled = it })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PillButton(t("PIN மாற்று", "Change PIN"), onClick = { pinDialog = true }, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
                }
            }

            if (group == 2) Section(t("தினசரி சேமிப்பு (Drive + phone folder)", "Daily save (Drive + phone folder)")) {
                val exportAt = s.raw["export_at"]?.toLongOrNull()
                val exportErr = s.raw["export_error"].orEmpty()
                Label(t("ஒவ்வொரு Day Out-க்கும் (மறந்தா இரவு 11:30-க்கு) Drive \"MKS Store\" folder-லயும் phone Documents/MKS Store folder-லயும் backup, PDF, Excel சேமிக்கும்.",
                    "After every Day Out (or 11:30 PM if missed) the backup, PDF and Excel are saved to the Drive \"MKS Store\" folder and the phone's Documents/MKS Store folder."))
                Spacer(Modifier.height(6.dp))
                val driveLinked = s.raw["drive_on"] == "1"
                val driveMail = s.raw["drive_email"].orEmpty()
                Text(
                    if (driveLinked) "✓ " + t("Drive இணைஞ்சிருக்கு", "Drive connected") + (if (driveMail.isNotBlank()) ": $driveMail" else "") else t("Drive இணைக்கல", "Drive not connected"),
                    color = if (driveLinked) mk.successText else mk.dangerText, fontSize = 15.sp
                )
                if (com.mks.store.TestMode.on(app)) {
                    Spacer(Modifier.height(6.dp))
                    com.mks.store.ui.WarnBox(t("Test mode-ல Drive-க்கும் phone folder-க்கும் எதுவும் சேமிக்காது. உண்மையான கணக்குக்கு Test mode-ஐ off பண்ணுங்க.",
                        "In test mode nothing is saved to Drive or the phone folder. Turn test mode off for real records."))
                }
                if (exportAt != null) Label(t("கடைசி சேமிப்பு: ", "Last save: ") + Fmt.dateTime(exportAt) + if (exportErr.isNotBlank()) "" else " ✓")
                if (exportErr.isNotBlank()) Text("⚠ $exportErr", color = mk.dangerText, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                if (!driveLinked) PillButton(t("Google-ல sign in பண்ணி Drive இணை", "Sign in with Google for Drive"),
                    onClick = { driveForRestore = false; connectDrive() }, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(t("Account மாத்து", "Change account"), enabled = !busy, onClick = { switchAfterUnlink = true; unlinkAsk = true },
                        height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
                    PillButton(t("Drive பிரி (Unlink)", "Unlink Drive"), enabled = !busy, onClick = { switchAfterUnlink = false; unlinkAsk = true },
                        color = mk.dangerBg, textColor = mk.dangerText, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(t("இப்போ சேமி", "Save now"), enabled = !busy, onClick = {
                        if (com.mks.store.TestMode.on(app)) {
                            toast(t("Test mode-ல சேமிக்காது. Test mode-ஐ off பண்ணுங்க.", "Not saved in test mode. Turn test mode off."))
                            return@PillButton
                        }
                        busy = true
                        scope.launch {
                            val err = com.mks.store.security.DailyExport.run(app, com.mks.store.domain.Days.today().first, t.ta, force = true)
                            busy = false
                            toast(if (err == null) t("சேமிச்சாச்சு ✓", "Saved ✓") else t("சேமிப்பு பிரச்சனை: ", "Save problem: ") + err)
                        }
                    }, color = mk.primaryBg, textColor = mk.primary, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
                    PillButton(t("Drive-ல இருந்து எடு", "Restore from Drive"), onClick = { driveForRestore = true; connectDrive() },
                        color = mk.dangerBg, textColor = mk.dangerText, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
                }
            }

            if (group == 2) Section(t("Backup (Google Drive)", "Backup (Google Drive)")) {
                Label(
                    when {
                        lastBackup != null -> t("கடைசி backup: ", "Last backup: ") + Fmt.dateTime(lastBackup)
                        else -> t("இன்னும் backup பண்ணல", "No backup yet")
                    }
                )
                if (backupError != null) Text(t("கடைசி auto backup ஆகல: ", "Last auto backup failed: ") + backupError, color = mk.dangerText, fontSize = 14.sp)
                Label(t(
                    "\"Backup இடம் தேர்வு\" தட்டி Google Drive-ஐ தேர்ந்தெடுங்க. அப்புறம் தினமும் app திறக்கும்போது தானா backup ஆகும். Backup password-ஆல பூட்டப்பட்டிருக்கும்.",
                    "Tap \"Choose backup place\" and pick Google Drive. After that it backs up automatically once a day when the app opens. The file is locked with your backup password."
                ))
                Spacer(Modifier.height(8.dp))
                PillButton(
                    if (hasPwd) t("Backup password மாற்று", "Change backup password") else t("Backup password வை", "Set backup password"),
                    onClick = { pwdDialog = true }, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                PillButton(
                    t("Backup இடம் தேர்வு", "Choose backup place"),
                    onClick = {
                        if (!hasPwd) pwdDialog = true
                        else createDoc.launch("MKS_Store_backup_" + SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(Date()) + ".mksb")
                    },
                    icon = Icons.Filled.Backup, height = 52.dp, fontSize = 15, modifier = Modifier.fillMaxWidth()
                )
                if (backupUri != null) {
                    Spacer(Modifier.height(8.dp))
                    PillButton(t("இப்போ backup பண்ணு", "Back up now"), onClick = { runBackup(Uri.parse(backupUri)) }, enabled = !busy,
                        color = mk.primaryBg, textColor = mk.primary, height = 52.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(8.dp))
                PillButton(
                    t("Backup-ல இருந்து எடு", "Restore from backup"),
                    onClick = { openDoc.launch(arrayOf("*/*")) },
                    icon = Icons.Filled.Restore, color = mk.dangerBg, textColor = mk.dangerText, height = 52.dp, fontSize = 15, modifier = Modifier.fillMaxWidth()
                )
                if (busy) {
                    Spacer(Modifier.height(8.dp))
                    CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                }
            }

            if (group == 2) Section(t("இன்னொரு phone", "Another phone")) {
                Label(t(
                    "வெளியே போகும்போது இன்னொருத்தர் phone-ல கடையை நடத்த: அந்த phone-ல app போட்டு, இங்க \"Data கொடு\", அங்க \"Data வாங்கு\". Internet வேண்டாம், ஒரே Wi-Fi / Hotspot போதும்.",
                    "To run the shop from someone else's phone: install the app there, tap \"Give data\" here and \"Take data\" there. No internet needed, just the same Wi-Fi / hotspot."
                ))
                Spacer(Modifier.height(8.dp))
                PillButton(t("App link அனுப்பு", "Send app link"), onClick = { com.mks.store.ui.shareAppLink(ctx, t) }, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                PillButton(t("📤 Data கொடு", "📤 Give data"), onClick = { giveDialog = true }, height = 52.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                PillButton(t("📥 Data வாங்கு", "📥 Take data"), onClick = { takeData() }, color = mk.primaryBg, textColor = mk.primary, height = 52.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
            }

            if (group == 3) Section("🧪 Test mode") {
                val testing = com.mks.store.TestMode.on(ctx)
                Label(t("Test mode-ல தனி practice data. விலை, stock தானா வரும். உண்மையான கணக்கு, backup, notification எதையும் தொடாது.",
                    "Test mode uses separate practice data with prices and stock filled in. Real accounts, backup and reminders are untouched."))
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (testing) t("இப்போ Test mode-ல இருக்கு", "Test mode is on") else t("Test mode on பண்ணு", "Turn on test mode"), color = mk.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = testing, onCheckedChange = { askTest = true })
                }
                if (!testing && ctx.getDatabasePath(com.mks.store.data.AppDatabase.TEST_NAME).exists()) {
                    Spacer(Modifier.height(8.dp))
                    PillButton(t("Test data அழி", "Delete test data"), onClick = {
                        ctx.deleteDatabase(com.mks.store.data.AppDatabase.TEST_NAME)
                        android.widget.Toast.makeText(ctx, t("Test data அழிஞ்சது", "Test data deleted"), android.widget.Toast.LENGTH_SHORT).show()
                        group = -1; group = 3
                    }, color = mk.dangerBg, textColor = mk.dangerText, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth())
                }
            }

            if (group == 3) Section(t("App update", "App update")) {
                val build = remember { runCatching { com.mks.store.security.Updater.currentBuild(ctx) }.getOrDefault(0) }
                Label(t("இப்போ இருக்கிறது: build $build", "Installed: build $build"))
                Spacer(Modifier.height(8.dp))
                if (com.mks.store.ui.UpdateState.available != null) {
                    com.mks.store.ui.UpdateCard()
                } else {
                    var checking by remember { mutableStateOf(false) }
                    PillButton(
                        if (checking) t("பார்க்குது…", "Checking…") else t("புது version இருக்கான்னு பார்", "Check for update"),
                        enabled = !checking, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            checking = true
                            scope.launch {
                                val u = com.mks.store.security.Updater.check(ctx)
                                com.mks.store.ui.UpdateState.available = u
                                checking = false
                                if (u == null) toast(t("இதுதான் புது version", "You have the latest version"))
                            }
                        }
                    )
                }
            }

            Label(t("MKS Store · Data உங்க phone-ல மட்டும் · Internet update பார்க்க மட்டும்", "MKS Store · Data stays on your phone · Internet only to check updates"), Modifier.padding(bottom = 16.dp))
        }
    }

    if (giveDialog) com.mks.store.ui.HandoverSendDialog(app) { giveDialog = false }
    restoreToken?.let { tok -> DriveRestoreDialog(app, tok) { restoreToken = null } }
    if (unlinkAsk) MkDialog({ unlinkAsk = false }) {
        DialogTitle(if (switchAfterUnlink) t("வேற Gmail-க்கு மாத்தவா?", "Switch to another Gmail?") else t("Drive-ஐ பிரிக்கவா?", "Unlink Drive?"))
        Text(t("Drive-ல ஏற்கனவே சேமிச்ச files அப்படியே இருக்கும். இனி இந்த Gmail-க்கு சேமிக்காது. Phone folder-ல சேமிப்பு தொடரும்.",
            "Files already in Drive stay there. Nothing more is saved to this Gmail. Saving to the phone folder goes on."), color = mk.text, fontSize = 15.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(t("வேண்டாம்", "Cancel"), onClick = { unlinkAsk = false }, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
            PillButton(if (switchAfterUnlink) t("மாத்து", "Switch") else t("பிரி", "Unlink"), onClick = {
                unlinkAsk = false; busy = true
                scope.launch {
                    com.mks.store.security.Drive.unlink(app)
                    app.putSetting("drive_on", ""); app.putSetting("drive_email", ""); app.putSetting("drive_pending", "")
                    busy = false
                    if (switchAfterUnlink) { driveForRestore = false; connectDrive() }
                    else toast(t("Drive பிரிச்சாச்சு", "Drive unlinked"))
                }
            }, color = mk.dangerBg, textColor = mk.dangerText, height = 48.dp, fontSize = 15, modifier = Modifier.weight(1f))
        }
    }
    if (printerDialog) {
        val devices = remember { com.mks.store.ui.ThermalPrinter.paired(ctx) }
        MkDialog({ printerDialog = false }) {
            DialogTitle(t("Printer தேர்வு", "Choose printer"))
            if (devices.isEmpty()) {
                Text(
                    t("Pair ஆன printer இல்ல. Phone Settings → Bluetooth-ல printer-ஐ pair பண்ணிட்டு (PIN பொதுவா 0000 / 1234) மறுபடி வாங்க.",
                        "No paired printer. Pair it in phone Settings → Bluetooth (PIN is usually 0000 / 1234), then come back."),
                    color = mk.text, fontSize = 15.sp
                )
            } else {
                for (d in devices) {
                    PillButton(d.name, onClick = {
                        scope.launch { app.putSetting("printer_mac", d.address); app.putSetting("printer_name", d.name) }
                        printerDialog = false
                    }, color = mk.card2, textColor = mk.text, height = 48.dp, fontSize = 15, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                }
            }
        }
    }
    if (setPinDialog) {
        SetPinDialog(app, onDone = { setPinDialog = false; hasPin = true; toast(t("PIN வச்சாச்சு", "PIN set")) }, onDismiss = { setPinDialog = false })
    }
    if (removePinDialog) {
        RemovePinDialog(app, onDone = { removePinDialog = false; hasPin = false; bio = false; toast(t("PIN எடுத்தாச்சு", "PIN removed")) }, onDismiss = { removePinDialog = false })
    }
    if (pinDialog) {
        ChangePinDialog(app, onDone = { pinDialog = false; toast(t("PIN மாத்தியாச்சு", "PIN changed")) }, onDismiss = { pinDialog = false })
    }
    if (pwdDialog) {
        BackupPasswordDialog(onDismiss = { pwdDialog = false }) { pwd ->
            app.secure.setBackupPassword(pwd)
            hasPwd = true
            pwdDialog = false
            toast(t("Password வச்சாச்சு. இதை எங்காவது எழுதி வையுங்க!", "Password set. Write it down somewhere safe!"))
        }
    }
    restoreUri?.let { uri ->
        RestoreDialog(onDismiss = { restoreUri = null }) { pwd, setError ->
            busy = true
            scope.launch {
                try {
                    Backup.restore(app, uri, pwd)
                    withContext(Dispatchers.Main) { Backup.restartApp(ctx) }
                } catch (e: WrongPasswordException) {
                    setError(t("தவறான password", "Wrong password")); busy = false
                } catch (e: Exception) {
                    setError(t("இது சரியான backup file இல்ல", "This is not a valid backup file")); busy = false
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val mk = LocalMk.current
    MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Text(title, color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 10.dp))
        content()
    }
}

@Composable
private fun SetPinDialog(app: MksApp, onDone: () -> Unit, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var new1 by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    MkDialog(onDismiss) {
        DialogTitle(t("PIN வை", "Set PIN"))
        MkField(new1, { new1 = it.filter(Char::isDigit).take(4) }, t("புது PIN (4 இலக்கம்)", "New PIN (4 digits)"), keyboard = KeyboardType.NumberPassword)
        Spacer(Modifier.height(8.dp))
        MkField(new2, { new2 = it.filter(Char::isDigit).take(4) }, t("புது PIN மறுபடி", "New PIN again"), keyboard = KeyboardType.NumberPassword)
        if (error.isNotEmpty()) Text(error, color = mk.dangerText, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(14.dp))
        PillButton(t("வை", "Set"), enabled = new1.length == 4 && new2.length == 4, modifier = Modifier.fillMaxWidth(), onClick = {
            if (new1 != new2) { error = t("PIN பொருந்தல", "PINs don't match"); return@PillButton }
            scope.launch {
                withContext(Dispatchers.Default) { app.secure.setPin(new1) }
                onDone()
            }
        })
    }
}

@Composable
private fun RemovePinDialog(app: MksApp, onDone: () -> Unit, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    MkDialog(onDismiss) {
        DialogTitle(t("PIN எடுக்கவா?", "Remove PIN?"))
        Label(t("இப்போ இருக்கிற PIN போடுங்க", "Enter the current PIN"))
        Spacer(Modifier.height(8.dp))
        MkField(old, { old = it.filter(Char::isDigit).take(4) }, "PIN", keyboard = KeyboardType.NumberPassword)
        if (error.isNotEmpty()) Text(error, color = mk.dangerText, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(14.dp))
        PillButton(t("PIN எடு", "Remove PIN"), enabled = old.length == 4, color = mk.dangerBg, textColor = mk.dangerText, modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                val ok = withContext(Dispatchers.Default) { app.secure.checkPin(old) }
                if (!ok) { error = t("PIN தவறு", "Wrong PIN"); return@launch }
                app.secure.clearPin()
                onDone()
            }
        })
    }
}

@Composable
private fun ChangePinDialog(app: MksApp, onDone: () -> Unit, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf("") }
    var new1 by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    MkDialog(onDismiss) {
        DialogTitle(t("PIN மாற்று", "Change PIN"))
        MkField(old, { old = it.filter(Char::isDigit).take(4) }, t("பழைய PIN", "Old PIN"), keyboard = KeyboardType.NumberPassword)
        Spacer(Modifier.height(8.dp))
        MkField(new1, { new1 = it.filter(Char::isDigit).take(4) }, t("புது PIN (4 இலக்கம்)", "New PIN (4 digits)"), keyboard = KeyboardType.NumberPassword)
        Spacer(Modifier.height(8.dp))
        MkField(new2, { new2 = it.filter(Char::isDigit).take(4) }, t("புது PIN மறுபடி", "New PIN again"), keyboard = KeyboardType.NumberPassword)
        if (error.isNotEmpty()) Text(error, color = mk.dangerText, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(14.dp))
        PillButton(t("மாற்று", "Change"), enabled = old.length == 4 && new1.length == 4 && new2.length == 4, modifier = Modifier.fillMaxWidth(), onClick = {
            if (new1 != new2) { error = t("புது PIN பொருந்தல", "New PINs don't match"); return@PillButton }
            scope.launch {
                val ok = withContext(Dispatchers.Default) { app.secure.checkPin(old) }
                if (!ok) { error = t("பழைய PIN தவறு", "Old PIN is wrong"); return@launch }
                withContext(Dispatchers.Default) { app.secure.setPin(new1) }
                onDone()
            }
        })
    }
}

@Composable
private fun BackupPasswordDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    val ok = p1.length >= 6 && p1 == p2
    MkDialog(onDismiss) {
        DialogTitle(t("Backup password", "Backup password"))
        Label(t("குறைஞ்சது 6 எழுத்து. Phone தொலைஞ்சா புது phone-ல backup எடுக்க இது வேணும்.", "At least 6 characters. You need it to restore on a new phone."))
        Spacer(Modifier.height(10.dp))
        MkField(p1, { p1 = it }, t("Password", "Password"), keyboard = KeyboardType.Password)
        Spacer(Modifier.height(8.dp))
        MkField(p2, { p2 = it }, t("மறுபடி", "Again"), keyboard = KeyboardType.Password)
        if (p2.isNotEmpty() && p1 != p2) Text(t("பொருந்தல", "Doesn't match"), color = mk.dangerText, fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        PillButton(t("சேமி", "Save"), onClick = { if (ok) onSave(p1) }, enabled = ok, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun RestoreDialog(onDismiss: () -> Unit, onRestore: (String, (String) -> Unit) -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    var pwd by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    MkDialog(onDismiss) {
        DialogTitle(t("Backup-ல இருந்து எடு", "Restore backup"))
        Text(t("இப்போ இருக்கிற எல்லா data-வும் backup data-வால மாறிடும்.", "All current data will be replaced by the backup."), color = mk.dangerText, fontSize = 15.sp)
        Spacer(Modifier.height(10.dp))
        MkField(pwd, { pwd = it; error = "" }, t("Backup password", "Backup password"), keyboard = KeyboardType.Password)
        if (error.isNotEmpty()) Text(error, color = mk.dangerText, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(14.dp))
        PillButton(t("எடு", "Restore"), onClick = { onRestore(pwd) { error = it } }, enabled = pwd.isNotEmpty(), color = mk.danger, modifier = Modifier.fillMaxWidth())
    }
}

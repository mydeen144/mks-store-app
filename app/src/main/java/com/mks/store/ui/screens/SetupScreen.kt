package com.mks.store.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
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
import com.mks.store.security.Backup
import com.mks.store.security.Drive
import com.mks.store.ui.AppSettings
import com.mks.store.ui.DialogTitle
import com.mks.store.ui.Label
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.MkCard
import com.mks.store.ui.MkDialog
import com.mks.store.ui.MkField
import com.mks.store.ui.Nav
import com.mks.store.ui.PillButton
import com.mks.store.ui.Screen
import kotlinx.coroutines.launch

/**
 * Connects Google Drive: asks Google, shows Google's own permission window when needed.
 * [onDone] gets the access token, or null when it did not work (with a reason).
 */
@Composable
fun rememberDriveConnect(onDone: (token: String?, reason: String?) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val token = if (res.resultCode == Activity.RESULT_OK) (ctx as? Activity)?.let { Drive.tokenFromResult(it, res.data) } else null
        onDone(token, if (token == null) "cancelled" else null)
    }
    return {
        scope.launch {
            when (val a = Drive.authorize(ctx)) {
                is Drive.Auth.Token -> onDone(a.value, null)
                is Drive.Auth.NeedsUser -> launcher.launch(IntentSenderRequest.Builder(a.sender).build())
                is Drive.Auth.Failed -> onDone(null, a.reason)
            }
        }
    }
}

/** Restore from the Drive folder: pick a day's backup, give the backup password. */
@Composable
fun DriveRestoreDialog(app: MksApp, token: String, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Drive.Remote>?>(null) }
    var chosen by remember { mutableStateOf<Drive.Remote?>(null) }
    var pwd by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(token) {
        list = try { Drive.listBackups(app, token) } catch (e: Exception) { error = e.message ?: "Drive"; emptyList() }
    }
    MkDialog(onDismiss) {
        DialogTitle(t("Drive-ல இருந்து எடு", "Restore from Drive"))
        val l = list
        when {
            l == null || busy -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            chosen == null -> {
                if (l.isEmpty()) Label(t("Drive-ல MKS Store backup இல்ல", "No MKS Store backup in Drive"))
                for (r in l.take(10)) {
                    PillButton(r.name.removePrefix("MKS_backup_").removeSuffix(".mksb"), onClick = { chosen = r },
                        color = mk.card2, textColor = mk.text, height = 46.dp, fontSize = 15, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
                }
            }
            else -> {
                Label(t("Backup password போடுங்க", "Enter the backup password"))
                Spacer(Modifier.height(6.dp))
                MkField(pwd, { pwd = it; error = "" }, "Password", keyboard = KeyboardType.Password)
                Spacer(Modifier.height(10.dp))
                PillButton(t("எடு", "Restore"), enabled = pwd.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = {
                    val c = chosen ?: return@PillButton
                    busy = true
                    scope.launch {
                        try {
                            val plain = Backup.decrypt(Drive.download(token, c.id), pwd)
                            if (!Backup.looksLikeDatabase(plain)) throw IllegalArgumentException()
                            app.secure.setBackupPassword(pwd)
                            com.mks.store.security.Handover.markReceived(app)
                            Backup.replaceDatabase(app, plain)
                            Backup.restartApp(ctx)
                        } catch (e: com.mks.store.security.WrongPasswordException) {
                            busy = false; error = t("தவறான password", "Wrong password")
                        } catch (e: Exception) {
                            busy = false; error = t("எடுக்க முடியல", "Could not restore")
                        }
                    }
                })
            }
        }
        if (error.isNotEmpty()) Text(error, color = mk.dangerText, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** First start: old data? backup password, Google Drive. Can be skipped and done later in Settings. */
@Composable
fun SetupScreen(app: MksApp, s: AppSettings, nav: Nav) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf(0) }
    var pwd1 by remember { mutableStateOf("") }
    var pwd2 by remember { mutableStateOf("") }
    var driveOk by remember { mutableStateOf(s.raw["drive_on"] == "1") }
    var driveMsg by remember { mutableStateOf("") }
    var restoreToken by remember { mutableStateOf<String?>(null) }
    var wantRestore by remember { mutableStateOf(false) }
    /** the owner chose to keep data on the phone only */
    var localOnly by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    val hasPwd = remember { app.secure.backupPassword() != null }

    // Google's own account window opens; after sign-in, look for an old backup in Drive
    val connect = rememberDriveConnect { token, reason ->
        checking = false
        if (token != null) {
            driveOk = true
            scope.launch {
                app.putSettingSafe("drive_on", "1")
                app.putSettingSafe("drive_email", com.mks.store.security.Drive.email(token).orEmpty())
                val old = runCatching { com.mks.store.security.Drive.listBackups(app, token) }.getOrDefault(emptyList())
                if (old.isNotEmpty()) restoreToken = token
                step = 1
            }
        } else driveMsg = t("Drive இணைக்க முடியல: ", "Could not connect Drive: ") + (reason ?: "")
    }
    fun finish() {
        scope.launch {
            app.putSettingSafe("setup_done", "1")
            val today = com.mks.store.domain.Days.today().first
            nav.resetTo(if (app.db.dao().dayClose(today) == null) listOf(Screen.DayIn) else listOf(Screen.Home))
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        com.mks.store.ui.Awning(200.dp, Modifier.align(Alignment.CenterHorizontally).padding(top = 20.dp))
        Text("MKS Store", color = mk.text, fontSize = 30.sp, fontWeight = FontWeight.Black, modifier = Modifier.align(Alignment.CenterHorizontally))
        when (step) {
            0 -> {
                Text(t("வணக்கம்! கடை கணக்கு எங்கே சேமிக்கணும்?", "Welcome! Where should the shop's records be kept?"), color = mk.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), padding = 18.dp, onClick = { wantRestore = false; driveMsg = ""; checking = true; connect() }) {
                    Text("☁️ " + t("Google Drive-லயும்", "Google Drive too"), color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Label(t("உங்க Gmail-ல login பண்ணுங்க. தினமும் உங்க Drive-ல தானா சேமிக்கும். Phone தொலைஞ்சாலும் கணக்கு போகாது. பழைய backup இருந்தா எடுக்கலாம்.",
                        "Sign in with your Gmail. Saves to your Drive every day; nothing is lost even if the phone is. Old backups can be restored."))
                    Spacer(Modifier.height(4.dp))
                    Text(t("பரிந்துரை ✓", "Recommended ✓"), color = mk.successText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), padding = 18.dp, onClick = { localOnly = true; step = 1 }) {
                    Text("📱 " + t("Phone-ல மட்டும்", "Phone only"), color = mk.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Label(t("Internet, Gmail வேண்டாம். Phone-ல ஒரு folder-ல மட்டும் சேமிக்கும். Phone போனா கணக்கும் போயிடும். பிறகு Settings-ல Drive இணைக்கலாம்.",
                        "No internet or Gmail needed. Saved to a folder on this phone only; if the phone is lost, so are the records. Drive can be added later in Settings."))
                }
                if (checking) Label(t("Google கணக்கு window திறக்குது…", "Opening the Google account window…"))
                if (driveMsg.isNotEmpty()) {
                    Text(driveMsg, color = mk.dangerText, fontSize = 14.sp)
                    Label(t("இப்போதைக்கு \"Phone-ல மட்டும்\" தேர்ந்தெடுத்து, பிறகு Settings-ல Drive இணைக்கலாம்.", "You can pick \"Phone only\" now and connect Drive later in Settings."))
                }
                Label(t("Phone folder-ல இருக்கிற backup file-ல இருந்து எடுக்க: Settings → Backup-ல இருந்து எடு.", "To restore from a backup file on the phone: Settings → Restore from backup."))
            }
            1 -> {
                MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), padding = 18.dp) {
                    Text(t("1. Backup password", "1. Backup password"), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Label(t("Backup இந்த password-ஆல பூட்டப்படும். இதை எங்காவது எழுதி வையுங்க. மறந்தா backup திறக்க முடியாது.", "Backups are locked with this password. Write it down. Without it a backup can't be opened."))
                    Spacer(Modifier.height(8.dp))
                    if (hasPwd) Text("✓ " + t("ஏற்கனவே வச்சிருக்கீங்க", "Already set"), color = mk.successText, fontSize = 15.sp)
                    else {
                        MkField(pwd1, { pwd1 = it }, "Password", keyboard = KeyboardType.Password)
                        Spacer(Modifier.height(6.dp))
                        MkField(pwd2, { pwd2 = it }, t("மறுபடி", "Again"), keyboard = KeyboardType.Password)
                    }
                }
                if (!localOnly) MkCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), padding = 18.dp) {
                    Text(t("2. Google Drive", "2. Google Drive"), color = mk.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Label(t("ஒவ்வொரு நாளும் Drive-ல \"MKS Store\" folder-ல தானா சேமிக்கும். App இந்த folder-ஐ மட்டும் தான் பார்க்கும்.", "Every day it saves to an \"MKS Store\" folder in your Drive. The app only sees that folder."))
                    Spacer(Modifier.height(8.dp))
                    if (driveOk) Text("✓ " + t("Drive இணைஞ்சது", "Drive connected"), color = mk.successText, fontSize = 15.sp)
                    else PillButton(t("Google-ல sign in பண்ணி இணை", "Sign in with Google"), onClick = { wantRestore = false; driveMsg = ""; connect() }, modifier = Modifier.fillMaxWidth(), height = 52.dp, fontSize = 15)
                    if (driveMsg.isNotEmpty()) Text(driveMsg, color = mk.dangerText, fontSize = 13.sp)
                }
                val pwdOk = hasPwd || (pwd1.length >= 4 && pwd1 == pwd2)
                if (!hasPwd && pwd1.isNotEmpty() && pwd1 != pwd2) Text(t("Password பொருந்தல", "Passwords don't match"), color = mk.dangerText, fontSize = 14.sp)
                PillButton(t("முடிஞ்சது", "Done"), icon = Icons.Filled.Check, enabled = pwdOk, modifier = Modifier.fillMaxWidth(), height = 60.dp, onClick = {
                    if (!hasPwd) app.secure.setBackupPassword(pwd1)
                    finish()
                })
                PillButton(t("பிறகு", "Later"), onClick = { finish() }, color = mk.card2, textColor = mk.text, modifier = Modifier.fillMaxWidth(), height = 48.dp, fontSize = 15)
            }
        }
    }
    restoreToken?.let { tok -> DriveRestoreDialog(app, tok) { restoreToken = null } }
}

/** Saves a setting without needing an extra import elsewhere. */
suspend fun MksApp.putSettingSafe(k: String, v: String) = repo.put(k, v)

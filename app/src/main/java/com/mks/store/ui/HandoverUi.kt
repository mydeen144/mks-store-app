package com.mks.store.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.mks.store.MksApp
import com.mks.store.security.Backup
import com.mks.store.security.Handover
import kotlinx.coroutines.launch

const val APP_LINK = "https://github.com/mydeen144/mks-store-app/releases/latest"

/** Sends the download link (WhatsApp etc.) so the app can be put on another phone. */
fun shareAppLink(ctx: Context, t: Tx) {
    val text = t(
        "MKS Store app இந்த link-ல download பண்ணுங்க:\n$APP_LINK\n(\"MKS-Store.apk\" தட்டி install பண்ணுங்க)",
        "Download the MKS Store app here:\n$APP_LINK\n(tap \"MKS-Store.apk\" and install)"
    )
    try {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
    } catch (e: Exception) { }
}

/** Giving phone: shows the QR and waits for the other phone. */
@Composable
fun HandoverSendDialog(app: MksApp, onDismiss: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    // 0 = no Wi-Fi, 1 = waiting, 2 = done, 3 = failed / timed out
    var state by remember { mutableStateOf(1) }
    var offer by remember { mutableStateOf<Handover.Offer?>(null) }
    var attempt by remember { mutableStateOf(0) }
    val sender = remember(attempt) { Handover.Sender(app) }

    LaunchedEffect(attempt) {
        state = 1
        val o = try { sender.open() } catch (e: Exception) { null }
        offer = o
        if (o == null) { state = 0; return@LaunchedEffect }
        val ok = sender.serve(o)
        if (ok) {
            app.repo.put("handed_over", System.currentTimeMillis().toString())
            state = 2
        } else state = 3
    }
    DisposableEffect(attempt) { onDispose { sender.close() } }

    MkDialog(onDismiss) {
        DialogTitle(t("Data இன்னொரு phone-க்கு கொடு", "Give data to another phone"))
        when (state) {
            0 -> {
                Text(
                    t("இந்த phone Wi-Fi-ல இல்ல. ஒரு phone-ல Hotspot on பண்ணி, இன்னொரு phone-ஐ அதுல connect பண்ணுங்க. அப்புறம் மறுபடி தட்டுங்க.",
                        "This phone is not on Wi-Fi. Turn on Hotspot on one phone and connect the other phone to it, then try again."),
                    color = mk.text, fontSize = 15.sp
                )
                Spacer(Modifier.height(12.dp))
                PillButton(t("மறுபடி", "Try again"), onClick = { attempt++ }, modifier = Modifier.fillMaxWidth())
            }
            1 -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                offer?.let { QrCode(Handover.offerText(it), 230.dp) }
                Spacer(Modifier.height(10.dp))
                Text(
                    t("அந்த phone-ல: Settings → \"Data வாங்கு\" தட்டி இந்த QR-ஐ scan பண்ணுங்க",
                        "On the other phone: Settings → \"Take data\" and scan this QR"),
                    color = mk.text, fontSize = 15.sp, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(t("இரண்டு phone-உம் ஒரே Wi-Fi / Hotspot-ல இருக்கணும்", "Both phones must be on the same Wi-Fi / hotspot"), color = mk.sub, fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                CircularProgressIndicator()
                Spacer(Modifier.height(10.dp))
                ChipBtn(t("அந்த phone-ல app இல்லையா? Link அனுப்பு", "No app there? Send the link")) { shareAppLink(ctx, t) }
            }
            2 -> {
                Text("✓ " + t("கொடுத்தாச்சு!", "Done!"), color = mk.successText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    t("இனி அந்த phone-ல பில் போடுங்க. இந்த phone-ல பில் போட்டா அந்த phone-ல வராது. திரும்ப வாங்கும்போது இதே மாதிரி அந்த phone-ல \"கொடு\", இங்க \"வாங்கு\".",
                        "Use the other phone for bills now. Bills made here will not show there. To take it back, do \"Give\" there and \"Take\" here."),
                    color = mk.text, fontSize = 15.sp
                )
                Spacer(Modifier.height(12.dp))
                PillButton(t("சரி", "OK"), onClick = onDismiss, modifier = Modifier.fillMaxWidth())
            }
            else -> {
                Text(t("அனுப்ப முடியல. இரண்டு phone-உம் ஒரே Wi-Fi-ல இருக்கான்னு பார்த்து மறுபடி தட்டுங்க.", "Could not send. Check both phones are on the same Wi-Fi and try again."), color = mk.dangerText, fontSize = 15.sp)
                Spacer(Modifier.height(12.dp))
                PillButton(t("மறுபடி", "Try again"), onClick = { attempt++ }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * Taking phone: confirm, scan the QR (Google's scanner, the app gets no camera access),
 * download, replace the data, restart.
 */
@Composable
fun rememberHandoverReceive(app: MksApp): () -> Unit {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun scan() {
        val opts = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan()
            .addOnSuccessListener { code ->
                val offer = Handover.parse(code.rawValue)
                if (offer == null) { error = t("இது MKS Store QR இல்ல", "This is not an MKS Store QR"); return@addOnSuccessListener }
                busy = true; error = ""
                scope.launch {
                    try {
                        val data = Handover.receive(offer)
                        Handover.markReceived(app)
                        Backup.replaceDatabase(app, data)
                        Backup.restartApp(ctx)
                    } catch (e: Exception) {
                        busy = false
                        error = t("வாங்க முடியல. ஒரே Wi-Fi-ல இருக்கான்னு பார்த்து மறுபடி scan பண்ணுங்க.", "Could not receive. Check the same Wi-Fi and scan again.")
                    }
                }
            }
            .addOnFailureListener {
                error = t("Scanner திறக்கல. Internet on பண்ணி ஒரு தடவை முயற்சி பண்ணுங்க (முதல் தடவை மட்டும்).", "Scanner did not open. Turn on internet once and try again (first time only).")
            }
    }

    if (confirm) {
        MkDialog({ if (!busy) { confirm = false; error = "" } }) {
            DialogTitle(t("Data வாங்கு", "Take data"))
            if (busy) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(10.dp))
                    Text(t("வாங்குது… phone-ஐ பக்கத்துல வையுங்க", "Receiving… keep the phones close"), color = mk.text, fontSize = 15.sp)
                }
            } else {
                Text(
                    t("இந்த phone-ல இப்போ இருக்கிற data எல்லாம் போயிடும், அந்த phone-ல இருக்கிறது வரும். அந்த phone-ல \"Data கொடு\" தட்டி QR காட்டுங்க.",
                        "Everything on this phone is replaced with the other phone's data. On the other phone tap \"Give data\" to show the QR."),
                    color = mk.text, fontSize = 15.sp
                )
                if (error.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = mk.dangerText, fontSize = 14.sp)
                }
                Spacer(Modifier.height(14.dp))
                PillButton(t("QR scan பண்ணு", "Scan QR"), onClick = { scan() }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    return { confirm = true; error = "" }
}

package com.mks.store.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Prints a bill straight to the Bluetooth printer (no preview) and shows the paper
 * rising out of a printer on screen while it prints.
 */
object PrintShow {
    var bmp by mutableStateOf<Bitmap?>(null)
    /** 0 printing, 1 done, 2 failed */
    var state by mutableStateOf(0)
    var billId = 0L
    private var retry: (() -> Unit)? = null
    private var share: (() -> Unit)? = null

    fun canPrintDirect(ctx: Context, s: AppSettings): Boolean =
        s.raw["printer_mac"].orEmpty().isNotBlank() && !ThermalPrinter.needsPermission(ctx)

    /** Render, show the paper, send to the printer. */
    fun printBill(ctx: Context, app: MksApp, s: AppSettings, id: Long, ta: Boolean) {
        val printer = s.raw["printer_mac"].orEmpty()
        if (printer.isBlank()) return
        app.appScope.launch {
            val r = makeBillPicture(app, s, id, ta, ThermalPrinter.dots(s.raw["paper"])) ?: return@launch
            billId = id
            retry = { printBill(ctx, app, s, id, ta) }
            share = {
                app.appScope.launch {
                    runCatching {
                        val w = makeBillPicture(app, s, id, ta) ?: return@runCatching
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            BillImage.share(ctx, w.first, id, w.second?.phone, s.shopName + " · " + (if (ta) "பில் #" else "Bill #") + id)
                        }
                    }
                }
            }
            state = 0
            bmp = r.first
            val started = System.currentTimeMillis()
            val ok = runCatching { ThermalPrinter.print(ctx, printer, r.first) }.isSuccess
            // let the paper finish rising before saying done
            val wait = PAPER_MS - (System.currentTimeMillis() - started)
            if (wait > 0) delay(wait)
            state = if (ok) 1 else 2
            if (ok) { delay(1400); if (billId == id && state == 1) bmp = null }
        }
    }

    /** No printer connected: play the paper animation only, then offer A4 print / WhatsApp. */
    fun preview(ctx: Context, app: MksApp, s: AppSettings, id: Long, ta: Boolean) {
        app.appScope.launch {
            val r = makeBillPicture(app, s, id, ta, ThermalPrinter.dots(s.raw["paper"])) ?: return@launch
            billId = id
            share = {
                app.appScope.launch {
                    runCatching {
                        val w = makeBillPicture(app, s, id, ta) ?: return@runCatching
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            BillImage.share(ctx, w.first, id, w.second?.phone, s.shopName + " · " + (if (ta) "பில் #" else "Bill #") + id)
                        }
                    }
                }
            }
            systemPrint = {
                app.appScope.launch {
                    runCatching {
                        val w = makeBillPicture(app, s, id, ta) ?: return@runCatching
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { BillImage.print(ctx, BillImage.toMono(w.first), id) }
                    }
                }
            }
            state = 0
            bmp = r.first
            delay(PAPER_MS)
            if (billId == id) state = 3
        }
    }
    private var systemPrint: (() -> Unit)? = null
    fun printA4() { systemPrint?.invoke(); bmp = null }

    fun close() { bmp = null }
    fun again() { retry?.invoke() }
    fun send() { share?.invoke(); bmp = null }

    const val PAPER_MS = 2400L
}

@Composable
fun PrintOverlay() {
    val b = PrintShow.bmp ?: return
    val mk = LocalMk.current
    val t = LocalTx.current
    val rise = remember(b) { Animatable(0f) }
    LaunchedEffect(b) { rise.animateTo(1f, tween(PrintShow.PAPER_MS.toInt(), easing = LinearEasing)) }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { if (PrintShow.state != 0) PrintShow.close() },
        contentAlignment = Alignment.BottomCenter
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(bottom = 150.dp), contentAlignment = Alignment.BottomCenter) {
            val paperW = 240.dp
            val fullH = paperW * (b.height.toFloat() / b.width)
            val shownH = minOf(fullH, maxHeight - 24.dp) * rise.value
            // the paper: anchored at the printer slot; it grows upward, so the top of the bill comes out first
            Image(
                b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter,
                modifier = Modifier.width(paperW).height(shownH).background(Color.White)
            )
        }
        // the printer
        Column(Modifier.padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.width(290.dp).height(16.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF111111)))
            Box(
                Modifier.width(300.dp).height(84.dp).clip(RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp, topStart = 6.dp, topEnd = 6.dp))
                    .background(Color(0xFF2B2F36)),
                contentAlignment = Alignment.Center
            ) {
                when (PrintShow.state) {
                    0 -> Text(t("🖨 Print ஆகுது…", "🖨 Printing…"), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    1 -> Text("✓ " + t("அச்சாச்சு", "Printed"), color = Color(0xFF7CE495), fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    3 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t("Printer இணைக்கல · இப்படி தான் வரும்", "No printer yet · this is how it prints"), color = Color(0xFFFFD54F), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("WhatsApp", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF1FA855)).clickable { PrintShow.send() }.padding(horizontal = 14.dp, vertical = 8.dp))
                            Text("A4 / PDF", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(mk.primary).clickable { PrintShow.printA4() }.padding(horizontal = 14.dp, vertical = 8.dp))
                            Text(t("மூடு", "Close"), color = Color.White, fontSize = 15.sp,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF555B66)).clickable { PrintShow.close() }.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(t("Printer கிடைக்கல", "Printer not reachable"), color = Color(0xFFFF8A80), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(t("மறுபடி", "Retry"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(mk.primary).clickable { PrintShow.again() }.padding(horizontal = 14.dp, vertical = 8.dp))
                            Text("WhatsApp", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF1FA855)).clickable { PrintShow.send() }.padding(horizontal = 14.dp, vertical = 8.dp))
                            Text(t("மூடு", "Close"), color = Color.White, fontSize = 15.sp,
                                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF555B66)).clickable { PrintShow.close() }.padding(horizontal = 14.dp, vertical = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

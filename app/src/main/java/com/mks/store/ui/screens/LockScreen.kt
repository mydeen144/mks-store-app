package com.mks.store.ui.screens

import android.app.Activity
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mks.store.MksApp
import com.mks.store.security.Bio
import com.mks.store.ui.LocalMk
import com.mks.store.ui.LocalTx
import com.mks.store.ui.bounceClick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LockScreen(app: MksApp, onUnlock: () -> Unit) {
    val mk = LocalMk.current
    val t = LocalTx.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val setup = remember { !app.secure.hasPin() }

    var pin by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }

    val canBio = remember { !setup && app.secure.bioEnabled && Bio.available(ctx) }

    fun bio() {
        val act = ctx as? Activity ?: return
        Bio.authenticate(act, t("MKS Store திறக்க", "Unlock MKS Store"), t("PIN போடு", "Use PIN")) { onUnlock() }
    }

    LaunchedEffect(Unit) { if (canBio) bio() }

    LaunchedEffect(error) {
        if (error.isNotEmpty()) {
            shake.snapTo(0f)
            shake.animateTo(0f, initialVelocity = 900f, animationSpec = spring(dampingRatio = 0.2f, stiffness = 900f))
        }
    }

    fun submit(p: String) {
        if (busy) return
        if (setup) {
            val f = firstPin
            if (f == null) {
                firstPin = p; pin = ""; error = ""
            } else if (f == p) {
                busy = true
                scope.launch {
                    withContext(Dispatchers.Default) { app.secure.setPin(p) }
                    busy = false
                    onUnlock()
                }
            } else {
                firstPin = null; pin = ""; error = t("PIN பொருந்தல. மறுபடி போடுங்க", "PINs didn't match. Try again")
            }
            return
        }
        val wait = app.secure.lockRemaining()
        if (wait > 0) {
            pin = ""; error = t("${wait / 1000 + 1} வினாடி கழிச்சு முயற்சி பண்ணுங்க", "Try again in ${wait / 1000 + 1}s")
            return
        }
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { app.secure.checkPin(p) }
            busy = false
            if (ok) onUnlock() else {
                pin = ""; error = t("தவறான PIN", "Wrong PIN")
            }
        }
    }

    fun press(d: String) {
        if (busy || pin.length >= 4) return
        pin += d
        error = ""
        if (pin.length == 4) submit(pin)
    }

    val title = when {
        setup && firstPin == null -> t("புது 4 இலக்க PIN வையுங்க", "Set a 4-digit PIN")
        setup -> t("PIN-ஐ மறுபடி போடுங்க", "Enter the PIN again")
        else -> t("PIN போடுங்க", "Enter PIN")
    }

    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(48.dp))
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(mk.primary), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Lock, contentDescription = null, tint = mk.onPrimary, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(20.dp))
        Text("MKS Store", color = mk.text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(title, color = mk.sub, fontSize = 17.sp)
        Spacer(Modifier.height(28.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.graphicsLayer { translationX = shake.value }
        ) {
            repeat(4) { i ->
                Box(Modifier.size(18.dp).clip(CircleShape).background(if (i < pin.length) mk.primary else mk.card2))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(error, color = mk.dangerText, fontSize = 15.sp, modifier = Modifier.height(22.dp))
        Spacer(Modifier.weight(1f))

        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("bio", "0", "del"))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    r.forEach { k ->
                        val mod = Modifier.size(76.dp).clip(CircleShape)
                        when (k) {
                            "bio" -> if (canBio) {
                                Box(mod.background(mk.card).bounceClick { bio() }, contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Fingerprint, contentDescription = "Fingerprint", tint = mk.primary, modifier = Modifier.size(32.dp))
                                }
                            } else Spacer(Modifier.size(76.dp))
                            "del" -> Box(mod.bounceClick { if (pin.isNotEmpty()) pin = pin.dropLast(1) }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Close, contentDescription = "Delete", tint = mk.text, modifier = Modifier.size(28.dp))
                            }
                            else -> Box(mod.background(mk.card).bounceClick { press(k) }, contentAlignment = Alignment.Center) {
                                Text(k, color = mk.text, fontSize = 30.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        if (setup) {
            Text(t("இந்த PIN-ஐ மறக்காதீங்க", "Don't forget this PIN"), color = mk.sub, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

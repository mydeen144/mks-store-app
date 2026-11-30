package com.mks.store.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** "Deleted · ↩ Undo" for 5 seconds after anything is removed. */
object UndoState {
    var message by mutableStateOf<String?>(null)
        private set
    var stamp by mutableStateOf(0L)
        private set
    private var action: (suspend () -> Unit)? = null

    fun show(message: String, undo: suspend () -> Unit) {
        this.message = message
        action = undo
        stamp = System.nanoTime()
    }

    fun hide() {
        message = null
        action = null
    }

    suspend fun undo() {
        val a = action
        hide()
        a?.invoke()
    }
}

@Composable
fun BoxScope.UndoBar() {
    val t = LocalTx.current
    val scope = rememberCoroutineScope()
    val msg = UndoState.message
    val stamp = UndoState.stamp
    LaunchedEffect(stamp) {
        if (UndoState.message != null) {
            delay(5000)
            if (UndoState.stamp == stamp) UndoState.hide()
        }
    }
    AnimatedVisibility(
        visible = msg != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF1F2937)).padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(msg ?: "", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(14.dp)).bounceClick { scope.launch { UndoState.undo() } }.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text(t("↩ திரும்ப", "↩ Undo"), color = Color(0xFF8AB4F8), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

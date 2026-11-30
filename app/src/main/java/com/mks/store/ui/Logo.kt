package com.mks.store.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val AwningDark = Color(0xFF0B57D0)
val AwningBlue = Color(0xFF1A73E8)

/** Draws the shop awning in a 260 x 70 box, scaled to the canvas. [swing] in degrees. */
private fun DrawScope.awning(swing: Float = 0f, light: Color = Color.White) {
    val k = size.width / 260f
    scale(k, k, pivot = Offset.Zero) {
        val bar = Path().apply {
            moveTo(10f, 8f); lineTo(250f, 8f); lineTo(244f, 22f); lineTo(16f, 22f); close()
        }
        drawPath(bar, AwningDark)
        rotate(swing, pivot = Offset(130f, 22f)) {
            for (i in 0 until 6) {
                val x = 16f + i * 38f
                val p = Path().apply {
                    moveTo(x, 22f); lineTo(x + 38f, 22f); lineTo(x + 38f, 44f)
                    arcTo(androidx.compose.ui.geometry.Rect(x, 25f, x + 38f, 63f), 0f, 180f, false)
                    close()
                }
                if (i % 2 == 0) drawPath(p, AwningBlue)
                else {
                    drawPath(p, light)
                    drawPath(p, AwningBlue, style = Stroke(2f))
                }
            }
        }
    }
}

@Composable
fun Awning(width: Dp, modifier: Modifier = Modifier, swing: Float = 0f) {
    Canvas(modifier.width(width).height(width * (70f / 260f))) { awning(swing) }
}

/** Small square mark used in headers: awning over "MKS". */
@Composable
fun MksMark(size: Dp = 44.dp) {
    val mk = LocalMk.current
    Column(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(mk.card).padding(top = size * 0.12f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Awning(size * 0.82f)
        Text("MKS", color = mk.text, fontSize = (size.value * 0.27f).sp, fontWeight = FontWeight.Black, lineHeight = (size.value * 0.3f).sp)
    }
}

private val Pop = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val Smooth = CubicBezierEasing(0.5f, 0f, 0.2f, 1f)
private val Roll = CubicBezierEasing(0.6f, 0f, 0.3f, 1f)

/** 0..1 progress of a segment on the timeline (ms). */
private fun seg(t: Float, start: Float, dur: Float, e: Easing = Smooth): Float =
    e.transform(((t - start) / dur).coerceIn(0f, 1f))

private const val TOTAL = 3300f

/**
 * The shop opens: shutter rolls up, awning drops and swings, MKS STORE appears,
 * then the logo flies into the dashboard header and the screen below shows through.
 */
@Composable
fun SplashOverlay(onDone: () -> Unit) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(TOTAL, tween(TOTAL.toInt(), easing = LinearEasing))
        onDone()
    }
    val t = time.value
    val fly = seg(t, 2650f, 600f)
    val bgAlpha = 1f - seg(t, 2750f, 450f)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        val h = maxHeight
        // white floor
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = bgAlpha }.background(Color.White))

        // logo group, centred; flies to the header mark (centre 38dp, 34dp)
        val dx = (38.dp - w / 2)
        val dy = (34.dp - h / 2)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.graphicsLayer {
                    val s = 1f - 0.83f * fly
                    scaleX = s; scaleY = s
                    translationX = dx.toPx() * fly
                    translationY = dy.toPx() * fly
                    alpha = 1f - seg(t, 3150f, 150f)
                },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val drop = seg(t, 750f, 800f, Pop)
                // a small bounce: overshoot then settle
                val bounce = if (drop < 1f) (1f - drop) * -120f + kotlin.math.sin(drop * Math.PI).toFloat() * 10f else 0f
                val swingP = seg(t, 1450f, 900f, LinearEasing)
                val swing = (kotlin.math.sin(swingP * Math.PI * 2.5) * 4.0 * (1f - swingP)).toFloat()
                Awning(
                    260.dp,
                    Modifier.graphicsLayer {
                        translationY = bounce.dp.toPx()
                        alpha = seg(t, 750f, 250f)
                    },
                    swing = swing
                )
                val mks = seg(t, 1250f, 500f)
                Text(
                    "MKS",
                    color = Color(0xFF111827), fontSize = 76.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp,
                    modifier = Modifier.padding(top = 8.dp).graphicsLayer { alpha = mks; translationY = (24f * (1f - mks)).dp.toPx() }
                )
                val store = seg(t, 1550f, 600f)
                Text(
                    "STORE",
                    color = AwningBlue, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (12f * store).sp,
                    modifier = Modifier.graphicsLayer { alpha = store }
                )
                val ta = seg(t, 1800f, 450f) * (1f - seg(t, 2650f, 200f))
                Text(
                    "எம்.கே.எஸ் ஸ்டோர்",
                    color = Color(0xFF5F6B7A), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 10.dp).graphicsLayer { alpha = ta }
                )
            }
        }

        // tagline
        val tag = seg(t, 2050f, 400f) * (1f - seg(t, 2650f, 200f))
        Text(
            "கடை திறந்தாச்சு!",
            color = AwningBlue, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 84.dp)
                .graphicsLayer { alpha = tag; translationY = (16f * (1f - seg(t, 2050f, 400f))).dp.toPx() }
        )

        // rolling shutter
        val roll = seg(t, 150f, 900f, Roll)
        val dip = if (roll < 0.15f) roll / 0.15f * 12f else 0f
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                translationY = -size.height * 1.04f * roll + dip.dp.toPx()
            }
        ) {
            val slat = 19.dp.toPx()
            var y = 0f
            while (y < size.height) {
                drawRect(Color(0xFFA7B0BC), Offset(0f, y), Size(size.width, slat - 4.dp.toPx()))
                drawRect(Color(0xFF8A94A2), Offset(0f, y + slat - 4.dp.toPx()), Size(size.width, 2.dp.toPx()))
                drawRect(Color(0xFFB9C1CB), Offset(0f, y + slat - 2.dp.toPx()), Size(size.width, 2.dp.toPx()))
                y += slat
            }
            val hw = 70.dp.toPx()
            drawRoundRect(
                Color(0xFF5F6B7A), Offset((size.width - hw) / 2, size.height - 40.dp.toPx()), Size(hw, 14.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(7.dp.toPx())
            )
        }
    }
}

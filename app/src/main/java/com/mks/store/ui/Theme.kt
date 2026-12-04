package com.mks.store.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Option 3: Apple layout + GPay blue. */
data class MkColors(
    val dark: Boolean,
    val bg: Color,
    val card: Color,
    val card2: Color,
    val text: Color,
    val sub: Color,
    val line: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryBg: Color,
    val success: Color,
    val successText: Color,
    val successBg: Color,
    val warning: Color,
    val warningText: Color,
    val warningBg: Color,
    val danger: Color,
    val dangerText: Color,
    val dangerBg: Color,
    val avatars: List<Pair<Color, Color>>
)

val LightMk = MkColors(
    dark = false,
    bg = Color(0xFFF2F2F7),
    card = Color(0xFFFFFFFF),
    card2 = Color(0xFFE9E9EF),
    text = Color(0xFF1C1C1E),
    sub = Color(0xFF5E5E63),
    line = Color(0xFFE5E5EA),
    primary = Color(0xFF1A73E8),
    onPrimary = Color.White,
    primaryBg = Color(0xFFE8F0FE),
    success = Color(0xFF34C759),
    successText = Color(0xFF1E7F35),
    successBg = Color(0xFFE6F6EA),
    warning = Color(0xFFFF9500),
    warningText = Color(0xFFB35900),
    warningBg = Color(0xFFFFF1DE),
    danger = Color(0xFFFF3B30),
    dangerText = Color(0xFFC4170C),
    dangerBg = Color(0xFFFDE8E7),
    avatars = listOf(
        Color(0xFFE8F0FE) to Color(0xFF1A73E8),
        Color(0xFFFDE8E7) to Color(0xFFC5221F),
        Color(0xFFFEF3D6) to Color(0xFF9A5B00),
        Color(0xFFE6F4EA) to Color(0xFF137333),
        Color(0xFFF3E8FD) to Color(0xFF8430CE)
    )
)

val DarkMk = MkColors(
    dark = true,
    bg = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    card2 = Color(0xFF2C2C2E),
    text = Color(0xFFFFFFFF),
    sub = Color(0xFFB4B4BB),
    line = Color(0xFF38383A),
    primary = Color(0xFF4C8DF6),
    onPrimary = Color.White,
    primaryBg = Color(0xFF15294A),
    success = Color(0xFF30D158),
    successText = Color(0xFF30D158),
    successBg = Color(0xFF0F2A17),
    warning = Color(0xFFFF9F0A),
    warningText = Color(0xFFFFB340),
    warningBg = Color(0xFF2E1F05),
    danger = Color(0xFFFF453A),
    dangerText = Color(0xFFFF6961),
    dangerBg = Color(0xFF33100E),
    avatars = listOf(
        Color(0xFF15294A) to Color(0xFF8AB4F8),
        Color(0xFF3A1513) to Color(0xFFF28B82),
        Color(0xFF332508) to Color(0xFFFDD663),
        Color(0xFF0F2A17) to Color(0xFF81C995),
        Color(0xFF2A1A3D) to Color(0xFFD7AEFB)
    )
)

val LocalMk = staticCompositionLocalOf { LightMk }

/** Tamil / English text: t("புது பில்", "New bill") */
class Tx(val ta: Boolean) {
    operator fun invoke(tamil: String, english: String): String = if (ta) tamil else english
}

val LocalTx = staticCompositionLocalOf { Tx(true) }

@Composable
fun MksTheme(dark: Boolean, content: @Composable () -> Unit) {
    val mk = if (dark) DarkMk else LightMk
    val scheme = if (dark) {
        darkColorScheme(
            primary = mk.primary, onPrimary = mk.onPrimary, background = mk.bg, surface = mk.card,
            onBackground = mk.text, onSurface = mk.text, surfaceVariant = mk.card2, onSurfaceVariant = mk.sub,
            outline = mk.line, error = mk.danger
        )
    } else {
        lightColorScheme(
            primary = mk.primary, onPrimary = mk.onPrimary, background = mk.bg, surface = mk.card,
            onBackground = mk.text, onSurface = mk.text, surfaceVariant = mk.card2, onSurfaceVariant = mk.sub,
            outline = mk.line, error = mk.danger
        )
    }
    MaterialTheme(colorScheme = scheme, typography = Typography()) {
        CompositionLocalProvider(LocalMk provides mk) { content() }
    }
}

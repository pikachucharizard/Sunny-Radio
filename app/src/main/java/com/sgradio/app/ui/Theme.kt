package com.sgradio.app.ui

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Design tokens. Components use these, never raw colours or sizes. */
object Rainbow {
    /** Red, orange, yellow, green, blue, indigo, violet. */
    val bright = listOf(
        Color(0xFFE53935), Color(0xFFFB8C00), Color(0xFFFDD835), Color(0xFF43A047),
        Color(0xFF1E88E5), Color(0xFF3949AB), Color(0xFF8E24AA),
    )
    /** Text on top of [bright]: white, except dark brown on yellow. */
    val onBright = listOf(
        Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFF3E2C00), Color(0xFFFFFFFF),
        Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFFFFFFF),
    )
    /** Deep shades: readable as text and icons on light backgrounds. */
    private val deep = listOf(
        Color(0xFFC62828), Color(0xFFD84315), Color(0xFF9A6A00), Color(0xFF2E7D32),
        Color(0xFF1565C0), Color(0xFF283593), Color(0xFF6A1B9A),
    )
    /** Light shades: readable as text and icons on dark backgrounds. */
    private val light = listOf(
        Color(0xFFEF9A9A), Color(0xFFFFCC80), Color(0xFFFFF59D), Color(0xFFA5D6A7),
        Color(0xFF90CAF9), Color(0xFF9FA8DA), Color(0xFFCE93D8),
    )
    /** Pastel backgrounds for light mode. */
    private val pastel = listOf(
        Color(0xFFFFEBEE), Color(0xFFFFF3E0), Color(0xFFFFFDE7), Color(0xFFE8F5E9),
        Color(0xFFE3F2FD), Color(0xFFE8EAF6), Color(0xFFF3E5F5),
    )
    /** Muted backgrounds for dark mode. */
    private val dusk = listOf(
        Color(0xFF4A1C1C), Color(0xFF4A2E12), Color(0xFF443B0E), Color(0xFF1B3A1E),
        Color(0xFF132F4A), Color(0xFF1E2346), Color(0xFF3A1B45),
    )

    val brush: Brush get() = Brush.horizontalGradient(bright)
    val sunBrush: Brush get() = Brush.linearGradient(listOf(bright[2], bright[1], bright[0]))

    @Composable fun strong(i: Int): Color = (if (LocalDark.current) light else deep)[i.mod(7)]
    @Composable fun soft(i: Int): Color = (if (LocalDark.current) dusk else pastel)[i.mod(7)]
    fun indexFor(key: String): Int = key.hashCode().mod(7)
}

val LocalDark = staticCompositionLocalOf { false }

object Dimens {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val stroke = 2.dp
    val rainbowBar = 4.dp
    val underline = 64.dp
    val logo = 48.dp
    val logoMini = 40.dp
    val logoLarge = 200.dp
    val playButton = 72.dp
    val dayDot = 38.dp
    val stripe = 6.dp
    val skeletonLine = 12.dp
    val radius = 12.dp
    val radiusLarge = 28.dp
}

private object Base {
    val Ink = Color(0xFF1C1B1F)
    val InkSoft = Color(0xFF4A4458)
    val Cream = Color(0xFFFFFCF5)
    val Peach = Color(0xFFFFF1E0)
    val Night = Color(0xFF16141C)
    val NightRaised = Color(0xFF26222E)
    val Mist = Color(0xFFE8E2EE)
    val MistSoft = Color(0xFFC9C2D3)
    val White = Color(0xFFFFFFFF)
    val Indigo = Color(0xFF3949AB)
    val IndigoPale = Color(0xFFE8EAF6)
    val IndigoDeep = Color(0xFF1A237E)
    val IndigoLight = Color(0xFF9FA8DA)
    val IndigoDusk = Color(0xFF2A3170)
    val Rose = Color(0xFFD81B60)
    val RosePale = Color(0xFFFCE4EC)
    val RoseLight = Color(0xFFF48FB1)
    val RoseDusk = Color(0xFF5E1634)
    val Leaf = Color(0xFF2E7D32)
    val LeafLight = Color(0xFFA5D6A7)
}

private val LightColors = lightColorScheme(
    primary = Base.Indigo,
    onPrimary = Base.White,
    primaryContainer = Base.IndigoPale,
    onPrimaryContainer = Base.IndigoDeep,
    secondary = Base.Rose,
    onSecondary = Base.White,
    secondaryContainer = Base.RosePale,
    onSecondaryContainer = Base.Rose,
    tertiary = Base.Leaf,
    background = Base.Cream,
    onBackground = Base.Ink,
    surface = Base.Cream,
    onSurface = Base.Ink,
    surfaceVariant = Base.Peach,
    onSurfaceVariant = Base.InkSoft,
)

private val DarkColors = darkColorScheme(
    primary = Base.IndigoLight,
    onPrimary = Base.IndigoDeep,
    primaryContainer = Base.IndigoDusk,
    onPrimaryContainer = Base.IndigoPale,
    secondary = Base.RoseLight,
    onSecondary = Base.RoseDusk,
    secondaryContainer = Base.RoseDusk,
    onSecondaryContainer = Base.RosePale,
    tertiary = Base.LeafLight,
    background = Base.Night,
    onBackground = Base.Mist,
    surface = Base.Night,
    onSurface = Base.Mist,
    surfaceVariant = Base.NightRaised,
    onSurfaceVariant = Base.MistSoft,
)

@Composable
fun SunnyTheme(dark: Boolean, content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).run {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
    }
}

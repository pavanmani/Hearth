package com.pavanmani.hearth.ui

import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.pavanmani.hearth.R

// The colours that every page shares.
val Paper = Color(0xFFF2F5EC) // behind everything
val Surface = Color(0xFFFFFFFF) // cards
val Fill = Color(0xFFEDF0E8) // quiet buttons and empty bars, on cards
val Ink = Color(0xFF14261F)
val Muted = Color(0xFF4F5D55)
val Line = Color(0xFFDBE2D3) // thin lines between rows
val Ring = Color(0xFF6F7D75) // an empty tick circle

/** The one green for everything you can press, what is chosen and what is done. */
val Leaf = Color(0xFF1F4D3A)
val LeafMid = Color(0xFF4E9476)
val LeafBright = Color(0xFFC3DA7C)
val Turmeric = Color(0xFFE8A317)
val Yolk = Color(0xFFF9E9B8)
val YolkDeep = Color(0xFFEDB84C)
val EggText = Color(0xFF6B4A05)
val Clay = Color(0xFFC9653F) // only in food drawings

/** Red means late, missed or below zero, and nothing else. */
val Chili = Color(0xFFAA2B24)
val ChiliSoft = Color(0xFFFEDCD3)

// Both fonts are variable: one file holds every weight, and the settings pick one out of it.

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) =
    Font(R.font.figtree, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** Figtree, for everything you read. */
val Sans = FontFamily(
    figtree(FontWeight.Normal),
    figtree(FontWeight.Medium),
    figtree(FontWeight.SemiBold),
    figtree(FontWeight.Bold),
)

/**
 * Bricolage Grotesque, for titles and big numbers. "opsz" is the size the letters are drawn for:
 * at larger sizes this font gets tighter and has more character.
 */
@OptIn(ExperimentalTextApi::class)
val Display = FontFamily(
    Font(
        R.font.bricolage_grotesque, FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700), FontVariation.Setting("opsz", 30f)),
    ),
)

private val colors = lightColorScheme(
    primary = Leaf,
    onPrimary = Color.White,
    primaryContainer = Fill,
    onPrimaryContainer = Leaf,
    secondary = Leaf,
    secondaryContainer = Fill,
    onSecondaryContainer = Leaf,
    tertiary = Turmeric,
    tertiaryContainer = Yolk,
    onTertiaryContainer = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    onSurfaceVariant = Muted,
    surfaceVariant = Fill,
    surfaceContainer = Surface,
    surfaceContainerHigh = Surface,
    surfaceContainerHighest = Fill,
    outline = Color(0xFFC5CEBF),
    outlineVariant = Line,
    error = Chili,
    errorContainer = ChiliSoft,
    onErrorContainer = Chili,
)

private fun title(size: Int, line: Int) = TextStyle(
    fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (-0.01).em,
)

/** Amounts such as the net worth. */
val BigNumberStyle = title(40, 46)

private val typography = Typography().run {
    fun TextStyle.sans() = copy(fontFamily = Sans, letterSpacing = 0.sp)
    copy(
        displayLarge = displayLarge.sans(),
        displayMedium = displayMedium.sans(),
        displaySmall = displaySmall.sans(),
        headlineLarge = headlineLarge.sans(),
        headlineMedium = title(34, 38), // page titles
        headlineSmall = title(28, 32), // the one dish or line that matters most on a page
        titleLarge = title(20, 26), // section titles
        titleMedium = titleMedium.sans(),
        titleSmall = titleSmall.sans(),
        bodyLarge = bodyLarge.sans(),
        bodyMedium = bodyMedium.sans(),
        bodySmall = bodySmall.sans().copy(fontSize = 14.sp, lineHeight = 19.sp),
        labelLarge = labelLarge.sans().copy(fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.sans().copy(fontWeight = FontWeight.SemiBold),
        labelSmall = labelSmall.sans(),
    )
}

/** Wraps the whole app, so every button and text picks up Hearth's colours and fonts. */
@Composable
fun HearthTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}

package com.pavanmani.hearth.ui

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
import androidx.compose.ui.unit.sp
import com.pavanmani.hearth.R

// The web app's colours, from frontend/src/index.css.
val Paper = Color(0xFFF2F4EF)
val Surface = Color(0xFFFFFFFF)
val Ink = Color(0xFF17211C)
val Muted = Color(0xFF5F6E66)
val Line = Color(0xFFDCE2D8)
val Leaf = Color(0xFF1F4D3A)
val LeafSoft = Color(0xFFE2EBE3)
val Turmeric = Color(0xFFE8A317)
val Yolk = Color(0xFFFBEFC9)
val EggText = Color(0xFF7A5507)
val Chili = Color(0xFFB23F28)
val ChiliSoft = Color(0xFFF8E3DD)

/** Instrument Sans is a variable font: one file that holds every weight from 400 to 700. */
@OptIn(ExperimentalTextApi::class)
private fun instrumentSans(weight: FontWeight) = Font(
    R.font.instrument_sans,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val Sans = FontFamily(
    instrumentSans(FontWeight.Normal),
    instrumentSans(FontWeight.Medium),
    instrumentSans(FontWeight.SemiBold),
    instrumentSans(FontWeight.Bold),
)
val Serif = FontFamily(Font(R.font.young_serif))

private val colors = lightColorScheme(
    primary = Leaf,
    onPrimary = Color.White,
    primaryContainer = LeafSoft,
    onPrimaryContainer = Leaf,
    secondary = Leaf,
    secondaryContainer = LeafSoft,
    onSecondaryContainer = Leaf,
    tertiary = Turmeric,
    tertiaryContainer = Yolk,
    onTertiaryContainer = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    onSurfaceVariant = Muted,
    surfaceVariant = LeafSoft,
    surfaceContainer = Surface,
    surfaceContainerHigh = Surface,
    surfaceContainerHighest = LeafSoft,
    outline = Line,
    outlineVariant = Line,
    error = Chili,
    errorContainer = ChiliSoft,
    onErrorContainer = Chili,
)

private val typography = Typography().run {
    fun TextStyle.sans() = copy(fontFamily = Sans, letterSpacing = 0.sp)
    copy(
        displayLarge = displayLarge.sans(),
        displayMedium = displayMedium.sans(),
        displaySmall = displaySmall.sans(),
        headlineLarge = headlineLarge.sans(),
        headlineMedium = TextStyle(fontFamily = Serif, fontSize = 28.sp, lineHeight = 34.sp), // page titles
        headlineSmall = headlineSmall.sans(),
        titleLarge = titleLarge.sans(),
        titleMedium = titleMedium.sans(),
        titleSmall = titleSmall.sans(),
        bodyLarge = bodyLarge.sans(),
        bodyMedium = bodyMedium.sans(),
        bodySmall = bodySmall.sans().copy(fontSize = 13.sp, lineHeight = 18.sp),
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

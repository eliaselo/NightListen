@file:OptIn(ExperimentalTextApi::class)

package com.elajazz.nightlisten

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Every colour and font of the app is here. */
internal object Night {
    val Canvas = Color(0xFF080D16)
    val Card = Color(0xFF141C29)
    val Input = Color(0xFF1A2434)
    val Tile = Color(0xFF243247)
    val Line = Color(0xFF2A394B)
    val Divider = Color(0x33FFFFFF)
    val Gold = Color(0xFFE4C07A)
    val OnGold = Color(0xFF1A1408)
    val Ivory = Color(0xFFF6F4EE)
    val Icon = Color(0xFFD3DAE2)
    val Muted = Color(0xFFA9B3C1)
    val Error = Color(0xFFF0A79E)
    val Lit = Color(0xFF2C281E)
    val LitEdge = Color(0xFF6D5A35)
    val Sheet = Color(0xFF18212F)

    /** Buttons on the page that takes the colour of the cover. */
    val Glass = Color(0x1AFFFFFF)
    val Ink = Color(0xFF0B111B)
    val Link = Color(0xFF6B4E10)
}

private fun dmSans(weight: FontWeight) = Font(
    R.font.dm_sans,
    weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

private val Sans = FontFamily(
    dmSans(FontWeight.Normal),
    dmSans(FontWeight.Medium),
    dmSans(FontWeight.SemiBold),
    dmSans(FontWeight.Bold)
)

private val Type = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(
            fontFamily = Sans, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 37.sp,
            letterSpacing = (-0.035).em
        ),
        headlineMedium = headlineMedium.copy(
            fontFamily = Sans, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp,
            letterSpacing = (-0.02).em
        ),
        titleLarge = titleLarge.copy(
            fontFamily = Sans, fontSize = 27.sp, fontWeight = FontWeight.Bold, lineHeight = 31.sp,
            letterSpacing = (-0.03).em
        ),
        titleSmall = titleSmall.copy(
            fontFamily = Sans, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp
        ),
        titleMedium = titleMedium.copy(fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold),
        bodyLarge = bodyLarge.copy(fontFamily = Sans, fontSize = 16.sp, letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(fontFamily = Sans, letterSpacing = 0.sp),
        labelSmall = labelSmall.copy(fontFamily = Sans, fontSize = 13.sp, letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = Sans, fontSize = 13.sp, letterSpacing = 0.sp)
    )
}

@Composable
fun NightListenTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Night.Gold,
        onPrimary = Night.OnGold,
        background = Night.Canvas,
        onBackground = Night.Ivory,
        surface = Night.Canvas,
        onSurface = Night.Ivory,
        surfaceVariant = Night.Tile,
        onSurfaceVariant = Night.Muted,
        secondaryContainer = Night.Tile,
        onSecondaryContainer = Night.Ivory,
        outline = Night.Line,
        error = Night.Error
    ),
    typography = Type,
    content = content
)

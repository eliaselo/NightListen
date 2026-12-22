@file:OptIn(ExperimentalTextApi::class)

package com.elajazz.nightlisten

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Every colour and font of the app is here. They come from the first NightListen web player. */
internal object Night {
    val Canvas = Color(0xFF0B111B)
    val Input = Color(0xFF0F1926)
    val Tile = Color(0xFF243247)
    val TileEdge = Color(0xFF526075)
    val Line = Color(0xFF2A394B)
    val CardEdge = Color(0xFF344154)
    val Divider = Color(0xFF3B4A5E)
    val Gold = Color(0xFFD9B66F)
    val OnGold = Color(0xFF1B170E)
    val Ivory = Color(0xFFF3F0E8)
    val Icon = Color(0xFFC5CED8)
    val Muted = Color(0xFF9BA8B8)
    val Error = Color(0xFFE29A91)
    val Blue = Color(0xFF8FB3D4)
    val Lit = Color(0xFF2C281E)
    val LitEdge = Color(0xFF6D5A35)
    val Chip = Color(0xFF1A2737)
    val Mini = Color(0xFF1A2738)
    val MiniEdge = Color(0xFF3F4F66)
    val Sheet = Color(0xFF162232)
    val Panel = Color(0xFF0D1521)
    val Ink = Color(0xFF17202C)
    val Link = Color(0xFF6B4E10)
    val Card = Brush.linearGradient(
        0f to Color(0xFF1B293A),
        0.52f to Color(0xFF121D2B),
        1f to Color(0xFF101923)
    )
    val Artwork = Brush.radialGradient(listOf(Color(0xFF45546A), Color(0xFF172437)))

    val Serif = FontFamily(Font(R.font.instrument_serif))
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
        headlineMedium = headlineMedium.copy(fontFamily = Night.Serif, fontSize = 25.sp, lineHeight = 30.sp),
        titleLarge = titleLarge.copy(fontFamily = Night.Serif, fontSize = 21.sp, lineHeight = 25.sp),
        titleSmall = titleSmall.copy(
            fontFamily = Night.Serif, fontSize = 19.sp, fontWeight = FontWeight.Normal, lineHeight = 23.sp
        ),
        titleMedium = titleMedium.copy(fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.Bold),
        bodyLarge = bodyLarge.copy(fontFamily = Sans, fontSize = 15.sp),
        bodyMedium = bodyMedium.copy(fontFamily = Sans),
        labelSmall = labelSmall.copy(fontFamily = Sans, fontSize = 13.sp, letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = Sans, fontSize = 13.sp)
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

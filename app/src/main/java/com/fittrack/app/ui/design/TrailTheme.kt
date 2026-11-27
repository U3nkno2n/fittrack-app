package com.fittrack.app.ui.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class TrailColors(
    val background: Color = Color(0xFFE7ECE1),
    val surface: Color = Color(0xFFEFF3E9),
    val ink: Color = Color(0xFF1E2C22),
    val inkSoft: Color = Color(0xFF35473C),
    val muted: Color = Color(0xFF5E6C5E),
    val accent: Color = Color(0xFF1E2C22),
    val onAccent: Color = Color(0xFFF1F5ED),
    val trail: Color = Color(0xFF1E2C22),
    val trailRemaining: Color = Color(0xFF97A493),
    val halo: Color = Color(0xFFDCE4D4),
    val rule: Color = Color(0xFFBAC5B5),
    val warning: Color = Color(0xFF8F5F3C)
)

@Immutable
data class TrailTypography(
    val display: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 78.sp,
        lineHeight = 82.sp,
        letterSpacing = (-3).sp
    ),
    val metric: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 40.sp,
        lineHeight = 46.sp,
        letterSpacing = (-1).sp
    ),
    val title: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 19.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    val body: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    val label: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    val caption: TextStyle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

object TrailSpace {
    val screen = 26.dp
    val section = 40.dp
    val item = 18.dp
    val tight = 10.dp
    val hair = 6.dp
}

object TrailShapes {
    val pill = RoundedCornerShape(percent = 50)
    val sheet = RoundedCornerShape(22.dp)
}

val LocalTrailColors = staticCompositionLocalOf { TrailColors() }
val LocalTrailTypography = staticCompositionLocalOf { TrailTypography() }

object TrailTheme {
    val colors: TrailColors
        @Composable get() = LocalTrailColors.current

    val typography: TrailTypography
        @Composable get() = LocalTrailTypography.current
}

@Composable
fun TrailTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalTrailColors provides TrailColors(),
        LocalTrailTypography provides TrailTypography(),
        content = content
    )
}

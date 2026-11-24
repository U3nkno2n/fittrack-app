package com.fittrack.app.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.min

object SwordGeometry {
    const val TOTAL_HEIGHT = 1f
    const val CANVAS_WIDTH = 0.32f
    const val CANVAS_HEIGHT = 1.35f
    const val VIEW_TOP = -0.33f
    const val VIEW_BOTTOM = VIEW_TOP + CANVAS_HEIGHT
    const val DRAW_TRAVEL = 0.30f

    const val POMMEL_TOP = 0f
    const val POMMEL_BOTTOM = 0.047f
    const val POMMEL_HALF_WIDTH = 0.0285f
    const val COLLAR_TOP = 0.047f
    const val COLLAR_BOTTOM = 0.064f
    const val COLLAR_HALF_WIDTH = 0.022f
    const val GRIP_TOP = 0.064f
    const val GRIP_BOTTOM = 0.204f
    const val GRIP_HALF_WIDTH = 0.020f
    const val GUARD_TIP_Y = 0.204f
    const val GUARD_TOP_Y = 0.252f
    const val GUARD_BOSS_BOTTOM = 0.332f
    const val GUARD_HALF_WIDTH = 0.1415f
    const val GUARD_DIAMOND_Y = 0.276f
    const val GUARD_DIAMOND_HALF = 0.017f
    const val BLADE_ROOT = 0.332f
    const val BLADE_TIP = 0.952f
    const val BLADE_HALF_WIDTH = 0.019f
    const val MOUTH_TOP = 0.332f
    const val MOUTH_BOTTOM = 0.357f
    const val MOUTH_HALF_WIDTH = 0.053f
    const val BODY_TOP = 0.357f
    const val BODY_KNEE = 0.720f
    const val BODY_KNEE_HALF_WIDTH = 0.047f
    const val BODY_SHOULDER = 0.880f
    const val BODY_SHOULDER_HALF_WIDTH = 0.030f
    const val NECK = 0.905f
    const val NECK_HALF_WIDTH = 0.017f
    const val TIP = 1.0f
    const val PANEL_TOP = 0.368f
    const val PANEL_BOTTOM = 0.443f
    const val PANEL_LINE_WIDTH = 0.0035f
    const val PANEL_DIAMOND_Y = 0.405f
    const val PANEL_DIAMOND_HALF = 0.011f
    const val MOUTH_DIAMOND_HALF = 0.012f

    fun bladeTravel(extension: Float): Float = extension.coerceIn(0f, 1f) * DRAW_TRAVEL

    fun scaleFor(width: Float, height: Float): Float =
        min(width / CANVAS_WIDTH, height / CANVAS_HEIGHT)

    fun mapX(x: Float, centerX: Float, unit: Float): Float = centerX + x * unit

    fun mapY(y: Float, unit: Float): Float = (y - VIEW_TOP) * unit

    fun hiltTopAt(extension: Float): Float = POMMEL_TOP - bladeTravel(extension)

    fun bladeRootAt(extension: Float): Float = BLADE_ROOT - bladeTravel(extension)
}

@Composable
fun SwordArtwork(
    bladeExtension: Float,
    modifier: Modifier = Modifier,
    ink: Color = TrailTheme.colors.ink,
    background: Color = TrailTheme.colors.background
) {
    Canvas(modifier = modifier) {
        val unit = SwordGeometry.scaleFor(size.width, size.height)
        val centerX = size.width / 2f
        val originY = SwordGeometry.mapY(0f, unit)
        val travel = SwordGeometry.bladeTravel(bladeExtension)
        translate(centerX, originY) {
            scale(unit, unit, Offset.Zero) {
                drawBlade(travel, ink)
                drawScabbard(ink, background)
                drawHilt(travel, ink, background)
            }
        }
    }
}

private fun DrawScope.drawBlade(travel: Float, ink: Color) {
    val rootY = SwordGeometry.BLADE_ROOT - travel
    val tipY = SwordGeometry.BLADE_TIP - travel
    val blade = Path().apply {
        moveTo(-SwordGeometry.BLADE_HALF_WIDTH, rootY)
        lineTo(-0.012f, rootY + 0.18f)
        lineTo(-0.006f, tipY - 0.06f)
        lineTo(0f, tipY)
        lineTo(0.006f, tipY - 0.06f)
        lineTo(0.012f, rootY + 0.18f)
        lineTo(SwordGeometry.BLADE_HALF_WIDTH, rootY)
        close()
    }
    drawPath(blade, ink)
}

private fun DrawScope.drawScabbard(ink: Color, background: Color) {
    val body = Path().apply {
        moveTo(-SwordGeometry.MOUTH_HALF_WIDTH, SwordGeometry.BODY_TOP)
        lineTo(-SwordGeometry.BODY_KNEE_HALF_WIDTH, SwordGeometry.BODY_KNEE)
        lineTo(-SwordGeometry.BODY_SHOULDER_HALF_WIDTH, SwordGeometry.BODY_SHOULDER)
        lineTo(-SwordGeometry.NECK_HALF_WIDTH, SwordGeometry.NECK)
        lineTo(0f, SwordGeometry.TIP)
        lineTo(SwordGeometry.NECK_HALF_WIDTH, SwordGeometry.NECK)
        lineTo(SwordGeometry.BODY_SHOULDER_HALF_WIDTH, SwordGeometry.BODY_SHOULDER)
        lineTo(SwordGeometry.BODY_KNEE_HALF_WIDTH, SwordGeometry.BODY_KNEE)
        lineTo(SwordGeometry.MOUTH_HALF_WIDTH, SwordGeometry.BODY_TOP)
        close()
    }
    drawPath(body, ink)
    clipPath(body) {
        drawLine(
            color = background,
            start = Offset(-0.075f, 0.395f),
            end = Offset(0.075f, 0.505f),
            strokeWidth = 0.020f,
            cap = StrokeCap.Butt
        )
        drawLine(
            color = background,
            start = Offset(-0.075f, 0.565f),
            end = Offset(0.075f, 0.675f),
            strokeWidth = 0.020f,
            cap = StrokeCap.Butt
        )
    }
    drawRect(
        color = ink,
        topLeft = Offset(-SwordGeometry.MOUTH_HALF_WIDTH, SwordGeometry.MOUTH_TOP),
        size = Size(
            SwordGeometry.MOUTH_HALF_WIDTH * 2f,
            SwordGeometry.MOUTH_BOTTOM - SwordGeometry.MOUTH_TOP
        )
    )
    drawDiamond(
        color = background,
        centerX = 0f,
        centerY = (SwordGeometry.MOUTH_TOP + SwordGeometry.MOUTH_BOTTOM) / 2f,
        half = SwordGeometry.MOUTH_DIAMOND_HALF
    )
    drawLine(
        color = background,
        start = Offset(0f, SwordGeometry.PANEL_TOP),
        end = Offset(0f, SwordGeometry.PANEL_BOTTOM),
        strokeWidth = SwordGeometry.PANEL_LINE_WIDTH,
        cap = StrokeCap.Butt
    )
    drawDiamond(
        color = background,
        centerX = 0f,
        centerY = SwordGeometry.PANEL_DIAMOND_Y,
        half = SwordGeometry.PANEL_DIAMOND_HALF
    )
}

private fun DrawScope.drawHilt(travel: Float, ink: Color, background: Color) {
    val shift = -travel
    val pommel = Path().apply {
        moveTo(-SwordGeometry.POMMEL_HALF_WIDTH, SwordGeometry.POMMEL_BOTTOM + shift)
        quadraticTo(
            -SwordGeometry.POMMEL_HALF_WIDTH,
            SwordGeometry.POMMEL_TOP + shift,
            0f,
            SwordGeometry.POMMEL_TOP + shift
        )
        quadraticTo(
            SwordGeometry.POMMEL_HALF_WIDTH,
            SwordGeometry.POMMEL_TOP + shift,
            SwordGeometry.POMMEL_HALF_WIDTH,
            SwordGeometry.POMMEL_BOTTOM + shift
        )
        close()
    }
    drawPath(pommel, ink)
    drawRect(
        color = ink,
        topLeft = Offset(-SwordGeometry.COLLAR_HALF_WIDTH, SwordGeometry.COLLAR_TOP + shift),
        size = Size(
            SwordGeometry.COLLAR_HALF_WIDTH * 2f,
            SwordGeometry.COLLAR_BOTTOM - SwordGeometry.COLLAR_TOP
        )
    )
    val grip = Path().apply {
        addRect(
            Rect(
                left = -SwordGeometry.GRIP_HALF_WIDTH,
                top = SwordGeometry.GRIP_TOP + shift,
                right = SwordGeometry.GRIP_HALF_WIDTH,
                bottom = SwordGeometry.GRIP_BOTTOM + shift
            )
        )
    }
    drawPath(grip, ink)
    clipPath(grip) {
        var stripe = SwordGeometry.GRIP_TOP + 0.022f
        while (stripe < SwordGeometry.GRIP_BOTTOM - 0.01f) {
            drawLine(
                color = background,
                start = Offset(-0.03f, stripe + shift),
                end = Offset(0.03f, stripe - 0.018f + shift),
                strokeWidth = 0.006f,
                cap = StrokeCap.Butt
            )
            stripe += 0.027f
        }
    }
    val guard = Path().apply {
        moveTo(-SwordGeometry.GUARD_HALF_WIDTH, SwordGeometry.GUARD_TIP_Y + shift)
        quadraticTo(-0.090f, 0.228f + shift, 0f, SwordGeometry.GUARD_TOP_Y + shift)
        quadraticTo(0.090f, 0.228f + shift, SwordGeometry.GUARD_HALF_WIDTH, SwordGeometry.GUARD_TIP_Y + shift)
        quadraticTo(0.075f, 0.300f + shift, 0.020f, SwordGeometry.GUARD_BOSS_BOTTOM + shift)
        lineTo(-0.020f, SwordGeometry.GUARD_BOSS_BOTTOM + shift)
        quadraticTo(-0.075f, 0.300f + shift, -SwordGeometry.GUARD_HALF_WIDTH, SwordGeometry.GUARD_TIP_Y + shift)
        close()
    }
    drawPath(guard, ink)
    drawDiamond(
        color = background,
        centerX = 0f,
        centerY = SwordGeometry.GUARD_DIAMOND_Y + shift,
        half = SwordGeometry.GUARD_DIAMOND_HALF
    )
}

private fun DrawScope.drawDiamond(color: Color, centerX: Float, centerY: Float, half: Float) {
    val diamond = Path().apply {
        moveTo(centerX, centerY - half)
        lineTo(centerX + half, centerY)
        lineTo(centerX, centerY + half)
        lineTo(centerX - half, centerY)
        close()
    }
    drawPath(diamond, color)
}

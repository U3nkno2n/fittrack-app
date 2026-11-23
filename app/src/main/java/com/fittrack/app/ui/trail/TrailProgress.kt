package com.fittrack.app.ui.trail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.fittrack.app.ui.design.TrailTheme
import kotlin.math.cos
import kotlin.math.sin

data class TrailPoint(val x: Float, val y: Float)

data class TrailProgressPaths(
    val completed: List<TrailPoint>,
    val remaining: List<TrailPoint>
)

object TrailGeometry {
    const val START_X = 0.08f
    const val RIGHT_X = 0.80f
    const val LEFT_X = 0.20f
    const val GOAL_X = 0.94f
    const val BOTTOM_Y = 0.84f
    const val MIDDLE_Y = 0.52f
    const val TOP_Y = 0.20f
    const val ARC_SAMPLES = 24

    fun fraction(steps: Int, goal: Int): Float =
        if (goal <= 0) 0f else (steps.toFloat() / goal.toFloat()).coerceIn(0f, 1f)

    fun sample(width: Float, height: Float): List<TrailPoint> {
        if (width <= 0f || height <= 0f) return emptyList()
        val points = mutableListOf<TrailPoint>()
        val startX = START_X * width
        val rightX = RIGHT_X * width
        val leftX = LEFT_X * width
        val goalX = GOAL_X * width
        val bottomY = BOTTOM_Y * height
        val middleY = MIDDLE_Y * height
        val topY = TOP_Y * height

        points += TrailPoint(startX, bottomY)
        points += TrailPoint(rightX, bottomY)

        val rightRadius = (bottomY - middleY) / 2f
        val rightCenterY = (bottomY + middleY) / 2f
        for (index in 1..ARC_SAMPLES) {
            val theta = Math.toRadians(90.0 - 180.0 * index / ARC_SAMPLES)
            points += TrailPoint(
                x = rightX + rightRadius * cos(theta).toFloat(),
                y = rightCenterY + rightRadius * sin(theta).toFloat()
            )
        }

        points += TrailPoint(leftX, middleY)

        val leftRadius = (middleY - topY) / 2f
        val leftCenterY = (middleY + topY) / 2f
        for (index in 1..ARC_SAMPLES) {
            val theta = Math.toRadians(90.0 + 180.0 * index / ARC_SAMPLES)
            points += TrailPoint(
                x = leftX + leftRadius * cos(theta).toFloat(),
                y = leftCenterY + leftRadius * sin(theta).toFloat()
            )
        }

        points += TrailPoint(goalX, topY)
        return points
    }

    fun cumulativeLengths(points: List<TrailPoint>): FloatArray {
        val lengths = FloatArray(points.size)
        if (points.isEmpty()) return lengths
        lengths[0] = 0f
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            val dx = current.x - previous.x
            val dy = current.y - previous.y
            lengths[index] = lengths[index - 1] + kotlin.math.sqrt(dx * dx + dy * dy)
        }
        return lengths
    }

    fun totalLength(lengths: FloatArray): Float = if (lengths.isEmpty()) 0f else lengths[lengths.size - 1]

    fun pointAtFraction(
        points: List<TrailPoint>,
        lengths: FloatArray,
        fraction: Float
    ): TrailPoint {
        if (points.isEmpty()) return TrailPoint(0f, 0f)
        val total = totalLength(lengths)
        if (total <= 0f) return points.first()
        val target = fraction.coerceIn(0f, 1f) * total
        var index = lengths.indexOfFirst { it >= target }
        if (index <= 0) return points.first()
        if (index >= points.size) return points.last()
        val segmentStart = lengths[index - 1]
        val segmentLength = lengths[index] - segmentStart
        val ratio = if (segmentLength <= 0f) 0f else (target - segmentStart) / segmentLength
        val start = points[index - 1]
        val end = points[index]
        return TrailPoint(
            x = start.x + (end.x - start.x) * ratio,
            y = start.y + (end.y - start.y) * ratio
        )
    }

    fun progressPaths(
        points: List<TrailPoint>,
        lengths: FloatArray,
        fraction: Float
    ): TrailProgressPaths {
        if (points.isEmpty()) return TrailProgressPaths(emptyList(), emptyList())
        val clampedFraction = fraction.coerceIn(0f, 1f)
        val total = totalLength(lengths)
        if (total <= 0f) {
            return TrailProgressPaths(
                completed = listOf(points.first()),
                remaining = if (clampedFraction >= 1f) emptyList() else listOf(points.first())
            )
        }

        val target = clampedFraction * total
        val marker = pointAtFraction(points, lengths, clampedFraction)
        val completed = mutableListOf(points.first())
        for (index in 1 until points.size) {
            if (lengths[index] > target) break
            completed += points[index]
        }
        if (completed.last() != marker) completed += marker

        if (clampedFraction >= 1f) {
            return TrailProgressPaths(completed = completed, remaining = emptyList())
        }

        val remaining = mutableListOf(marker)
        for (index in 1 until points.size) {
            if (lengths[index] < target) continue
            if (points[index] != marker) remaining += points[index]
        }
        return TrailProgressPaths(completed = completed, remaining = remaining)
    }
}

@Composable
fun TrailProgressIndicator(
    steps: Int,
    goal: Int,
    modifier: Modifier = Modifier,
    startLabel: String = "0",
    goalLabel: String? = null
) {
    val colors = TrailTheme.colors
    val fraction = TrailGeometry.fraction(steps, goal)
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val points = TrailGeometry.sample(size.width, size.height)
            if (points.isEmpty()) return@Canvas
            val lengths = TrailGeometry.cumulativeLengths(points)
            val paths = TrailGeometry.progressPaths(points, lengths, fraction)
            val marker = paths.completed.last()

            if (paths.completed.size > 1) {
                val solid = Path().apply {
                    paths.completed.forEachIndexed { index, point ->
                        if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
                    }
                }
                drawPath(
                    path = solid,
                    color = colors.trail,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }

            if (paths.remaining.size > 1) {
                val remaining = Path().apply {
                    paths.remaining.forEachIndexed { index, point ->
                        if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
                    }
                }
                drawPath(
                    path = remaining,
                    color = colors.trailRemaining,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(1.5.dp.toPx(), 6.dp.toPx())
                        )
                    )
                )
            }

            drawCircle(
                color = colors.trail,
                radius = 9.dp.toPx(),
                center = Offset(points.last().x, points.last().y),
                style = Stroke(width = 2.dp.toPx())
            )

            drawCircle(color = colors.halo, radius = 19.dp.toPx(), center = Offset(marker.x, marker.y))
            drawCircle(color = colors.trail, radius = 8.dp.toPx(), center = Offset(marker.x, marker.y))
        }
        Text(
            text = startLabel,
            style = TrailTheme.typography.caption,
            color = TrailTheme.colors.muted,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 10.dp)
        )
        Text(
            text = goalLabel ?: "0",
            style = TrailTheme.typography.caption,
            color = TrailTheme.colors.muted,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 6.dp)
        )
    }
}

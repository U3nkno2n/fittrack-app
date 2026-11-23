package com.fittrack.app.ui.trail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrailGeometryTest {
    private val width = 360f
    private val height = 196f

    @Test
    fun zeroStepsShowAnEmptyTrail() {
        assertEquals(0f, TrailGeometry.fraction(steps = 0, goal = 10_000), 0.0001f)
    }

    @Test
    fun progressNeverExceedsTheGoal() {
        assertEquals(1f, TrailGeometry.fraction(steps = 12_000, goal = 10_000), 0.0001f)
        assertEquals(1f, TrailGeometry.fraction(steps = 10_000, goal = 10_000), 0.0001f)
    }

    @Test
    fun anUnsetGoalKeepsTheTrailEmpty() {
        assertEquals(0f, TrailGeometry.fraction(steps = 5_000, goal = 0), 0.0001f)
    }

    @Test
    fun theProgressFollowsTheStepCount() {
        assertEquals(0.5f, TrailGeometry.fraction(steps = 5_000, goal = 10_000), 0.0001f)
        assertEquals(0.81f, TrailGeometry.fraction(steps = 8_100, goal = 10_000), 0.0001f)
    }

    @Test
    fun theTrailStaysInsideItsBoundaries() {
        val points = TrailGeometry.sample(width, height)
        assertTrue(points.isNotEmpty())
        points.forEach { point ->
            assertTrue("x out of bounds: ${point.x}", point.x in 0f..width)
            assertTrue("y out of bounds: ${point.y}", point.y in 0f..height)
        }
    }

    @Test
    fun theTrailStartsAtTheZeroMarkerAndEndsAtTheGoalMarker() {
        val points = TrailGeometry.sample(width, height)
        assertEquals(TrailGeometry.START_X * width, points.first().x, 0.01f)
        assertEquals(TrailGeometry.GOAL_X * width, points.last().x, 0.01f)
    }

    @Test
    fun theMarkerSitsAtTheStartWhenNothingIsTracked() {
        val points = TrailGeometry.sample(width, height)
        val lengths = TrailGeometry.cumulativeLengths(points)
        val marker = TrailGeometry.pointAtFraction(points, lengths, 0f)
        assertEquals(points.first().x, marker.x, 0.01f)
        assertEquals(points.first().y, marker.y, 0.01f)
    }

    @Test
    fun theMarkerReachesTheGoalWhenTheGoalIsMet() {
        val points = TrailGeometry.sample(width, height)
        val lengths = TrailGeometry.cumulativeLengths(points)
        val marker = TrailGeometry.pointAtFraction(points, lengths, 1f)
        assertEquals(points.last().x, marker.x, 0.01f)
        assertEquals(points.last().y, marker.y, 0.01f)
    }

    @Test
    fun theMarkerAdvancesAlongTheTrailAsProgressGrows() {
        val points = TrailGeometry.sample(width, height)
        val lengths = TrailGeometry.cumulativeLengths(points)
        val total = TrailGeometry.totalLength(lengths)
        var previousDistance = -1f
        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { fraction ->
            val marker = TrailGeometry.pointAtFraction(points, lengths, fraction)
            val nearest = points.indices.minByOrNull { index ->
                val point = points[index]
                val dx = point.x - marker.x
                val dy = point.y - marker.y
                dx * dx + dy * dy
            } ?: 0
            val distance = lengths[nearest]
            assertTrue("marker did not advance at $fraction", distance > previousDistance)
            previousDistance = distance
        }
        assertTrue(total > 0f)
    }

    @Test
    fun zeroProgressCompletesNoTrailSegments() {
        val points = TrailGeometry.sample(width, height)
        val lengths = TrailGeometry.cumulativeLengths(points)

        val paths = TrailGeometry.progressPaths(points, lengths, fraction = 0f)

        assertEquals(1, paths.completed.size)
        assertEquals(points.first(), paths.completed.first())
        assertEquals(points.first(), paths.remaining.first())
        assertEquals(points.last(), paths.remaining.last())
    }

    @Test
    fun partialProgressSplitsAtTheMarkerBoundary() {
        val points = TrailGeometry.sample(width, height)
        val lengths = TrailGeometry.cumulativeLengths(points)
        val fraction = 0.37f
        val target = TrailGeometry.totalLength(lengths) * fraction
        val marker = TrailGeometry.pointAtFraction(points, lengths, fraction)

        val paths = TrailGeometry.progressPaths(points, lengths, fraction)

        assertTrue(paths.completed.size > 1)
        assertEquals(marker, paths.completed.last())
        assertEquals(marker, paths.remaining.first())
        assertEquals(points.last(), paths.remaining.last())
        val firstRemainingSample = points.indices.first { lengths[it] >= target }
        val expectedBoundary = if (points[firstRemainingSample] == marker) {
            points[firstRemainingSample + 1]
        } else {
            points[firstRemainingSample]
        }
        assertEquals(expectedBoundary, paths.remaining[1])
    }

    @Test
    fun completedProgressEndsAtTheGoalWithoutExceedingIt() {
        val points = TrailGeometry.sample(width, height)
        val lengths = TrailGeometry.cumulativeLengths(points)

        val paths = TrailGeometry.progressPaths(points, lengths, fraction = 1f)

        assertEquals(points, paths.completed)
        assertEquals(points.last(), paths.completed.last())
        assertTrue(paths.remaining.isEmpty())
    }
}

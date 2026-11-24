package com.fittrack.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningTimelineTest {
    @Test
    fun theOpeningLastsBetweenOneAndAHalfAndTwoSeconds() {
        assertTrue(
            "opening was ${OpeningTimeline.TOTAL_DURATION_MS}ms",
            OpeningTimeline.TOTAL_DURATION_MS in 1_500L..2_000L
        )
    }

    @Test
    fun nothingHasHappenedAtTheFirstFrame() {
        assertEquals(0f, OpeningTimeline.appearAlpha(0L), 0.0001f)
        assertEquals(0f, OpeningTimeline.bladeExtension(0L), 0.0001f)
        assertEquals(0f, OpeningTimeline.openProgress(0L), 0.0001f)
        assertFalse(OpeningTimeline.isFinished(0L))
    }

    @Test
    fun theSwordIsFullyVisibleBeforeItStartsFading() {
        assertEquals(1f, OpeningTimeline.appearAlpha(OpeningTimeline.APPEAR_END_MS), 0.0001f)
        assertEquals(1f, OpeningTimeline.swordAlpha(OpeningTimeline.APPEAR_END_MS), 0.0001f)
    }

    @Test
    fun theBladeIsFullyDrawnWhenTheScreenStartsOpening() {
        assertEquals(
            1f,
            OpeningTimeline.bladeExtension(OpeningTimeline.OPEN_START_MS),
            0.0001f
        )
    }

    @Test
    fun theSwordIsGoneBeforeTheScreenOpens() {
        assertEquals(
            0f,
            OpeningTimeline.swordAlpha(OpeningTimeline.OPEN_START_MS),
            0.0001f
        )
    }

    @Test
    fun theScreenIsFullyOpenAtTheEnd() {
        assertEquals(1f, OpeningTimeline.openProgress(OpeningTimeline.TOTAL_DURATION_MS), 0.0001f)
        assertTrue(OpeningTimeline.isFinished(OpeningTimeline.TOTAL_DURATION_MS))
    }

    @Test
    fun theBladeIsNotDrawnBeforeItsSlideBegins() {
        assertEquals(0f, OpeningTimeline.bladeExtension(OpeningTimeline.DRAW_START_MS), 0.0001f)
    }

    @Test
    fun theScreenDoesNotOpenBeforeItsMoment() {
        assertEquals(0f, OpeningTimeline.openProgress(OpeningTimeline.OPEN_START_MS - 1L), 0.0001f)
    }

    @Test
    fun everyStageOnlyMovesForward() {
        var lastExtension = -1f
        var lastOpening = -1f
        var elapsed = 0L
        while (elapsed <= OpeningTimeline.TOTAL_DURATION_MS) {
            val extension = OpeningTimeline.bladeExtension(elapsed)
            val opening = OpeningTimeline.openProgress(elapsed)
            assertTrue("extension went backwards at ${elapsed}ms", extension >= lastExtension)
            assertTrue("opening went backwards at ${elapsed}ms", opening >= lastOpening)
            lastExtension = extension
            lastOpening = opening
            elapsed += 16L
        }
    }

    @Test
    fun theSwordFadesInBeforeItFadesOut() {
        var lastAlpha = -1f
        var elapsed = 0L
        while (elapsed <= OpeningTimeline.APPEAR_END_MS) {
            val alpha = OpeningTimeline.swordAlpha(elapsed)
            assertTrue("alpha went backwards at ${elapsed}ms", alpha >= lastAlpha)
            lastAlpha = alpha
            elapsed += 16L
        }
        assertEquals(1f, lastAlpha, 0.0001f)
    }

    @Test
    fun theSwordOnlyFadesAwayAfterItHasAppeared() {
        var lastAlpha = 2f
        var elapsed = OpeningTimeline.SWORD_FADE_OUT_START_MS
        while (elapsed <= OpeningTimeline.TOTAL_DURATION_MS) {
            val alpha = OpeningTimeline.swordAlpha(elapsed)
            assertTrue("alpha rose again at ${elapsed}ms", alpha <= lastAlpha)
            lastAlpha = alpha
            elapsed += 16L
        }
        assertEquals(0f, lastAlpha, 0.0001f)
    }
}

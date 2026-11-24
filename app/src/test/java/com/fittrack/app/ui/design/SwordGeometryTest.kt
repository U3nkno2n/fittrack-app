package com.fittrack.app.ui.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwordGeometryTest {
    @Test
    fun theArtworkFitsInsideItsOwnCanvas() {
        assertTrue(SwordGeometry.GUARD_HALF_WIDTH < SwordGeometry.CANVAS_WIDTH / 2f)
        assertTrue(SwordGeometry.TIP <= SwordGeometry.VIEW_BOTTOM)
        assertTrue(SwordGeometry.POMMEL_TOP >= SwordGeometry.VIEW_TOP)
    }

    @Test
    fun theDrawnSwordStaysInsideTheCanvas() {
        assertTrue(SwordGeometry.hiltTopAt(1f) >= SwordGeometry.VIEW_TOP)
        assertTrue(SwordGeometry.hiltTopAt(0f) >= SwordGeometry.VIEW_TOP)
    }

    @Test
    fun theBladeIsHiddenWhileTheSwordIsSheathed() {
        assertTrue(
            "the blade must start below the scabbard mouth",
            SwordGeometry.BLADE_ROOT >= SwordGeometry.MOUTH_TOP
        )
    }

    @Test
    fun theRevealedBladeMatchesTheTravelOfTheSword() {
        assertEquals(0f, SwordGeometry.bladeTravel(0f), 0.0001f)
        assertEquals(SwordGeometry.DRAW_TRAVEL, SwordGeometry.bladeTravel(1f), 0.0001f)
        assertEquals(
            SwordGeometry.DRAW_TRAVEL,
            SwordGeometry.MOUTH_TOP - SwordGeometry.bladeRootAt(1f),
            0.0001f
        )
        assertEquals(
            0f,
            SwordGeometry.MOUTH_TOP - SwordGeometry.bladeRootAt(0f),
            0.0001f
        )
    }

    @Test
    fun theTravelIsEnoughToShowABladeAndSmallEnoughToStayCalm() {
        assertTrue(SwordGeometry.DRAW_TRAVEL > 0.20f)
        assertTrue(SwordGeometry.DRAW_TRAVEL < 0.40f)
    }

    @Test
    fun theGuardKeepsTheProportionsOfTheReference() {
        val guardWidth = SwordGeometry.GUARD_HALF_WIDTH * 2f
        assertEquals(0.283f, guardWidth, 0.01f)
    }

    @Test
    fun theScabbardKeepsTheProportionsOfTheReference() {
        val mouthWidth = SwordGeometry.MOUTH_HALF_WIDTH * 2f
        assertEquals(0.106f, mouthWidth, 0.01f)
    }

    @Test
    fun theCoordinatesMapOntoTheCanvas() {
        assertEquals(0f, SwordGeometry.mapY(SwordGeometry.VIEW_TOP, 1f), 0.0001f)
        assertEquals(
            SwordGeometry.CANVAS_HEIGHT,
            SwordGeometry.mapY(SwordGeometry.VIEW_BOTTOM, 1f),
            0.0001f
        )
        assertEquals(50f, SwordGeometry.mapX(0f, centerX = 50f, unit = 10f), 0.0001f)
        assertEquals(60f, SwordGeometry.mapX(1f, centerX = 50f, unit = 10f), 0.0001f)
    }

    @Test
    fun theArtworkKeepsAThinSilhouette() {
        val aspect = SwordGeometry.CANVAS_WIDTH / SwordGeometry.CANVAS_HEIGHT
        assertTrue("aspect was $aspect", aspect < 0.3f)
        assertTrue("aspect was $aspect", aspect > 0.2f)
    }
}

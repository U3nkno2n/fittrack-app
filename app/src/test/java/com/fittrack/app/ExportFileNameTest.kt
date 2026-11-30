package com.fittrack.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The name of the exported plan file.
 *
 * A plan name is written by the user, so it may hold characters that a file name must not
 * contain. The file picker would refuse such a name, so the name is cleaned before it is used.
 */
class ExportFileNameTest {

    @Test
    fun aPlainNameKeepsItsName() {
        assertEquals("Push Pull.json", exportFileName("Push Pull"))
    }

    @Test
    fun aSlashInTheNameIsReplaced() {
        val name = exportFileName("Push / Pull")

        assertFalse(name.contains("/"))
        assertEquals("Push - Pull.json", name)
    }

    @Test
    fun everyForbiddenCharacterIsReplaced() {
        val name = exportFileName("A/B\\C:D*E?F\"G<H>I|J")

        assertEquals("A-B-C-D-E-F-G-H-I-J.json", name)
    }

    @Test
    fun aNameWithOnlyForbiddenCharactersFallsBackToTheDefault() {
        assertEquals("fittrack-plan.json", exportFileName("///"))
        assertEquals("fittrack-plan.json", exportFileName("   "))
        assertEquals("fittrack-plan.json", exportFileName(""))
    }

    @Test
    fun aLongNameIsShortened() {
        val name = exportFileName("a".repeat(200))

        assertEquals(65, name.length)
        assertEquals("a".repeat(60) + ".json", name)
    }

    @Test
    fun aNameKeepsItsDotsInside() {
        assertEquals("v1.2 plan.json", exportFileName("v1.2 plan"))
    }
}

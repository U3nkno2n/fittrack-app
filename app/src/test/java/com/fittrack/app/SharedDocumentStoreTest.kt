package com.fittrack.app

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * The import and export route of a workout plan.
 *
 * The shared document is read into memory, so a file that is too large is refused before it can
 * exhaust the memory of the app, and only the file types that can hold a plan are accepted.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SharedDocumentStoreTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val shadowResolver = Shadows.shadowOf(context.contentResolver)

    @Before
    fun setUp() {
        SharedDocumentStore.pendingDocuments().forEach { request ->
            request.document?.let { SharedDocumentStore.consume(request.id) }
        }
    }

    private fun streamOf(text: String): ByteArrayInputStream = ByteArrayInputStream(text.toByteArray())

    @Test
    fun aSupportedFileTypeIsAccepted() {
        assertTrue(isSupportedWorkoutDocument("application/json"))
        assertTrue(isSupportedWorkoutDocument("text/json"))
        assertTrue(isSupportedWorkoutDocument("text/plain"))
        assertTrue(isSupportedWorkoutDocument("application/octet-stream"))
    }

    @Test
    fun aFileTypeWithoutACharsetParameterIsAccepted() {
        assertTrue(isSupportedWorkoutDocument("application/json; charset=utf-8"))
        assertTrue(isSupportedWorkoutDocument("APPLICATION/JSON"))
    }

    @Test
    fun anUnsupportedFileTypeIsRefused() {
        assertFalse(isSupportedWorkoutDocument("image/png"))
        assertFalse(isSupportedWorkoutDocument("application/pdf"))
        assertFalse(isSupportedWorkoutDocument("text/csv"))
    }

    @Test
    fun aDocumentWithoutAFileTypeIsAccepted() {
        assertTrue(isSupportedWorkoutDocument(null))
    }

    @Test
    fun aSharedStreamIsExtractedFromTheIntent() {
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
        }

        val result = extractSharedIntent(intent)

        assertTrue(result is SharedIntent.Document)
        assertEquals(uri, (result as SharedIntent.Document).document.uri)
        assertEquals("application/json", result.document.mimeType)
    }

    @Test
    fun aSharedFileIsExtractedFromTheIntentData() {
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        val intent = Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, "application/json") }

        val result = extractSharedIntent(intent)

        assertTrue(result is SharedIntent.Document)
        assertEquals(uri, (result as SharedIntent.Document).document.uri)
        assertEquals("application/json", result.document.mimeType)
    }

    @Test
    fun aShareIntentWithoutAFileIsReported() {
        val intent = Intent(Intent.ACTION_SEND).apply { type = "application/json" }

        assertEquals(SharedIntent.MissingFile, extractSharedIntent(intent))
        assertNull(extractSharedDocument(intent))
    }

    @Test
    fun anIntentThatIsNotAShareIsIgnored() {
        assertEquals(SharedIntent.NotShared, extractSharedIntent(Intent(Intent.ACTION_MAIN)))
        assertEquals(SharedIntent.NotShared, extractSharedIntent(null))
    }

    @Test
    fun anIntentThatWasAlreadyHandledIsIgnored() {
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(EXTRA_SHARED_HANDLED, true)
        }

        assertEquals(SharedIntent.NotShared, extractSharedIntent(intent))
    }

    @Test
    fun aDocumentIsReadFromItsUri() {
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        shadowResolver.registerInputStream(uri, streamOf("{\"format\":\"fittrack-workout\"}"))

        val text = context.readDocument(uri)

        assertEquals("{\"format\":\"fittrack-workout\"}", text)
    }

    @Test
    fun aDocumentThatIsTooLargeIsRefused() {
        val uri = Uri.parse("content://com.fittrack.app/big.json")
        val bytes = ByteArray(com.fittrack.app.domain.WorkoutPlanRules.MAX_FILE_BYTES + 1)
        shadowResolver.registerInputStream(uri, ByteArrayInputStream(bytes))

        assertNull(context.readDocument(uri))
    }

    @Test
    fun aDocumentThatCannotBeReadIsRefused() {
        val uri = Uri.parse("content://com.fittrack.app/missing.json")

        assertNull(context.readDocument(uri))
    }

    @Test
    fun aDocumentIsWrittenIntoTheFileOfTheUser() {
        val uri = Uri.parse("content://com.fittrack.app/export.json")
        val target = ByteArrayOutputStream()
        shadowResolver.registerOutputStream(uri, target)

        val written = context.writeDocument(uri, "{\"format\":\"fittrack-workout\"}")

        assertTrue(written)
        assertEquals("{\"format\":\"fittrack-workout\"}", target.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun aDocumentThatCannotBeWrittenIsReported() {
        val uri = Uri.parse("content://com.fittrack.app/export.json")

        assertFalse(context.writeDocument(uri, "{}"))
    }

    @Test
    fun aSharedDocumentWaitsInTheQueueUntilItIsConsumed() {
        val uri = Uri.parse("content://com.fittrack.app/plan.json")

        SharedDocumentStore.publish(uri, "application/json")
        val request = SharedDocumentStore.pendingDocuments().last()

        assertTrue(SharedDocumentStore.contains(uri))
        assertEquals(uri, request.document?.uri)

        SharedDocumentStore.consume(request.id)

        assertFalse(SharedDocumentStore.contains(uri))
        assertTrue(SharedDocumentStore.pendingDocuments().none { it.id == request.id })
    }

    @Test
    fun aShareWithoutAFileIsReportedToTheQueue() {
        SharedDocumentStore.publishMissingFile()

        val request = SharedDocumentStore.pendingDocuments().last()

        assertNull(request.document)
    }

    @Test
    fun aRestoredDocumentIsNotAddedTwice() {
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        SharedDocumentStore.publish(uri, "application/json")
        val request = SharedDocumentStore.pendingDocuments().last()

        SharedDocumentStore.restore(listOf(request))

        assertEquals(1, SharedDocumentStore.pendingDocuments().count { it.document?.uri == uri })
    }

    @Test
    fun aRestoredDocumentIsImportedAfterARecreation() {
        val uri = Uri.parse("content://com.fittrack.app/plan.json")
        val request = SharedIntentRequest(99L, SharedDocument(uri, "application/json"))

        SharedDocumentStore.restore(listOf(request))

        val restored = SharedDocumentStore.pendingDocuments().firstOrNull { it.document?.uri == uri }
        assertNotNull(restored)
        assertNotNull(restored?.document?.mimeType)
    }
}

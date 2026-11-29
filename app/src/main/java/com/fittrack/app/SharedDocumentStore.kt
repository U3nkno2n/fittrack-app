package com.fittrack.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import com.fittrack.app.domain.WorkoutPlanRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The documents that Android shared with FitTrack.
 *
 * The share intent is delivered to the activity, the document is kept here until the import
 * workflow reads it, and it is then removed. Several documents are kept in a queue, so a document
 * that arrives while another one is being read is never lost.
 */
object SharedDocumentStore {
    private var counter = 0L

    private val pending = MutableStateFlow<List<SharedIntentRequest>>(emptyList())
    val requests: StateFlow<List<SharedIntentRequest>> = pending.asStateFlow()

    fun publish(uri: Uri, mimeType: String?) {
        counter += 1
        val request = SharedIntentRequest(counter, SharedDocument(uri, mimeType))
        pending.value = pending.value + request
    }

    /** Reports a share intent that did not carry a file at all. */
    fun publishMissingFile() {
        counter += 1
        val request = SharedIntentRequest(counter, null)
        pending.value = pending.value + request
    }

    /** Removes a request once it was handled. A newer request is never removed by mistake. */
    fun consume(id: Long) {
        pending.value = pending.value.filterNot { it.id == id }
    }

    /** True when the document is already waiting in the queue. */
    fun contains(uri: Uri): Boolean = pending.value.any { it.document?.uri == uri }

    /**
     * Puts the documents of a recreated activity back into the queue.
     *
     * A document that is already waiting is not added a second time, so a rotation never imports
     * the same file twice.
     */
    fun restore(requests: List<SharedIntentRequest>) {
        val known = pending.value.mapNotNull { it.document?.uri }.toSet()
        val restored = requests.filter { request ->
            request.document == null || request.document.uri !in known
        }
        if (restored.isEmpty()) return
        counter += restored.size
        pending.value = pending.value + restored.mapIndexed { index, request ->
            request.copy(id = counter - restored.size + index + 1)
        }
    }

    /** The documents that are waiting, for the state of a recreated activity. */
    fun pendingDocuments(): List<SharedIntentRequest> = pending.value
}

/** One request of the share route. A null document means that the intent carried no file. */
data class SharedIntentRequest(val id: Long, val document: SharedDocument?)

data class SharedDocument(val uri: Uri, val mimeType: String?)

/**
 * Extracts the shared document of an intent.
 *
 * `ACTION_SEND` carries the file as an extra stream, `ACTION_VIEW` carries it as the intent
 * data. Both are handled, and a missing attachment is reported instead of being ignored.
 */
internal fun extractSharedDocument(intent: Intent?): SharedDocument? =
    when (val result = extractSharedIntent(intent)) {
        is SharedIntent.Document -> result.document
        SharedIntent.NotShared, SharedIntent.MissingFile -> null
    }

/** The complete result of a share intent, so that a missing file can be reported. */
internal sealed interface SharedIntent {
    /** The intent was not a share intent. */
    data object NotShared : SharedIntent

    /** The intent carried a file. */
    data class Document(val document: SharedDocument) : SharedIntent

    /** The intent was a share intent but carried no file. */
    data object MissingFile : SharedIntent
}

/** Marks an intent whose shared payload was already read. */
internal const val EXTRA_SHARED_HANDLED = "com.fittrack.app.SHARED_PAYLOAD_HANDLED"

internal fun extractSharedIntent(intent: Intent?): SharedIntent {
    if (intent == null) return SharedIntent.NotShared
    if (intent.getBooleanExtra(EXTRA_SHARED_HANDLED, false)) return SharedIntent.NotShared
    return when (intent.action) {
        Intent.ACTION_SEND -> {
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            if (uri != null) {
                SharedIntent.Document(SharedDocument(uri, intent.type))
            } else {
                SharedIntent.MissingFile
            }
        }

        Intent.ACTION_VIEW -> {
            val uri = intent.data
            if (uri != null) {
                SharedIntent.Document(SharedDocument(uri, intent.type))
            } else {
                SharedIntent.MissingFile
            }
        }

        else -> SharedIntent.NotShared
    }
}

/**
 * The file types that can hold a workout plan.
 *
 * The same list is used by the file picker, by the runtime check of a shared document and by the
 * intent filters of the manifest, so the app never accepts a file that it cannot read.
 */
internal val SUPPORTED_WORKOUT_MIME_TYPES = arrayOf(
    "application/json",
    "text/json",
    "text/plain",
    "application/octet-stream"
)

/**
 * Checks whether a shared file can be a workout plan.
 *
 * The content is validated later, so this only rejects file types that can never hold a plan.
 */
internal fun isSupportedWorkoutDocument(mimeType: String?): Boolean {
    if (mimeType == null) return true
    val normalized = mimeType.lowercase().substringBefore(';').trim()
    return normalized in SUPPORTED_WORKOUT_MIME_TYPES
}

/**
 * Reads a document into memory.
 *
 * A document that is larger than the supported maximum is refused before it is read, so a huge
 * file can never exhaust the memory of the app.
 */
internal fun Context.readDocument(uri: Uri): String? = try {
    contentResolver.openInputStream(uri)?.use { stream ->
        val buffer = ByteArray(WorkoutPlanRules.MAX_FILE_BYTES + 1)
        var total = 0
        while (total < buffer.size) {
            val read = stream.read(buffer, total, buffer.size - total)
            if (read <= 0) break
            total += read
        }
        if (total > WorkoutPlanRules.MAX_FILE_BYTES) null else String(buffer, 0, total, Charsets.UTF_8)
    }
} catch (error: Exception) {
    Log.w("FitTrack", "The document could not be read", error)
    null
}

/** The name of a document, for the list of the pending submissions. */
internal fun Context.displayNameOf(uri: Uri): String? = try {
    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
    }
} catch (error: Exception) {
    null
}

/**
 * Writes a document into a file that the user chose.
 *
 * The write happens in the file that the system file picker returned, so the user decides where
 * the plan is stored.
 */
internal fun Context.writeDocument(uri: Uri, text: String): Boolean = try {
    contentResolver.openOutputStream(uri, "wt")?.use { stream ->
        stream.write(text.toByteArray(Charsets.UTF_8))
        stream.flush()
        true
    } ?: false
} catch (error: Exception) {
    Log.w("FitTrack", "The document could not be written", error)
    false
}

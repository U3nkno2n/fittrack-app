package com.fittrack.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The documents that Android shared with FitTrack.
 *
 * The share intent is delivered to the activity, the document is kept here until the Compose
 * layer reads it, and it is then handed to the shared submission pipeline. Several documents are
 * kept in a queue, so a document that arrives while another one is being read is never lost.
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
 * Checks whether a shared file can be a workout plan.
 *
 * The content is validated later, so this only rejects file types that can never hold a plan.
 */
internal fun isSupportedWorkoutDocument(mimeType: String?): Boolean {
    if (mimeType == null) return true
    val normalized = mimeType.lowercase().substringBefore(';').trim()
    return normalized in setOf(
        "application/json",
        "text/json",
        "application/x-json",
        "text/plain",
        "application/octet-stream"
    )
}

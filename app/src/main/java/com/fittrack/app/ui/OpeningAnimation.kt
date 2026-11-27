package com.fittrack.app.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.fittrack.app.ui.design.SwordArtwork
import kotlin.math.min

@Composable
fun OpeningAnimation(
    play: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val animationsEnabled = remember { MotionPreference.animationsEnabled(context) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var finished by remember { mutableStateOf(!play || !animationsEnabled) }

    LaunchedEffect(play, animationsEnabled) {
        if (!play || !animationsEnabled) return@LaunchedEffect
        val startNanos = withFrameNanos { it }
        while (true) {
            val nowNanos = withFrameNanos { it }
            elapsedMs = ((nowNanos - startNanos) / 1_000_000L)
                .coerceAtMost(OpeningTimeline.TOTAL_DURATION_MS)
            if (OpeningTimeline.isFinished(elapsedMs)) {
                finished = true
                break
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        finished = true
    }

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (finished) {
                        Modifier
                    } else {
                        Modifier.clipToOpening(elapsedMs)
                    }
                )
        ) {
            content()
        }

        if (!finished) {
            SwordOverlay(elapsedMs = elapsedMs, onSkip = { finished = true })
        }
    }
}

@Composable
private fun SwordOverlay(elapsedMs: Long, onSkip: () -> Unit) {
    val alpha = OpeningTimeline.swordAlpha(elapsedMs)
    val appear = OpeningTimeline.appearAlpha(elapsedMs)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { onSkip() } }
            .clearAndSetSemantics { },
        contentAlignment = Alignment.Center
    ) {
        SwordArtwork(
            bladeExtension = OpeningTimeline.bladeExtension(elapsedMs),
            modifier = Modifier
                .size(ARTWORK_SIZE)
                .graphicsLayer {
                    this.alpha = alpha
                    val scale = 0.96f + 0.04f * appear
                    scaleX = scale
                    scaleY = scale
                }
        )
    }
}

private fun Modifier.clipToOpening(elapsedMs: Long): Modifier = drawWithContent {
    val progress = OpeningTimeline.openProgress(elapsedMs)
    if (progress >= 1f) {
        drawContent()
        return@drawWithContent
    }
    val width = size.width * progress
    val height = size.height * progress
    val radius = min(width, height) / 2f * (1f - progress)
    val opening = Path().apply {
        addRoundRect(
            RoundRect(
                left = (size.width - width) / 2f,
                top = (size.height - height) / 2f,
                right = (size.width + width) / 2f,
                bottom = (size.height + height) / 2f,
                topLeftCornerRadius = CornerRadius(radius),
                topRightCornerRadius = CornerRadius(radius),
                bottomRightCornerRadius = CornerRadius(radius),
                bottomLeftCornerRadius = CornerRadius(radius)
            )
        )
    }
    clipPath(opening) { this@drawWithContent.drawContent() }
}

private val ARTWORK_SIZE = 260.dp

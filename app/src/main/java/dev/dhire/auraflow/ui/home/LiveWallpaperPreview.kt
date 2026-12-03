package dev.dhire.auraflow.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.PlaybackSnapshot
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.wallpaper.AuraFlowRenderer

@Composable
fun LiveWallpaperPreview(
    snapshot: PlaybackSnapshot,
    lyrics: LyricPayload?,
    settings: WallpaperSettings,
    previewLockscreen: Boolean,
    onSwipeStyle: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val renderer = remember { AuraFlowRenderer() }
    var frameTick by remember { mutableLongStateOf(0L) }
    var lastDeltaSec by remember { mutableFloatStateOf(0.016f) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var prevNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (prevNanos != 0L) {
                    lastDeltaSec = ((now - prevNanos) / 1_000_000_000f).coerceIn(0.004f, 0.1f)
                }
                prevNanos = now
                frameTick = now
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (size.width > 0 && size.height > 0) {
                        renderer.triggerTouchRipple(
                            offset.x / size.width.toFloat(),
                            offset.y / size.height.toFloat()
                        )
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragAccum > 75f) onSwipeStyle(-1)
                        else if (dragAccum < -75f) onSwipeStyle(1)
                        dragAccum = 0f
                    },
                    onDragCancel = { dragAccum = 0f }
                ) { _, dragAmount ->
                    dragAccum += dragAmount
                }
            }
    ) {
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick
        drawIntoCanvas { composeCanvas ->
            renderer.render(
                canvas = composeCanvas.nativeCanvas,
                width = size.width.toInt(),
                height = size.height.toInt(),
                snapshot = snapshot,
                lyrics = lyrics,
                settings = settings,
                isLockscreen = previewLockscreen,
                dtSeconds = lastDeltaSec
            )
        }
    }
}

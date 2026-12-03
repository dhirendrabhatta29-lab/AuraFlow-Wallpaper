package dev.dhire.auraflow.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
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
import kotlin.math.abs

@Composable
fun LiveWallpaperPreview(
    snapshot: PlaybackSnapshot,
    lyrics: LyricPayload?,
    settings: WallpaperSettings,
    previewLockscreen: Boolean,
    onSwipeStyle: (Int) -> Unit,
    onUpdateLyricsAnchor: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val renderer = remember { AuraFlowRenderer() }
    var frameTick by remember { mutableLongStateOf(0L) }
    var lastDeltaSec by remember { mutableFloatStateOf(0.016f) }

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var draggingLyrics by remember { mutableStateOf(false) }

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
            .pointerInput(previewLockscreen, settings.lyricsVerticalAnchor) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        dragX = 0f
                        dragY = 0f
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val anchorY = h * settings.lyricsVerticalAnchor
                        draggingLyrics = previewLockscreen &&
                            settings.enableLockscreenLyrics &&
                            abs(startOffset.y - anchorY) <= h * 0.15f
                    },
                    onDragEnd = {
                        if (!draggingLyrics && abs(dragX) > 75f && abs(dragX) > abs(dragY)) {
                            onSwipeStyle(if (dragX > 0f) -1 else 1)
                        }
                        dragX = 0f
                        dragY = 0f
                        draggingLyrics = false
                    },
                    onDragCancel = {
                        dragX = 0f
                        dragY = 0f
                        draggingLyrics = false
                    }
                ) { change, dragAmount ->
                    change.consume()
                    dragX += dragAmount.x
                    dragY += dragAmount.y
                    if (draggingLyrics && size.height > 0) {
                        val deltaFraction = dragAmount.y / size.height.toFloat()
                        onUpdateLyricsAnchor((settings.lyricsVerticalAnchor + deltaFraction).coerceIn(0.28f, 0.84f))
                    }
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

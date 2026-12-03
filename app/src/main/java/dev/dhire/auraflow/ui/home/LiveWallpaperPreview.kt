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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import dev.dhire.auraflow.domain.model.CalendarEventInfo
import dev.dhire.auraflow.domain.model.HealthStatsInfo
import dev.dhire.auraflow.domain.model.LockscreenClockStyle
import dev.dhire.auraflow.domain.model.LyricPayload
import dev.dhire.auraflow.domain.model.PlaybackSnapshot
import dev.dhire.auraflow.domain.model.WallpaperSettings
import dev.dhire.auraflow.ui.components.AuraHaptics
import dev.dhire.auraflow.wallpaper.AuraFlowRenderer
import kotlin.math.abs
import kotlin.math.hypot

private enum class DragTarget { NONE, CLOCK, CALENDAR, STATS, LYRICS, DISC }

@Composable
fun LiveWallpaperPreview(
    snapshot: PlaybackSnapshot,
    lyrics: LyricPayload?,
    settings: WallpaperSettings,
    nextEvent: CalendarEventInfo?,
    healthStats: HealthStatsInfo,
    previewLockscreen: Boolean,
    onSwipeStyle: (Int) -> Unit,
    onUpdateSettings: ((WallpaperSettings) -> WallpaperSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val renderer = remember { AuraFlowRenderer(context) }

    val frameTickState = remember { mutableLongStateOf(0L) }
    var lastDeltaSec by remember { mutableFloatStateOf(0.016f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var activeTarget by remember { mutableStateOf(DragTarget.NONE) }

    LaunchedEffect(Unit) {
        var prevNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (prevNanos != 0L) {
                    lastDeltaSec = ((now - prevNanos) / 1_000_000_000f).coerceIn(0.004f, 0.1f)
                }
                prevNanos = now
                frameTickState.longValue = now
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { }
            .pointerInput(settings.enableHaptics) {
                detectTapGestures { offset ->
                    if (size.width > 0 && size.height > 0) {
                        AuraHaptics.tick(view, settings.enableHaptics)
                        renderer.triggerTouchRipple(offset.x / size.width.toFloat(), offset.y / size.height.toFloat())
                    }
                }
            }
            .pointerInput(previewLockscreen, settings) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        dragX = 0f; dragY = 0f
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val nx = startOffset.x / w
                        val ny = startOffset.y / h

                        val candidates = mutableListOf<Pair<DragTarget, Float>>()
                        val discVisible = settings.enableRotatingDisc && (if (previewLockscreen) settings.discShowOnLockscreen else settings.discShowOnHome)
                        if (discVisible) {
                            candidates.add(DragTarget.DISC to hypot(nx - settings.discAnchorX, ny - settings.discAnchorY))
                        }
                        if (previewLockscreen) {
                            if (settings.enableLockscreenLyrics) {
                                candidates.add(DragTarget.LYRICS to hypot(nx - settings.lyricsAnchorX, ny - settings.lyricsVerticalAnchor))
                            }
                            if (settings.lockscreenClockStyle != LockscreenClockStyle.NONE) {
                                candidates.add(DragTarget.CLOCK to hypot(nx - settings.clockAnchorX, ny - settings.clockAnchorY))
                            }
                            if (settings.enableCalendarWidget) {
                                candidates.add(DragTarget.CALENDAR to hypot(nx - settings.calendarAnchorX, ny - settings.calendarAnchorY))
                            }
                            if (settings.enableWatchStats) {
                                candidates.add(DragTarget.STATS to hypot(nx - settings.statsAnchorX, ny - settings.statsAnchorY))
                            }
                        }
                        val nearest = candidates.minByOrNull { it.second }
                        activeTarget = if (nearest != null && nearest.second <= 0.16f) {
                            AuraHaptics.click(view, settings.enableHaptics)
                            nearest.first
                        } else DragTarget.NONE
                    },
                    onDragEnd = {
                        if (activeTarget == DragTarget.NONE && abs(dragX) > 75f && abs(dragX) > abs(dragY)) {
                            AuraHaptics.click(view, settings.enableHaptics)
                            onSwipeStyle(if (dragX > 0f) -1 else 1)
                        }
                        dragX = 0f; dragY = 0f; activeTarget = DragTarget.NONE
                    },
                    onDragCancel = { dragX = 0f; dragY = 0f; activeTarget = DragTarget.NONE }
                ) { change, dragAmount ->
                    change.consume()
                    dragX += dragAmount.x; dragY += dragAmount.y
                    if (activeTarget != DragTarget.NONE && size.width > 0 && size.height > 0) {
                        val dx = dragAmount.x / size.width.toFloat()
                        val dy = dragAmount.y / size.height.toFloat()
                        when (activeTarget) {
                            DragTarget.DISC -> onUpdateSettings {
                                it.copy(discAnchorX = (it.discAnchorX + dx).coerceIn(0.10f, 0.90f), discAnchorY = (it.discAnchorY + dy).coerceIn(0.12f, 0.90f))
                            }
                            DragTarget.LYRICS -> onUpdateSettings {
                                it.copy(lyricsAnchorX = (it.lyricsAnchorX + dx).coerceIn(0.18f, 0.82f), lyricsVerticalAnchor = (it.lyricsVerticalAnchor + dy).coerceIn(0.22f, 0.88f))
                            }
                            DragTarget.CLOCK -> onUpdateSettings {
                                it.copy(clockAnchorX = (it.clockAnchorX + dx).coerceIn(0.18f, 0.82f), clockAnchorY = (it.clockAnchorY + dy).coerceIn(0.12f, 0.82f))
                            }
                            DragTarget.CALENDAR -> onUpdateSettings {
                                it.copy(calendarAnchorX = (it.calendarAnchorX + dx).coerceIn(0.18f, 0.82f), calendarAnchorY = (it.calendarAnchorY + dy).coerceIn(0.14f, 0.88f))
                            }
                            DragTarget.STATS -> onUpdateSettings {
                                it.copy(statsAnchorX = (it.statsAnchorX + dx).coerceIn(0.18f, 0.82f), statsAnchorY = (it.statsAnchorY + dy).coerceIn(0.14f, 0.88f))
                            }
                            DragTarget.NONE -> Unit
                        }
                    }
                }
            }
    ) {
        // Read inside draw scope only -> zero layout recomposition!
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTickState.longValue
        drawIntoCanvas { composeCanvas ->
            renderer.render(
                canvas = composeCanvas.nativeCanvas,
                width = size.width.toInt(),
                height = size.height.toInt(),
                snapshot = snapshot,
                lyrics = lyrics,
                settings = settings,
                isLockscreen = previewLockscreen,
                dtSeconds = lastDeltaSec,
                nextEvent = nextEvent,
                healthStats = healthStats
            )
        }
    }
}

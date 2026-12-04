package dev.dhire.auraflow.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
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
import kotlin.math.roundToInt

private enum class EditableElement(val label: String) {
    NONE(""),
    CLOCK("Clock"),
    CALENDAR("Event"),
    STATS("Stats"),
    LYRICS("Lyrics"),
    DISC("Disc")
}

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
    var dragAccumX by remember { mutableFloatStateOf(0f) }
    var dragAccumY by remember { mutableFloatStateOf(0f) }

    // Tap-to-select element for effortless 100x100 grid placement
    var selectedElement by remember(previewLockscreen) { mutableStateOf(EditableElement.NONE) }
    var rawPosX by remember { mutableFloatStateOf(0.5f) }
    var rawPosY by remember { mutableFloatStateOf(0.5f) }
    var snappedCenterX by remember { mutableStateOf(false) }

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

    fun elementCoords(el: EditableElement, s: WallpaperSettings): Pair<Float, Float> = when (el) {
        EditableElement.CLOCK -> s.clockAnchorX to s.clockAnchorY
        EditableElement.CALENDAR -> s.calendarAnchorX to s.calendarAnchorY
        EditableElement.STATS -> s.statsAnchorX to s.statsAnchorY
        EditableElement.LYRICS -> s.lyricsAnchorX to s.lyricsVerticalAnchor
        EditableElement.DISC -> s.discAnchorX to s.discAnchorY
        EditableElement.NONE -> 0.5f to 0.5f
    }

    fun findHitElement(nx: Float, ny: Float, s: WallpaperSettings): EditableElement {
        val candidates = mutableListOf<Pair<EditableElement, Float>>()
        val discVisible = s.enableRotatingDisc && (if (previewLockscreen) s.discShowOnLockscreen else s.discShowOnHome)
        if (discVisible) {
            candidates.add(EditableElement.DISC to hypot(nx - s.discAnchorX, ny - s.discAnchorY))
        }
        if (previewLockscreen) {
            if (s.enableLockscreenLyrics) {
                candidates.add(EditableElement.LYRICS to hypot(nx - s.lyricsAnchorX, ny - s.lyricsVerticalAnchor))
            }
            if (s.lockscreenClockStyle != LockscreenClockStyle.NONE) {
                candidates.add(EditableElement.CLOCK to hypot(nx - s.clockAnchorX, ny - s.clockAnchorY))
            }
            if (s.enableCalendarWidget) {
                candidates.add(EditableElement.CALENDAR to hypot(nx - s.calendarAnchorX, ny - s.calendarAnchorY))
            }
            if (s.enableWatchStats) {
                candidates.add(EditableElement.STATS to hypot(nx - s.statsAnchorX, ny - s.statsAnchorY))
            }
        }
        val nearest = candidates.minByOrNull { it.second }
        return if (nearest != null && nearest.second <= 0.16f) nearest.first else EditableElement.NONE
    }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { }
                .pointerInput(previewLockscreen, settings) {
                    detectTapGestures { offset ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val nx = offset.x / w
                        val ny = offset.y / h
                        val hit = findHitElement(nx, ny, settings)

                        if (hit != EditableElement.NONE) {
                            selectedElement = if (selectedElement == hit) EditableElement.NONE else hit
                            val (cx, cy) = elementCoords(selectedElement, settings)
                            rawPosX = cx; rawPosY = cy
                            AuraHaptics.click(view, settings.enableHaptics)
                        } else if (selectedElement != EditableElement.NONE) {
                            // Tap empty space to finish editing
                            selectedElement = EditableElement.NONE
                            AuraHaptics.tick(view, settings.enableHaptics)
                        } else {
                            AuraHaptics.tick(view, settings.enableHaptics)
                            renderer.triggerTouchRipple(nx, ny)
                        }
                    }
                }
                .pointerInput(previewLockscreen, settings, selectedElement) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            dragAccumX = 0f; dragAccumY = 0f
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            if (selectedElement == EditableElement.NONE) {
                                // Also allow immediate select-and-drag if starting right on an element
                                val hit = findHitElement(startOffset.x / w, startOffset.y / h, settings)
                                if (hit != EditableElement.NONE) {
                                    selectedElement = hit
                                    AuraHaptics.click(view, settings.enableHaptics)
                                }
                            }
                            if (selectedElement != EditableElement.NONE) {
                                val (cx, cy) = elementCoords(selectedElement, settings)
                                rawPosX = cx; rawPosY = cy
                                snappedCenterX = abs(cx - 0.5f) < 0.005f
                            }
                        },
                        onDragEnd = {
                            if (selectedElement == EditableElement.NONE && abs(dragAccumX) > 75f && abs(dragAccumX) > abs(dragAccumY)) {
                                AuraHaptics.click(view, settings.enableHaptics)
                                onSwipeStyle(if (dragAccumX > 0f) -1 else 1)
                            }
                            dragAccumX = 0f; dragAccumY = 0f
                        },
                        onDragCancel = { dragAccumX = 0f; dragAccumY = 0f }
                    ) { change, dragAmount ->
                        change.consume()
                        dragAccumX += dragAmount.x; dragAccumY += dragAmount.y
                        if (selectedElement != EditableElement.NONE && size.width > 0 && size.height > 0) {
                            rawPosX = (rawPosX + dragAmount.x / size.width.toFloat()).coerceIn(0.10f, 0.90f)
                            rawPosY = (rawPosY + dragAmount.y / size.height.toFloat()).coerceIn(0.10f, 0.90f)

                            // Snap to 100x100 grid (0.01 increments) + gentle magnetic snap to center X=50
                            var gridX = (rawPosX * 100f).roundToInt() / 100f
                            val gridY = (rawPosY * 100f).roundToInt() / 100f
                            if (abs(gridX - 0.50f) <= 0.02f) {
                                gridX = 0.50f
                                if (!snappedCenterX) {
                                    snappedCenterX = true
                                    AuraHaptics.tick(view, settings.enableHaptics)
                                }
                            } else {
                                snappedCenterX = false
                            }

                            when (selectedElement) {
                                EditableElement.DISC -> onUpdateSettings {
                                    it.copy(discAnchorX = gridX.coerceIn(0.10f, 0.90f), discAnchorY = gridY.coerceIn(0.12f, 0.90f))
                                }
                                EditableElement.LYRICS -> onUpdateSettings {
                                    it.copy(lyricsAnchorX = gridX.coerceIn(0.18f, 0.82f), lyricsVerticalAnchor = gridY.coerceIn(0.22f, 0.88f))
                                }
                                EditableElement.CLOCK -> onUpdateSettings {
                                    it.copy(clockAnchorX = gridX.coerceIn(0.18f, 0.82f), clockAnchorY = gridY.coerceIn(0.12f, 0.82f))
                                }
                                EditableElement.CALENDAR -> onUpdateSettings {
                                    it.copy(calendarAnchorX = gridX.coerceIn(0.18f, 0.82f), calendarAnchorY = gridY.coerceIn(0.14f, 0.88f))
                                }
                                EditableElement.STATS -> onUpdateSettings {
                                    it.copy(statsAnchorX = gridX.coerceIn(0.18f, 0.82f), statsAnchorY = gridY.coerceIn(0.14f, 0.88f))
                                }
                                EditableElement.NONE -> Unit
                            }
                        }
                    }
                }
        ) {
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

            // 100x100 Precision Grid Overlay when an element is selected
            if (selectedElement != EditableElement.NONE) {
                val w = size.width
                val h = size.height
                val gridLineColor = Color.White.copy(alpha = 0.10f)
                val centerLineColor = Color.White.copy(alpha = 0.34f)
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                // Draw major 10-unit lines across the 100x100 coordinate grid
                for (i in 1..9) {
                    val frac = i / 10f
                    val isCenter = (i == 5)
                    drawLine(
                        color = if (isCenter) centerLineColor else gridLineColor,
                        start = Offset(w * frac, 0f),
                        end = Offset(w * frac, h),
                        strokeWidth = if (isCenter) 1.8f else 1f,
                        pathEffect = if (isCenter) dashEffect else null
                    )
                    drawLine(
                        color = if (isCenter) centerLineColor else gridLineColor,
                        start = Offset(0f, h * frac),
                        end = Offset(w, h * frac),
                        strokeWidth = if (isCenter) 1.8f else 1f,
                        pathEffect = if (isCenter) dashEffect else null
                    )
                }

                // Highlight selected element with a crisp luminous reticle
                val (ex, ey) = elementCoords(selectedElement, settings)
                val cx = w * ex
                val cy = h * ey
                drawCircle(
                    color = Color.White.copy(alpha = 0.88f),
                    radius = 22f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.6f)
                )
                drawCircle(
                    color = Color(snapshot.palette.primary).copy(alpha = 0.85f),
                    radius = 6f,
                    center = Offset(cx, cy)
                )
            }
        }

        // Clean floating 100x100 coordinate badge while editing an element
        AnimatedVisibility(
            visible = selectedElement != EditableElement.NONE,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(14.dp)
        ) {
            val (ex, ey) = elementCoords(selectedElement, settings)
            val gx = (ex * 100f).roundToInt()
            val gy = (ey * 100f).roundToInt()
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.62f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${selectedElement.label} · $gx, $gy",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
            }
        }
    }
}

package dev.dhire.auraflow.wallpaper

import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import dev.dhire.auraflow.AuraFlowApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AuraFlowWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = AuraEngine()

    inner class AuraEngine : Engine() {

        private val app by lazy { AuraFlowApp.from(applicationContext) }
        private val keyguardManager by lazy {
            applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        }
        private val powerManager by lazy {
            applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        }
        private val renderer by lazy { AuraFlowRenderer(applicationContext) }
        private val handler = Handler(Looper.getMainLooper())
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        private var isVisibleSurface = false
        private var lastFrameMs = SystemClock.uptimeMillis()
        private var phaseClock = 0f

        private val frameRunnable = object : Runnable {
            override fun run() { drawFrame() }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            scope.launch { app.mediaStore.playback.collectLatest { syncSensorsAndWake() } }
            scope.launch { app.mediaStore.lyrics.collectLatest { wakeLoop() } }
            scope.launch { app.settingsRepository.settings.collectLatest { syncSensorsAndWake() } }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisibleSurface = visible
            val s = app.settingsRepository.settings.value
            if (visible) {
                app.lockscreenData.refreshIfNeeded(
                    force = false,
                    wantCalendar = s.enableCalendarWidget,
                    wantStats = s.enableWatchStats
                )
                lastFrameMs = SystemClock.uptimeMillis()
                syncSensorsAndWake()
            } else {
                // Immediately release Visualizer & Step Sensor when screen is off or hidden!
                app.audioBeatEngine.setActive(false)
                app.lockscreenData.setStepSensorActive(false)
                handler.removeCallbacks(frameRunnable)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            wakeLoop()
        }

        override fun onDestroy() {
            app.audioBeatEngine.setActive(false)
            app.lockscreenData.setStepSensorActive(false)
            handler.removeCallbacks(frameRunnable)
            scope.cancel()
            super.onDestroy()
        }

        private fun syncSensorsAndWake() {
            val s = app.settingsRepository.settings.value
            val playing = app.mediaStore.playback.value.isPlaying && !s.forceCalmBlur
            val powerSave = powerManager?.isPowerSaveMode == true
            app.audioBeatEngine.setActive(isVisibleSurface && playing && s.enableAudioReactive && !powerSave)
            app.lockscreenData.setStepSensorActive(isVisibleSurface && s.enableWatchStats)
            wakeLoop()
        }

        private fun wakeLoop() {
            if (!isVisibleSurface) return
            handler.removeCallbacks(frameRunnable)
            handler.post(frameRunnable)
        }

        private fun drawFrame() {
            if (!isVisibleSurface) return
            val holder = surfaceHolder
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrameMs) / 1000f).coerceIn(0.004f, 0.1f)
            lastFrameMs = now
            phaseClock += dt

            val settings = app.settingsRepository.settings.value
            val snapshot = app.mediaStore.playback.value
            val lyrics = app.mediaStore.lyrics.value
            val isLockscreen = keyguardManager?.isKeyguardLocked == true || isPreview
            val powerSave = powerManager?.isPowerSaveMode == true

            if (isLockscreen) {
                app.lockscreenData.refreshIfNeeded(
                    force = false,
                    wantCalendar = settings.enableCalendarWidget,
                    wantStats = settings.enableWatchStats
                )
            }

            val beatEnergy = if (powerSave) 0f else app.audioBeatEngine.sampleBeat(
                isPlaying = snapshot.isPlaying && !settings.forceCalmBlur,
                enabled = settings.enableAudioReactive,
                sensitivity = settings.audioBeatSensitivity,
                phaseSec = phaseClock,
                dtSec = dt
            )

            var needsContinuousAnimation = false
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull()
                ?: runCatching { holder.lockCanvas() }.getOrNull()

            if (canvas != null) {
                try {
                    needsContinuousAnimation = renderer.render(
                        canvas = canvas,
                        width = canvas.width,
                        height = canvas.height,
                        snapshot = snapshot,
                        lyrics = lyrics,
                        settings = settings,
                        isLockscreen = isLockscreen,
                        dtSeconds = dt,
                        beatEnergy = beatEnergy,
                        nextEvent = app.lockscreenData.nextEvent.value,
                        healthStats = app.lockscreenData.healthStats.value
                    )
                } finally {
                    runCatching { holder.unlockCanvasAndPost(canvas) }
                }
            }

            if (!isVisibleSurface) return

            // Smart Battery-Saving Frame Scheduler:
            // 1. Active music playback / transition -> targetFps (capped to 20fps in Battery Saver)
            // 2. Paused lockscreen with Analog second hand -> gentle 10fps (100ms)
            // 3. Paused lockscreen with Digital clock -> ZERO frames until exact next minute boundary!
            // 4. Paused home screen -> ZERO frames (completely idle!)
            if (needsContinuousAnimation) {
                val effectiveFps = if (powerSave) minOf(settings.targetFps, 20) else settings.targetFps.coerceIn(24, 60)
                val frameBudgetMs = (1000L / effectiveFps).coerceAtLeast(16L)
                val elapsed = SystemClock.uptimeMillis() - now
                handler.postDelayed(frameRunnable, (frameBudgetMs - elapsed).coerceAtLeast(4L))
            } else if (isLockscreen && settings.lockscreenClockStyle.id != "none") {
                if (settings.lockscreenClockStyle.hasContinuousSeconds) {
                    handler.postDelayed(frameRunnable, 100L) // 10fps smooth analog sweep while paused
                } else {
                    val wallNow = System.currentTimeMillis()
                    val msUntilNextMinute = (60_000L - (wallNow % 60_000L)).coerceIn(250L, 60_000L)
                    handler.postDelayed(frameRunnable, msUntilNextMinute)
                }
            }
        }
    }
}

package dev.dhire.auraflow.wallpaper

import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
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
            scope.launch { app.mediaStore.playback.collectLatest { syncAudioAndWake() } }
            scope.launch { app.mediaStore.lyrics.collectLatest { wakeLoop() } }
            scope.launch { app.settingsRepository.settings.collectLatest { syncAudioAndWake() } }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisibleSurface = visible
            if (visible) app.lockscreenData.refreshIfNeeded()
            syncAudioAndWake()
            if (visible) {
                lastFrameMs = SystemClock.uptimeMillis()
                wakeLoop()
            } else {
                handler.removeCallbacks(frameRunnable)
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            wakeLoop()
        }

        override fun onDestroy() {
            app.audioBeatEngine.setActive(false)
            handler.removeCallbacks(frameRunnable)
            scope.cancel()
            super.onDestroy()
        }

        private fun syncAudioAndWake() {
            val s = app.settingsRepository.settings.value
            val playing = app.mediaStore.playback.value.isPlaying && !s.forceCalmBlur
            app.audioBeatEngine.setActive(isVisibleSurface && playing && s.enableAudioReactive)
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

            if (isLockscreen) app.lockscreenData.refreshIfNeeded()

            val beatEnergy = app.audioBeatEngine.sampleBeat(
                isPlaying = snapshot.isPlaying && !settings.forceCalmBlur,
                enabled = settings.enableAudioReactive,
                sensitivity = settings.audioBeatSensitivity,
                phaseSec = phaseClock,
                dtSec = dt
            )

            var keepRunning = false
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull()
                ?: runCatching { holder.lockCanvas() }.getOrNull()

            if (canvas != null) {
                try {
                    keepRunning = renderer.render(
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

            if (keepRunning && isVisibleSurface) {
                val frameBudgetMs = (1000L / settings.targetFps.coerceIn(24, 60)).coerceAtLeast(16L)
                val elapsed = SystemClock.uptimeMillis() - now
                val delay = (frameBudgetMs - elapsed).coerceAtLeast(4L)
                handler.postDelayed(frameRunnable, delay)
            }
        }
    }
}

package dev.dhire.auraflow.wallpaper

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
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
        private var isUnlockedSinceScreenOn = false
        private var lastRenderedLockscreen = false
        private var lastFrameMs = SystemClock.uptimeMillis()
        private var phaseClock = 0f

        private val frameRunnable = object : Runnable {
            override fun run() { drawFrame() }
        }

        /**
         * Ultra-lightweight boolean check (zero GPU/CPU rendering) that runs ONLY
         * while the screen is awake on the lockscreen. Detects keyguard dismissal
         * ~250-350ms earlier than the async ACTION_USER_PRESENT broadcast so the
         * lockscreen clock clears before the home screen finishes revealing.
         */
        private val keyguardPollRunnable = object : Runnable {
            override fun run() {
                if (!isVisibleSurface || isPreview || !lastRenderedLockscreen) return
                val stillLocked = keyguardManager?.isKeyguardLocked == true
                if (!stillLocked) {
                    isUnlockedSinceScreenOn = true
                    handler.removeCallbacks(frameRunnable)
                    drawFrame() // Synchronous immediate redraw on main thread
                } else {
                    handler.postDelayed(this, 60L)
                }
            }
        }

        private val keyguardReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_USER_PRESENT -> {
                        isUnlockedSinceScreenOn = true
                        handler.removeCallbacks(keyguardPollRunnable)
                        if (isVisibleSurface) {
                            handler.removeCallbacks(frameRunnable)
                            drawFrame()
                        }
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        isUnlockedSinceScreenOn = false
                        handler.removeCallbacks(keyguardPollRunnable)
                    }
                    Intent.ACTION_SCREEN_ON -> {
                        if (keyguardManager?.isKeyguardLocked == true) {
                            isUnlockedSinceScreenOn = false
                        }
                        if (isVisibleSurface) {
                            handler.removeCallbacks(frameRunnable)
                            drawFrame()
                        } else {
                            wakeLoop()
                        }
                    }
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            isUnlockedSinceScreenOn = keyguardManager?.isKeyguardLocked != true

            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                applicationContext.registerReceiver(keyguardReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                applicationContext.registerReceiver(keyguardReceiver, filter)
            }

            scope.launch { app.mediaStore.playback.collectLatest { syncSensorsAndWake() } }
            scope.launch { app.mediaStore.lyrics.collectLatest { wakeLoop() } }
            scope.launch { app.settingsRepository.settings.collectLatest { syncSensorsAndWake() } }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            isVisibleSurface = visible
            val s = app.settingsRepository.settings.value
            if (visible) {
                val locked = keyguardManager?.isKeyguardLocked
                if (locked == true) {
                    isUnlockedSinceScreenOn = false
                } else if (locked == false) {
                    isUnlockedSinceScreenOn = true
                }
                app.lockscreenData.refreshIfNeeded(
                    force = false,
                    wantCalendar = s.enableCalendarWidget,
                    wantStats = s.enableWatchStats
                )
                lastFrameMs = SystemClock.uptimeMillis()
                syncSensorsAndWake(immediate = true)
            } else {
                app.audioBeatEngine.setActive(false)
                app.lockscreenData.setStepSensorActive(false)
                handler.removeCallbacks(frameRunnable)
                handler.removeCallbacks(keyguardPollRunnable)
            }
        }

        override fun onZoomChanged(zoom: Float) {
            super.onZoomChanged(zoom)
            if (lastRenderedLockscreen && !isPreview && keyguardManager?.isKeyguardLocked == false) {
                isUnlockedSinceScreenOn = true
                handler.removeCallbacks(keyguardPollRunnable)
                handler.removeCallbacks(frameRunnable)
                drawFrame()
            }
        }

        override fun onOffsetsChanged(
            xOffset: Float, yOffset: Float,
            xOffsetStep: Float, yOffsetStep: Float,
            xPixelOffset: Int, yPixelOffset: Int
        ) {
            super.onOffsetsChanged(xOffset, yOffset, xOffsetStep, yOffsetStep, xPixelOffset, yPixelOffset)
            if (lastRenderedLockscreen && !isPreview && keyguardManager?.isKeyguardLocked == false) {
                isUnlockedSinceScreenOn = true
                handler.removeCallbacks(keyguardPollRunnable)
                handler.removeCallbacks(frameRunnable)
                drawFrame()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            wakeLoop()
        }

        override fun onDestroy() {
            runCatching { applicationContext.unregisterReceiver(keyguardReceiver) }
            app.audioBeatEngine.setActive(false)
            app.lockscreenData.setStepSensorActive(false)
            handler.removeCallbacks(frameRunnable)
            handler.removeCallbacks(keyguardPollRunnable)
            scope.cancel()
            super.onDestroy()
        }

        private fun syncSensorsAndWake(immediate: Boolean = false) {
            val s = app.settingsRepository.settings.value
            val playing = app.mediaStore.playback.value.isPlaying && !s.forceCalmBlur
            val powerSave = powerManager?.isPowerSaveMode == true
            app.audioBeatEngine.setActive(isVisibleSurface && playing && s.enableAudioReactive && !powerSave)
            app.lockscreenData.setStepSensorActive(isVisibleSurface && s.enableWatchStats)
            if (immediate && isVisibleSurface) {
                handler.removeCallbacks(frameRunnable)
                drawFrame()
            } else {
                wakeLoop()
            }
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
            val isLockscreen = if (isPreview) true else (!isUnlockedSinceScreenOn && keyguardManager?.isKeyguardLocked == true)
            lastRenderedLockscreen = isLockscreen
            val powerSave = powerManager?.isPowerSaveMode == true

            // Keep 60ms lightweight unlock watch armed ONLY while actively displaying the lockscreen
            handler.removeCallbacks(keyguardPollRunnable)
            if (isLockscreen && !isPreview) {
                handler.postDelayed(keyguardPollRunnable, 60L)
            }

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

            if (needsContinuousAnimation) {
                val effectiveFps = if (powerSave) minOf(settings.targetFps, 20) else settings.targetFps.coerceIn(24, 60)
                val frameBudgetMs = (1000L / effectiveFps).coerceAtLeast(16L)
                val elapsed = SystemClock.uptimeMillis() - now
                handler.postDelayed(frameRunnable, (frameBudgetMs - elapsed).coerceAtLeast(4L))
            } else if (isLockscreen && settings.lockscreenClockStyle.id != "none") {
                if (settings.lockscreenClockStyle.hasContinuousSeconds) {
                    handler.postDelayed(frameRunnable, 100L)
                } else {
                    val wallNow = System.currentTimeMillis()
                    val msUntilNextMinute = (60_000L - (wallNow % 60_000L)).coerceIn(250L, 60_000L)
                    handler.postDelayed(frameRunnable, msUntilNextMinute)
                }
            }
        }
    }
}

package dev.dhire.auraflow.wallpaper

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import dev.dhire.auraflow.AuraFlowApp

class LockscreenLyricsOverlayService : Service() {

    private var windowManager: WindowManager? = null
    private var overlayView: LyricsOverlayView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        startForegroundCompat()
        attachOverlay()
    }

    override fun onDestroy() {
        overlayView?.stopLoop()
        overlayView?.let { runCatching { windowManager?.removeView(it) } }
        overlayView = null
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        val channelId = "auraflow_lyrics_overlay"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Lockscreen Lyrics Overlay", NotificationManager.IMPORTANCE_MIN)
        )
        val notification = Notification.Builder(this, channelId)
            .setContentTitle("AuraFlow Lockscreen Lyrics")
            .setContentText("Soft blur lyrics active on lockscreen")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(1042, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1042, notification)
        }
    }

    private fun attachOverlay() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val view = LyricsOverlayView(this)
        overlayView = view
        windowManager?.addView(view, params)
    }

    private class LyricsOverlayView(context: Context) : View(context) {
        private val app = AuraFlowApp.from(context.applicationContext)
        private val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        private val lyricsRenderer = LockscreenLyricsRenderer()
        private val handler = Handler(Looper.getMainLooper())
        private var lastTime = SystemClock.uptimeMillis()

        private val ticker = object : Runnable {
            override fun run() {
                invalidate()
                val playing = app.mediaStore.playback.value.isPlaying
                val delay = if (playing && km?.isKeyguardLocked == true) 33L else 250L
                handler.postDelayed(this, delay)
            }
        }

        init {
            handler.post(ticker)
        }

        fun stopLoop() {
            handler.removeCallbacks(ticker)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (km?.isKeyguardLocked != true) return
            val settings = app.settingsRepository.settings.value
            if (!settings.enableLockscreenLyrics || !settings.enableOverlayFallback) return

            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastTime) / 1000f).coerceIn(0.01f, 0.1f)
            lastTime = now

            val snapshot = app.mediaStore.playback.value
            lyricsRenderer.draw(
                canvas = canvas,
                width = width.toFloat(),
                height = height.toFloat(),
                blurredArt = snapshot.artwork,
                lyrics = app.mediaStore.lyrics.value,
                positionMs = snapshot.estimatedPositionMs(),
                settings = settings,
                dtSeconds = dt,
                alphaMultiplier = 1f
            )
        }
    }
}

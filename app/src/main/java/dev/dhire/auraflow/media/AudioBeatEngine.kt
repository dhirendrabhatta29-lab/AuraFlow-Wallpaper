package dev.dhire.auraflow.media

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Provides smoothed beat/bass energy (0f..1f) for subtle audio-reactive visuals.
 * Uses Android's Visualizer API on the global audio output mix when RECORD_AUDIO is granted,
 * and gracefully falls back to a natural organic rhythm pulse if permission is absent.
 */
class AudioBeatEngine(private val context: Context) {

    @Volatile
    private var rawEnergy = 0f
    private var smoothedEnergy = 0f
    private var visualizer: Visualizer? = null
    private var isVisualizerRunning = false

    fun hasAudioPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun setActive(active: Boolean) {
        if (active && hasAudioPermission()) {
            startVisualizer()
        } else {
            stopVisualizer()
        }
    }

    fun sampleBeat(isPlaying: Boolean, enabled: Boolean, sensitivity: Float, phaseSec: Float, dtSec: Float): Float {
        if (!isPlaying || !enabled) {
            smoothedEnergy *= (1f - (dtSec * 6f).coerceIn(0f, 1f))
            return smoothedEnergy.coerceIn(0f, 1f)
        }

        val target = if (isVisualizerRunning) {
            (rawEnergy * sensitivity).coerceIn(0f, 1f)
        } else {
            // Smooth rhythmic fallback pulse (~118 BPM organic groove)
            val groove = 0.5f + 0.5f * sin(phaseSec * 6.2f)
            val kick = groove.toDouble().pow(3.5).toFloat()
            (kick * 0.65f * sensitivity).coerceIn(0f, 1f)
        }

        // Fast attack, smooth decay envelope
        val rate = if (target > smoothedEnergy) 14f else 5.5f
        smoothedEnergy += (target - smoothedEnergy) * (dtSec * rate).coerceIn(0.02f, 1f)
        return smoothedEnergy.coerceIn(0f, 1f)
    }

    private fun startVisualizer() {
        if (isVisualizerRunning) return
        runCatching {
            val v = Visualizer(0)
            v.captureSize = Visualizer.getCaptureSizeRange()[0].coerceAtLeast(128)
            v.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, rate: Int) = Unit
                    override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, rate: Int) {
                        if (fft == null || fft.size < 16) return
                        // Sum low-frequency bass/sub-bass bins (bins 1..7)
                        var sum = 0f
                        val maxBin = minOf(16, fft.size - 1)
                        var i = 2
                        while (i < maxBin) {
                            val r = fft[i].toFloat()
                            val im = fft[i + 1].toFloat()
                            sum += hypot(r, im)
                            i += 2
                        }
                        val avg = sum / 7f
                        rawEnergy = ((avg - 6f) / 48f).coerceIn(0f, 1f)
                    }
                },
                Visualizer.getMaxCaptureRate() / 2,
                false,
                true
            )
            v.enabled = true
            visualizer = v
            isVisualizerRunning = true
        }.onFailure {
            stopVisualizer()
        }
    }

    private fun stopVisualizer() {
        isVisualizerRunning = false
        rawEnergy = 0f
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
    }
}

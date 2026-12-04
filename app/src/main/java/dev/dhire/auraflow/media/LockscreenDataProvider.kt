package dev.dhire.auraflow.media

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.provider.CalendarContract
import dev.dhire.auraflow.domain.model.CalendarEventInfo
import dev.dhire.auraflow.domain.model.HealthStatsInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

class LockscreenDataProvider(private val context: Context) : SensorEventListener {

    private val _nextEvent = MutableStateFlow<CalendarEventInfo?>(null)
    val nextEvent: StateFlow<CalendarEventInfo?> = _nextEvent.asStateFlow()

    private val _healthStats = MutableStateFlow(HealthStatsInfo())
    val healthStats: StateFlow<HealthStatsInfo> = _healthStats.asStateFlow()

    private var lastCalendarQueryMs = 0L
    private var lastBatteryQueryMs = 0L
    private var stepBaseline = -1
    private var sensorRegistered = false

    fun hasCalendarPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasActivityPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    fun setStepSensorActive(active: Boolean) {
        if (active && hasActivityPermission()) {
            if (!sensorRegistered) registerStepSensor()
        } else if (sensorRegistered) {
            unregisterStepSensor()
        }
    }

    fun refreshIfNeeded(force: Boolean = false, wantCalendar: Boolean = true, wantStats: Boolean = false) {
        val now = System.currentTimeMillis()
        if (wantStats && (force || now - lastBatteryQueryMs > 30_000L)) {
            lastBatteryQueryMs = now
            updateBattery()
        }
        setStepSensorActive(wantStats)
        if (wantCalendar && (force || now - lastCalendarQueryMs > 120_000L)) {
            lastCalendarQueryMs = now
            queryNextCalendarEvent()
        }
    }

    private fun updateBattery() {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 100
        if (_healthStats.value.batteryPercent != pct) {
            _healthStats.value = _healthStats.value.copy(batteryPercent = pct)
        }
    }

    private fun registerStepSensor() {
        runCatching {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
            val stepSensor = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
            sm.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
            sensorRegistered = true
        }
    }

    private fun unregisterStepSensor() {
        runCatching {
            val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            sm?.unregisterListener(this)
        }
        sensorRegistered = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_STEP_COUNTER) {
            val total = event.values.firstOrNull()?.toInt() ?: return
            if (stepBaseline < 0) stepBaseline = total
            val sessionSteps = (total - stepBaseline).coerceAtLeast(0)
            _healthStats.value = _healthStats.value.copy(stepsToday = sessionSteps)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun queryNextCalendarEvent() {
        if (!hasCalendarPermission()) {
            _nextEvent.value = null
            return
        }
        runCatching {
            val now = System.currentTimeMillis()
            val endWindow = now + TimeUnit.DAYS.toMillis(14)
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(now.toString())
                .appendPath(endWindow.toString())
                .build()

            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY
            )

            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val title = cursor.getString(0).orEmpty().ifBlank { "Upcoming Event" }
                    val begin = cursor.getLong(1)
                    val allDay = cursor.getInt(2) == 1
                    _nextEvent.value = CalendarEventInfo(title, begin, allDay)
                } else {
                    _nextEvent.value = null
                }
            }
        }
    }
}

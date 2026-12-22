package com.pocketquest.launcher.hud

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.pocketquest.launcher.model.QuestState
import com.pocketquest.launcher.model.Tilt
import com.pocketquest.launcher.model.TiltFilter
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow

/** HP: battery level and whether it is charging. */
data class Battery(val percent: Int, val charging: Boolean)

fun batteryFlow(context: Context): Flow<Battery> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (level >= 0 && scale > 0) {
                trySend(
                    Battery(
                        percent = level * 100 / scale,
                        charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
                    ),
                )
            }
        }
    }
    // ACTION_BATTERY_CHANGED is sticky, so registering delivers the current value at once.
    ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    awaitClose { context.unregisterReceiver(receiver) }
}

fun hasPermission(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/** The permission needed for the step counter, or null when none is needed (Android 9 and older). */
val stepPermission: String? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Manifest.permission.ACTIVITY_RECOGNITION else null

fun hasStepSensor(context: Context) =
    context.getSystemService(SensorManager::class.java)?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null

/** XP: the step counter's running total since boot. Callers turn it into steps today. */
fun stepTotalFlow(context: Context): Flow<Int> = callbackFlow {
    val sm = context.getSystemService(SensorManager::class.java)
    val sensor = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    if (sensor == null) {
        close()
        return@callbackFlow
    }
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) { trySend(event.values[0].toInt()) }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
    awaitClose { sm.unregisterListener(listener) }
}

/** How the phone leans, for the scenery. [quarterTurns] tells how the screen is turned now (Surface.ROTATION_*). */
fun tiltFlow(context: Context, quarterTurns: () -> Int): Flow<Tilt> = callbackFlow {
    val sm = context.getSystemService(SensorManager::class.java)
    // Phones without a gyroscope may lack the gravity sensor; the filter calms the plain one.
    val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    if (sensor == null) {
        close()
        return@callbackFlow
    }
    val filter = TiltFilter()
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val g = SensorManager.GRAVITY_EARTH
            trySend(filter.next(event.values[0] / g, event.values[1] / g, quarterTurns()))
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
    awaitClose { sm.unregisterListener(listener) }
}

/** Whether Android's battery saver is on. */
fun batterySaverFlow(context: Context): Flow<Boolean> = callbackFlow {
    val power = context.getSystemService(PowerManager::class.java)
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) { trySend(power?.isPowerSaveMode == true) }
    }
    ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
    trySend(power?.isPowerSaveMode == true)
    awaitClose { context.unregisterReceiver(receiver) }
}

/** GOLD: whether the player has given this launcher notification access. */
fun notificationAccessEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
    val me = ComponentName(context, GoldListenerService::class.java)
    return flat.split(':').any { ComponentName.unflattenFromString(it) == me }
}

/** Latest unread count from [GoldListenerService]; null until it connects. */
object GoldCounter {
    val count = MutableStateFlow<Int?>(null)

    /** The same count per app, keyed by [appKeyFor]; empty while access is off. */
    val byApp = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Notifications are matched to apps by package and profile, not by activity. */
    fun appKeyFor(packageName: String, userSerial: Long) = "$packageName#$userSerial"
}

/** QUEST: the next timed calendar event in the coming 24 hours. */
fun readNextQuest(context: Context, now: Long = System.currentTimeMillis()): QuestState {
    if (!hasPermission(context, Manifest.permission.READ_CALENDAR)) return QuestState.NeedsPermission
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, now)
        ContentUris.appendId(it, now + 24L * 60 * 60 * 1000)
    }.build()
    val projection = arrayOf(
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN,
        CalendarContract.Instances.EVENT_ID,
    )
    return try {
        context.contentResolver.query(
            uri, projection,
            "${CalendarContract.Instances.ALL_DAY} = 0 AND ${CalendarContract.Instances.END} >= ?",
            arrayOf(now.toString()),
            "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            if (c.moveToFirst()) {
                QuestState.Next(
                    title = c.getString(0)?.takeIf { it.isNotBlank() } ?: "Untitled quest",
                    beginMillis = c.getLong(1),
                    eventId = c.getLong(2),
                )
            } else {
                QuestState.NoneToday
            }
        } ?: QuestState.NoneToday
    } catch (e: SecurityException) {
        QuestState.NeedsPermission
    }
}

/** LIGHT: the flashlight, when the phone has one. Tracks changes made elsewhere too. */
class Torch(context: Context) {
    private val cm = context.getSystemService(CameraManager::class.java)
    private val cameraId: String? = try {
        cm?.cameraIdList?.firstOrNull { id ->
            cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (e: Exception) {
        null
    }
    val available get() = cameraId != null
    val on = MutableStateFlow(false)

    private val callback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(id: String, enabled: Boolean) {
            if (id == cameraId) on.value = enabled
        }
    }

    init {
        if (cameraId != null) cm?.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
    }

    /** Returns false when the light could not be switched. */
    fun set(enabled: Boolean): Boolean {
        val id = cameraId ?: return false
        return try {
            cm?.setTorchMode(id, enabled)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun release() {
        cm?.unregisterTorchCallback(callback)
    }
}

/** Android's "Remove animations" accessibility switch sets the animator duration scale to 0. */
fun systemReducedMotion(context: Context): Boolean =
    android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

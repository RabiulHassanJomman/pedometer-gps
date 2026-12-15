package de.j4velin.pedometer.gps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import de.j4velin.pedometer.PedometerApp
import de.j4velin.pedometer.R
import de.j4velin.pedometer.ui.MainActivity
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow

data class TrackingState(val running: Boolean = false, val mode: Mode = Mode.WALKING, val updates: Long = 0)

/** Runs while GPS tracking is on: feeds the [MotionEngine] with positions and steps */
class GpsService : Service(), LocationListener, SensorEventListener {

    private val app get() = PedometerApp.get(this)
    private lateinit var store: MotionStore
    private val track by lazy { TrackStore(this) }
    private var lastPoint: Location? = null
    private var lastPointSteps: Int? = null
    private var engine: MotionEngine? = null
    private var gate = MovementGate()
    /** Debug builds only: every fix and what came of it */
    private val log by lazy {
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) FixLog(noBackupFilesDir) else null
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !hasPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (engine != null) return START_STICKY
        store = MotionStore(this)
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(),
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            )
            getSystemService(LocationManager::class.java)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, this)
        } catch (e: Exception) {
            // permission revoked, no GPS, or a restart from the background, which Android may
            // not allow: then the user can resume it with one tap
            if (isWanted(this)) showResumeNotification(this)
            stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java).cancel(RESUME_NOTIFICATION_ID)
        engine = MotionEngine(store.stride, store.samples, store.limits)
        gate = MovementGate()
        val sm = getSystemService(SensorManager::class.java)
        sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, 0)
        }
        state.value = TrackingState(running = true)
        return START_STICKY
    }

    override fun onLocationChanged(location: Location) {
        val engine = engine ?: return
        if (!location.hasAccuracy() || location.accuracy > 25f) {
            log(location, engine, "skip: inaccurate")
            return
        }
        val time = location.elapsedRealtimeNanos / 1_000_000
        val speed = if (location.hasSpeed()) location.speed else null
        if (!gate.moving(time, speed, engine.mode == Mode.VEHICLE)) {
            log(location, engine, "skip: gate (no recent steps, slow)")
            // show where the phone is once, then leave the marker alone until it really moves
            if (here == null) {
                here = location
                state.value = state.value.copy(updates = state.value.updates + 1)
            }
            return
        }
        // corrections in the journal change them while tracking runs
        engine.limits = store.limits
        val delta = engine.onFix(
            Fix(
                time, location.latitude, location.longitude, location.accuracy, speed
            )
        )
        here = location
        log(
            location, engine,
            if (engine.still) "skip: engine (drift)"
            else if (delta == Delta()) "pass, nothing added"
            else String.format(Locale.US, "pass, walk %+.1f m, vehicle %+.1f m, steps out %d", delta.walk, delta.vehicle, delta.discard)
        )
        record(location, engine.mode, delta)
        apply(delta)
    }

    private fun log(location: Location, engine: MotionEngine, verdict: String) {
        val log = log ?: return
        val speed = if (location.hasSpeed()) String.format(Locale.US, "%.2f", location.speed) else "-"
        log.add(
            location.time, String.format(
                Locale.US, "%.6f,%.6f acc %.0f m, speed %s m/s, steps %s, %s | %s", location.latitude,
                location.longitude, location.accuracy, speed, engine.steps ?: "-",
                engine.mode.name.lowercase(), verdict
            )
        )
    }

    /** Saves the route for the heatmap: a point for every few meters of real movement */
    private fun record(location: Location, mode: Mode, delta: Delta) {
        // a negative distance means the last moments were the other kind of movement
        if (delta.walk < 0) track.setMode(location.time - CORRECTION, Mode.VEHICLE)
        if (delta.vehicle < 0) track.setMode(location.time - CORRECTION, Mode.WALKING)
        if (location.accuracy > 25f) return
        // standing still while the GPS wanders: no route to draw
        if (engine?.still == true) return
        val last = lastPoint
        if (last != null && last.distanceTo(location) < maxOf(8f, location.accuracy / 2)) return
        // on foot without a single step: the GPS drifting while the phone lies still
        val steps = engine?.steps
        val before = lastPointSteps
        if (mode == Mode.WALKING && last != null && steps != null && before != null && steps <= before) {
            return
        }
        track.add(location.time, location.latitude, location.longitude, mode, steps)
        lastPoint = location
        lastPointSteps = steps
    }

    override fun onSensorChanged(event: SensorEvent) {
        val engine = engine ?: return
        val value = event.values[0]
        if (value > Int.MAX_VALUE) return
        app.accounting.onStepCounter(value.toInt())
        val time = SystemClock.elapsedRealtime()
        gate.onSteps(time, value.toInt())
        apply(engine.onSteps(time, value.toInt()))
    }

    private fun apply(delta: Delta) {
        val engine = engine ?: return
        store.add(app.accounting.today(), delta)
        app.accounting.discardSteps(delta.discard)
        if (engine.samples > store.samples) store.learn(engine.stride, engine.samples)
        state.value = TrackingState(true, engine.mode, state.value.updates + 1)
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.gps_tracking), NotificationManager.IMPORTANCE_LOW)
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.gps_tracking))
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 10, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setOngoing(true)
            .build()
    }

    // needed below Android 11, where these have no default implementation
    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}

    override fun onDestroy() {
        getSystemService(LocationManager::class.java).removeUpdates(this)
        getSystemService(SensorManager::class.java).unregisterListener(this)
        engine = null
        lastPoint = null
        here = null
        track.close()
        state.value = TrackingState()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "gps"
        private const val NOTIFICATION_ID = 2
        private const val RESUME_NOTIFICATION_ID = 3
        private const val PREFS = "gps"
        private const val WANTED = "on"
        private const val ACTION_STOP = "stop"
        private const val CORRECTION = 30_000L
        val state = MutableStateFlow(TrackingState())

        /** The latest good position while tracking, for the map */
        @Volatile
        var here: Location? = null
            private set

        fun hasPermission(context: Context) = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        /** Tracking is on unless the user turned it off in the settings */
        fun isWanted(context: Context) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(WANTED, true)

        private fun setWanted(context: Context, on: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(WANTED, on)
                .apply()
        }

        fun start(context: Context) {
            setWanted(context, true)
            context.startForegroundService(Intent(context, GpsService::class.java))
        }

        fun stop(context: Context) {
            setWanted(context, false)
            context.getSystemService(NotificationManager::class.java).cancel(RESUME_NOTIFICATION_ID)
            context.stopService(Intent(context, GpsService::class.java))
        }

        /**
         * Starts tracking again if the user had it on and it is not running, for example after
         * an app update or a reboot stopped it
         */
        fun resume(context: Context) {
            if (!isWanted(context) || state.value.running || !hasPermission(context)) return
            try {
                context.startForegroundService(Intent(context, GpsService::class.java))
            } catch (e: Exception) {
                // Android does not let every app start a service from the background
                showResumeNotification(context)
            }
        }

        private fun showResumeNotification(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL, context.getString(R.string.gps_tracking),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
            // opening the app resumes tracking, see MainActivity
            val open = PendingIntent.getActivity(
                context, RESUME_NOTIFICATION_ID, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
            manager.notify(
                RESUME_NOTIFICATION_ID, Notification.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(context.getString(R.string.gps_stopped))
                    .setContentText(context.getString(R.string.gps_tap_to_resume))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
            )
        }
    }
}

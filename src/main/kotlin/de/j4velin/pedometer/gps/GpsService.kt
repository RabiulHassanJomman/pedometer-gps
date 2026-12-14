package de.j4velin.pedometer.gps

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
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
import kotlinx.coroutines.flow.MutableStateFlow

data class TrackingState(val running: Boolean = false, val mode: Mode = Mode.WALKING, val updates: Long = 0)

/** Runs while GPS tracking is on: feeds the [MotionEngine] with positions and steps */
class GpsService : Service(), LocationListener, SensorEventListener {

    private val app get() = PedometerApp.get(this)
    private lateinit var store: MotionStore
    private var engine: MotionEngine? = null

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
            // permission revoked, no GPS, or a restart from the background
            stopSelf()
            return START_NOT_STICKY
        }
        engine = MotionEngine(store.stride, store.samples)
        val sm = getSystemService(SensorManager::class.java)
        sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL, 0)
        }
        state.value = TrackingState(running = true)
        return START_STICKY
    }

    override fun onLocationChanged(location: Location) {
        val engine = engine ?: return
        if (!location.hasAccuracy()) return
        apply(
            engine.onFix(
                Fix(
                    location.elapsedRealtimeNanos / 1_000_000, location.latitude,
                    location.longitude, location.accuracy
                )
            )
        )
    }

    override fun onSensorChanged(event: SensorEvent) {
        val engine = engine ?: return
        val value = event.values[0]
        if (value > Int.MAX_VALUE) return
        app.accounting.onStepCounter(value.toInt())
        apply(engine.onSteps(SystemClock.elapsedRealtime(), value.toInt()))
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
        state.value = TrackingState()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "gps"
        private const val NOTIFICATION_ID = 2
        private const val ACTION_STOP = "stop"
        val state = MutableStateFlow(TrackingState())

        fun hasPermission(context: Context) = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        fun start(context: Context) {
            context.startForegroundService(Intent(context, GpsService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, GpsService::class.java))
        }
    }
}

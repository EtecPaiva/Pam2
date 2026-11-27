package com.tomboseguro.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlin.math.sqrt
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FallDetectionService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var database: FallDatabaseHelper
    private var accelerometer: Sensor? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private var freeFallStartNs: Long = 0L
    private var waitingForImpactUntilNs: Long = 0L
    private var pendingFreeFallMs: Long = 0L
    private var lastFallNs: Long = 0L
    private var isMonitoring = false

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        database = FallDatabaseHelper(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            stopSelf()
            return Service.START_NOT_STICKY
        }

        startAsForegroundService()
        if (!isMonitoring) startMonitoring()
        return Service.START_STICKY
    }

    private fun startAsForegroundService() {
        val notification = buildNotification("Monitoramento de quedas ativo")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startMonitoring() {
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER, true)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val sensor = accelerometer
        if (sensor == null) {
            saveMonitoringState(false)
            updateNotification("Acelerômetro não encontrado")
            stopSelf()
            return
        }

        // Um sensor que não é do tipo wake-up pode precisar manter a CPU acordada
        // para entregar as leituras enquanto a tela está apagada.
        if (!sensor.isWakeUpSensor) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "$packageName:FallDetectionWakeLock"
            ).apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        val registered = sensorManager.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_GAME
        )

        if (!registered) {
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
            saveMonitoringState(false)
            updateNotification("Não foi possível iniciar o acelerômetro")
            stopSelf()
            return
        }

        freeFallStartNs = 0L
        waitingForImpactUntilNs = 0L
        pendingFreeFallMs = 0L
        isMonitoring = true
        saveMonitoringState(true)
        updateNotification("Monitoramento de quedas ativo")
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (!isMonitoring || event == null || event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        if (event.values.size < 3) return

        val x = event.values[0].toDouble()
        val y = event.values[1].toDouble()
        val z = event.values[2].toDouble()
        val magnitudeG = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH.toDouble()
        val nowNs = event.timestamp

        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putFloat(KEY_LAST_MAGNITUDE_G, magnitudeG.toFloat())
            .putLong(KEY_LAST_READING_WALL_MS, System.currentTimeMillis())
            .apply()

        // Etapa 1: procurar um período curto de quase ausência de aceleração (queda livre).
        if (magnitudeG < FREE_FALL_THRESHOLD_G) {
            if (freeFallStartNs == 0L) freeFallStartNs = nowNs
            val currentDurationMs = (nowNs - freeFallStartNs) / 1_000_000L
            if (currentDurationMs > MAX_FREE_FALL_MS) {
                freeFallStartNs = nowNs
            }
            return
        }

        // Etapa 2: quando a queda livre termina, aguardar um impacto forte.
        if (freeFallStartNs != 0L) {
            val durationMs = (nowNs - freeFallStartNs) / 1_000_000L
            freeFallStartNs = 0L
            if (durationMs in MIN_FREE_FALL_MS..MAX_FREE_FALL_MS) {
                pendingFreeFallMs = durationMs
                waitingForImpactUntilNs = nowNs + IMPACT_WINDOW_MS * 1_000_000L
            }
        }

        if (waitingForImpactUntilNs != 0L) {
            if (nowNs > waitingForImpactUntilNs) {
                waitingForImpactUntilNs = 0L
                pendingFreeFallMs = 0L
            } else if (magnitudeG >= IMPACT_THRESHOLD_G) {
                registerFall(magnitudeG, pendingFreeFallMs, nowNs)
                waitingForImpactUntilNs = 0L
                pendingFreeFallMs = 0L
            }
        }
    }

    private fun registerFall(impactG: Double, freeFallMs: Long, nowNs: Long) {
        if (lastFallNs != 0L && nowNs - lastFallNs < COOLDOWN_MS * 1_000_000L) return
        lastFallNs = nowNs

        val wallTime = System.currentTimeMillis()
        database.insertEvent(
            timestampMs = wallTime,
            type = FallDatabaseHelper.TYPE_FALL,
            peakG = impactG,
            freeFallMs = freeFallMs
        )

        val timeText = SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).format(Date(wallTime))
        updateNotification("Queda registrada às $timeText")
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putLong(KEY_LAST_FALL_WALL_MS, wallTime)
            .apply()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun stopMonitoring() {
        if (isMonitoring) sensorManager.unregisterListener(this)
        isMonitoring = false
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null
        saveMonitoringState(false)
    }

    private fun saveMonitoringState(running: Boolean) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putBoolean(KEY_MONITORING, running)
            .apply()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Monitoramento de quedas",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Mostra quando a detecção de quedas do telefone está ativa."
                setShowBadge(false)
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            10,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, FallDetectionService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            11,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setSmallIcon(R.drawable.ic_stat_fall)
            .setContentTitle("TomboSeguro")
            .setContentText(message)
            .setContentIntent(openAppPendingIntent)
            .setOngoing(true)
            .addAction(R.drawable.ic_stat_fall, "Parar", stopPendingIntent)
            .build()
    }

    private fun updateNotification(message: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(message))
    }

    override fun onDestroy() {
        stopMonitoring()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.tomboseguro.app.ACTION_STOP"
        private const val CHANNEL_ID = "fall_monitor_channel"
        private const val NOTIFICATION_ID = 7301
        private const val FREE_FALL_THRESHOLD_G = 0.55
        private const val MIN_FREE_FALL_MS = 120L
        private const val MAX_FREE_FALL_MS = 1800L
        private const val IMPACT_THRESHOLD_G = 2.5
        private const val IMPACT_WINDOW_MS = 1500L
        private const val COOLDOWN_MS = 8000L
        private const val PREFS_NAME = "tomboseguro_state"
        private const val KEY_MONITORING = "monitoring"
        private const val KEY_LAST_MAGNITUDE_G = "last_magnitude_g"
        private const val KEY_LAST_READING_WALL_MS = "last_reading_wall_ms"
        private const val KEY_LAST_FALL_WALL_MS = "last_fall_wall_ms"
    }
}

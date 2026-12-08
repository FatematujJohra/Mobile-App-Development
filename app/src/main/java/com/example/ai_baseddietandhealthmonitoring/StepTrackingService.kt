package com.example.ai_baseddietandhealthmonitoring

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
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sqrt

class StepTrackingService : Service(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private lateinit var stepRepository: StepRepository
    private var stepSensor: Sensor? = null
    private var stepDetector: Sensor? = null
    private var accelerometer: Sensor? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var listenerRegistered = false
    private var trackingMode = ""
    private var currentDate = ""
    private var baseline = -1f
    private var lastStepCounterTotal = -1f
    private var todaySteps = 0
    private var gravityInitialized = false
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = 0f
    private var aboveThreshold = false
    private var lastStepAt = 0L
    private var lastNotificationAt = 0L

    companion object {
        const val ACTION_START =
            "com.example.ai_baseddietandhealthmonitoring.action.START_STEP_TRACKING"
        const val ACTION_STOP =
            "com.example.ai_baseddietandhealthmonitoring.action.STOP_STEP_TRACKING"
        const val ACTION_RESET_STEPS =
            "com.example.ai_baseddietandhealthmonitoring.action.RESET_STEPS"

        private const val CHANNEL_ID = "step_tracking"
        private const val NOTIFICATION_ID = 4201
        private const val STEP_ACCELERATION_THRESHOLD = 1.2f
        private const val MIN_STEP_INTERVAL_MS = 300L
        private const val NOTIFICATION_UPDATE_INTERVAL_MS = 1_000L
    }

    override fun onCreate() {
        super.onCreate()
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        stepRepository = StepRepository(this)
        stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        stepDetector = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_RESET_STEPS) {
            resetTodaySteps()
            return if (listenerRegistered) START_STICKY else START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }

        return try {
            stepRepository.setTrackingError(null)
            startTracking()
            START_STICKY
        } catch (error: RuntimeException) {
            failToStart(error.localizedMessage ?: "Step tracking could not start.")
            START_NOT_STICKY
        }
    }

    private fun startTracking() {
        if (listenerRegistered) return

        val hasActivityPermission =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
        if (!hasActivityPermission) {
            failToStart("Allow activity recognition permission to track steps.")
            return
        }

        startAsForeground()

        val registeredStepSensor =
            stepSensor?.let {
                sensorManager.registerListener(
                    this,
                    it,
                    SensorManager.SENSOR_DELAY_NORMAL
                )
            } == true

        if (registeredStepSensor) {
            trackingMode = StepRepository.MODE_STEP_COUNTER
        } else {
            val detectorRegistered = stepDetector?.let {
                sensorManager.registerListener(
                    this,
                    it,
                    SensorManager.SENSOR_DELAY_NORMAL
                )
            } == true

            if (detectorRegistered) {
                trackingMode = StepRepository.MODE_STEP_DETECTOR
            } else {
                val sensor = accelerometer
                if (sensor == null || !sensorManager.registerListener(
                        this,
                        sensor,
                        SensorManager.SENSOR_DELAY_GAME
                    )
                ) {
                    failToStart("No available motion sensor could start tracking.")
                    return
                }

                trackingMode = StepRepository.MODE_ACCELEROMETER
                acquireWakeLock()
            }
        }

        currentDate = getTodayDate()
        todaySteps = stepRepository.getSteps(currentDate)
        baseline = stepRepository.getBaseline(currentDate)
        listenerRegistered = true
        stepRepository.setTracking(true, trackingMode)
        updateNotification()
    }

    private fun startAsForeground() {
        val notification = buildNotification("Starting step tracking…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Step tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing notification for daily step tracking"
            }
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val stopIntent = Intent(this, StepTrackingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle("Daily step tracking")
            .setContentText(message)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    private fun updateNotification() {
        val message = if (trackingMode == StepRepository.MODE_ACCELEROMETER) {
            "$todaySteps steps · accelerometer estimate · higher battery use"
        } else {
            "$todaySteps steps today"
        }
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(message))
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "$packageName:StepTracking"
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun failToStart(message: String) {
        stepRepository.setTracking(false)
        stepRepository.setTrackingError(message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        val sensorEvent = event ?: return
        when (sensorEvent.sensor.type) {
            Sensor.TYPE_STEP_COUNTER -> handleStepCounter(sensorEvent)
            Sensor.TYPE_STEP_DETECTOR -> handleStepDetector(sensorEvent)
            Sensor.TYPE_ACCELEROMETER -> handleAccelerometer(sensorEvent)
        }
    }

    private fun handleStepDetector(event: SensorEvent) {
        val today = getTodayDate()
        if (today != currentDate) {
            currentDate = today
            todaySteps = 0
        }
        todaySteps += event.values[0].toInt().coerceAtLeast(1)
        saveStepsAndUpdateNotification()
    }

    private fun handleStepCounter(event: SensorEvent) {
        val totalSteps = event.values[0]
        lastStepCounterTotal = totalSteps
        val today = getTodayDate()
        if (today != currentDate) {
            currentDate = today
            todaySteps = 0
            baseline = totalSteps
            stepRepository.saveSteps(currentDate, todaySteps)
            stepRepository.saveBaseline(currentDate, baseline)
        } else if (baseline == -1f || totalSteps < baseline) {
            baseline = totalSteps - todaySteps
            stepRepository.saveBaseline(currentDate, baseline)
        }

        todaySteps = (totalSteps - baseline).toInt().coerceAtLeast(0)
        saveStepsAndUpdateNotification()
    }

    private fun resetTodaySteps() {
        currentDate = getTodayDate()
        todaySteps = 0
        baseline = if (
            trackingMode == StepRepository.MODE_STEP_COUNTER &&
            lastStepCounterTotal >= 0f
        ) {
            lastStepCounterTotal
        } else {
            -1f
        }
        stepRepository.saveSteps(currentDate, todaySteps)
        stepRepository.saveBaseline(currentDate, baseline)
        if (listenerRegistered) updateNotification()
        else stopSelf()
    }

    private fun handleAccelerometer(event: SensorEvent) {
        val today = getTodayDate()
        if (today != currentDate) {
            currentDate = today
            todaySteps = 0
            stepRepository.saveSteps(currentDate, todaySteps)
        }

        val alpha = 0.8f
        if (!gravityInitialized) {
            gravityX = event.values[0]
            gravityY = event.values[1]
            gravityZ = event.values[2]
            gravityInitialized = true
            return
        }

        gravityX = alpha * gravityX + (1f - alpha) * event.values[0]
        gravityY = alpha * gravityY + (1f - alpha) * event.values[1]
        gravityZ = alpha * gravityZ + (1f - alpha) * event.values[2]

        val x = event.values[0] - gravityX
        val y = event.values[1] - gravityY
        val z = event.values[2] - gravityZ
        val acceleration = sqrt(x * x + y * y + z * z)
        val now = event.timestamp / 1_000_000L

        if (acceleration > STEP_ACCELERATION_THRESHOLD) {
            if (!aboveThreshold && now - lastStepAt >= MIN_STEP_INTERVAL_MS) {
                todaySteps += 1
                lastStepAt = now
                saveStepsAndUpdateNotification()
            }
            aboveThreshold = true
        } else {
            aboveThreshold = false
        }
    }

    private fun saveStepsAndUpdateNotification() {
        stepRepository.saveSteps(currentDate, todaySteps)
        val now = System.currentTimeMillis()
        if (now - lastNotificationAt >= NOTIFICATION_UPDATE_INTERVAL_MS) {
            lastNotificationAt = now
            updateNotification()
        }
    }

    private fun stopTracking() {
        if (::sensorManager.isInitialized) {
            sensorManager.unregisterListener(this)
        }
        listenerRegistered = false
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null
        if (::stepRepository.isInitialized) {
            stepRepository.setTracking(false)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun getTodayDate(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (listenerRegistered) {
            sensorManager.unregisterListener(this)
        }
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        stepRepository.setTracking(false)
        super.onDestroy()
    }
}

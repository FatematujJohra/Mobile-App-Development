package com.example.ai_baseddietandhealthmonitoring

import android.Manifest
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StepCounterActivity : AppCompatActivity() {

    private lateinit var stepRepository: StepRepository
    private lateinit var sensorManager: SensorManager
    private lateinit var stepsText: TextView
    private lateinit var statusText: TextView
    private lateinit var startButton: Button
    private lateinit var stopButton: Button
    private lateinit var manualEntryButton: Button
    private lateinit var refreshButton: Button

    private val preferencesListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            refreshUI()
        }

    companion object {
        private const val ACTIVITY_PERMISSION_REQUEST = 101
        private const val NOTIFICATION_PERMISSION_REQUEST = 102
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        stepRepository = StepRepository(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        createUI()
        refreshUI()
    }

    private fun createUI() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(28), dp(20), dp(20))
            setBackgroundColor(getColor(R.color.app_background))
        }

        val title = TextView(this).apply {
            text = "Daily Step Counter"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_accent))
            setTypeface(typeface, Typeface.BOLD)
        }

        stepsText = TextView(this).apply {
            textSize = 48f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(18), 0, dp(8))
        }

        val label = TextView(this).apply {
            text = "Steps today"
            textSize = 18f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(0, 0, 0, dp(18))
        }

        val stepCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(4))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(98, 70, 199), Color.rgb(224, 97, 171))
            ).apply {
                cornerRadius = dp(26).toFloat()
            }
        }
        stepCard.addView(stepsText)
        stepCard.addView(label)

        statusText = TextView(this).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(8), dp(18), dp(8), dp(12))
        }

        startButton = Button(this).apply {
            text = "Start all-day tracking"
            styleButton(Color.rgb(98, 70, 199))
            setOnClickListener { requestPermissionsAndStart() }
        }

        stopButton = Button(this).apply {
            text = "Stop tracking"
            styleButton(Color.rgb(202, 68, 87))
            setOnClickListener { stopTracking() }
        }

        refreshButton = Button(this).apply {
            text = "Reset today's steps"
            styleButton(Color.rgb(54, 120, 212))
            setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_refresh, 0, 0, 0)
            compoundDrawablePadding = dp(8)
            setOnClickListener {
                confirmResetSteps()
            }
        }

        manualEntryButton = Button(this).apply {
            text = "Add steps manually"
            styleButton(Color.rgb(35, 138, 119))
            setOnClickListener { showManualStepEntry() }
        }

        content.addView(title, matchWidth())
        content.addView(
            stepCard,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(20) }
        )
        content.addView(statusText, matchWidth())
        listOf(startButton, stopButton, refreshButton, manualEntryButton).forEach { button ->
            content.addView(
                button,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            )
        }
        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(content)
        })
    }

    private fun Button.styleButton(color: Int) {
        isAllCaps = false
        backgroundTintList = android.content.res.ColorStateList.valueOf(color)
        setTextColor(Color.WHITE)
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun requestPermissionsAndStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACTIVITY_RECOGNITION),
                ACTIVITY_PERMISSION_REQUEST
            )
            return
        }

        requestNotificationPermissionOrStart()
    }

    private fun requestNotificationPermissionOrStart() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                NOTIFICATION_PERMISSION_REQUEST
            )
            return
        }

        startTracking()
    }

    private fun startTracking() {
        val stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        val stepDetector = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (stepSensor == null && stepDetector == null && accelerometer == null) {
            statusText.text =
                "No motion sensor is available. You can add steps manually."
            manualEntryButton.visibility = View.VISIBLE
            return
        }

        val intent = Intent(this, StepTrackingService::class.java).apply {
            action = StepTrackingService.ACTION_START
        }
        try {
            ContextCompat.startForegroundService(this, intent)
            statusText.text = "Starting step tracking…"
            refreshUI()
        } catch (error: RuntimeException) {
            statusText.text = "Could not start tracking: ${error.localizedMessage ?: "check permissions"}"
            Toast.makeText(this, statusText.text, Toast.LENGTH_LONG).show()
        }
    }

    private fun stopTracking() {
        val intent = Intent(this, StepTrackingService::class.java).apply {
            action = StepTrackingService.ACTION_STOP
        }
        try {
            startService(intent)
        } catch (error: RuntimeException) {
            statusText.text = "Could not stop tracking: ${error.localizedMessage ?: "please try again"}"
            Toast.makeText(this, statusText.text, Toast.LENGTH_LONG).show()
        }
        refreshUI()
    }

    private fun refreshUI() {
        if (!::stepRepository.isInitialized) return

        val today = getTodayDate()
        stepsText.text = stepRepository.getSteps(today).toString()
        val trackingError = stepRepository.getTrackingError()
        if (!trackingError.isNullOrBlank()) {
            statusText.text = trackingError
            return
        }
        val tracking = stepRepository.isTracking()
        val mode = stepRepository.getTrackingMode()
        val hasHardwareStepSensor =
            sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null ||
                sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR) != null
        val hasActivityPermission =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                ActivityCompat.checkSelfPermission(
                    this,
                    Manifest.permission.ACTIVITY_RECOGNITION
                ) == PackageManager.PERMISSION_GRANTED

        startButton.isEnabled = !tracking
        stopButton.isEnabled = tracking
        refreshButton.isEnabled = true
        manualEntryButton.visibility =
            if (mode == StepRepository.MODE_ACCELEROMETER ||
                (!tracking && (!hasHardwareStepSensor || !hasActivityPermission))
            ) {
                View.VISIBLE
            } else {
                View.GONE
            }

        statusText.text = when {
            tracking && mode == StepRepository.MODE_ACCELEROMETER ->
                "Tracking in background with accelerometer estimate. " +
                    "Keep the notification enabled; battery use may increase."
            tracking && mode == StepRepository.MODE_STEP_DETECTOR ->
                "Low-power step detector is tracking in the background."
            tracking ->
                "Step sensor is tracking in the background."
            else ->
                "Tracking is off. Start tracking and keep the notification active."
        }
    }

    private fun showManualStepEntry() {
        val input = EditText(this).apply {
            hint = "Number of steps"
            inputType = InputType.TYPE_CLASS_NUMBER
        }

        AlertDialog.Builder(this)
            .setTitle("Add steps")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Add") { _, _ ->
                val stepsToAdd = input.text.toString().toIntOrNull()
                if (stepsToAdd == null || stepsToAdd < 0) {
                    Toast.makeText(
                        this,
                        "Enter a valid step count.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setPositiveButton
                }

                val today = getTodayDate()
                stepRepository.saveSteps(
                    today,
                    stepRepository.getSteps(today) + stepsToAdd
                )
                refreshUI()
            }
            .show()
    }

    private fun confirmResetSteps() {
        AlertDialog.Builder(this)
            .setTitle("Reset today's steps?")
            .setMessage("Today's step count will be set to zero. This cannot be undone.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Reset") { _, _ ->
                if (stepRepository.isTracking()) {
                    startService(
                        Intent(this, StepTrackingService::class.java).apply {
                            action = StepTrackingService.ACTION_RESET_STEPS
                        }
                    )
                } else {
                    stepRepository.saveSteps(getTodayDate(), 0)
                    stepRepository.saveBaseline(getTodayDate(), -1f)
                }
                refreshUI()
                Toast.makeText(this, "Today's steps reset to zero.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun getTodayDate(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            ACTIVITY_PERMISSION_REQUEST -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                    requestNotificationPermissionOrStart()
                } else {
                    Toast.makeText(
                        this,
                        "Activity recognition permission is needed to track steps.",
                        Toast.LENGTH_LONG
                    ).show()
                    refreshUI()
                }
            }

            NOTIFICATION_PERMISSION_REQUEST -> startTracking()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::stepRepository.isInitialized) {
            stepRepository.sharedPreferences
                .registerOnSharedPreferenceChangeListener(preferencesListener)
            refreshUI()
        }
    }

    override fun onPause() {
        if (::stepRepository.isInitialized) {
            stepRepository.sharedPreferences
                .unregisterOnSharedPreferenceChangeListener(preferencesListener)
        }
        super.onPause()
    }
}

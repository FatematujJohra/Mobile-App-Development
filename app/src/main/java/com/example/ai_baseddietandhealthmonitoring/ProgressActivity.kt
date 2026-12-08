package com.example.ai_baseddietandhealthmonitoring

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ProgressActivity : AppCompatActivity() {

    private lateinit var bmiTextView: TextView
    private lateinit var weightTextView: TextView
    private lateinit var caloriesTextView: TextView
    private lateinit var statusTextView: TextView
    private lateinit var updateWeightEditText: EditText
    private lateinit var updateWeightButton: Button

    private val preferences by lazy {
        getSharedPreferences("HealthData", MODE_PRIVATE)
    }

    private var selectedDate = getTodayKey()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_progress)

        bmiTextView = findViewById(R.id.progressBmiTextView)
        weightTextView = findViewById(R.id.progressWeightTextView)
        caloriesTextView = findViewById(R.id.progressCaloriesTextView)
        statusTextView = findViewById(R.id.progressStatusTextView)
        updateWeightEditText = findViewById(R.id.updateWeightEditText)
        updateWeightButton = findViewById(R.id.updateWeightButton)
        selectedDate = intent.getStringExtra(EXTRA_PROGRESS_DATE)
            ?.takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
            ?: getTodayKey()

        // Save today's health data when the screen opens.
        saveTodaySnapshot()

        updateProgress(selectedDate)

        updateWeightButton.setOnClickListener {
            if (selectedDate != getTodayKey()) {
                Toast.makeText(
                    this,
                    "You can update weight only for today.",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                saveUpdatedWeight()
            }
        }
    }

    override fun onResume() {
        super.onResume()

        if (::bmiTextView.isInitialized) {
            saveTodaySnapshot()

            if (selectedDate == getTodayKey()) {
                updateProgress(selectedDate)
            }
        }
    }

    private fun getTodayKey(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    }

    private fun saveTodaySnapshot() {
        val bmi = preferences.getFloat("bmi", 0f)
        val weight = preferences.getFloat("weight", 0f)
        val calories = preferences.getFloat("calories", 0f)

        preferences.edit()
            .putFloat("history_${getTodayKey()}_bmi", bmi)
            .putFloat("history_${getTodayKey()}_weight", weight)
            .putFloat("history_${getTodayKey()}_calories", calories)
            .putBoolean("history_${getTodayKey()}_saved", true)
            .apply()
    }

    private fun updateProgress(dateKey: String) {

        val hasRecord = preferences.getBoolean(
            "history_${dateKey}_saved",
            false
        )

        if (!hasRecord) {
            bmiTextView.text = "BMI: No record"
            weightTextView.text = "Weight: No record"
            caloriesTextView.text = "Calories: No record"
            statusTextView.text = "No health record available for this date."

            updateWeightButton.isEnabled = false
            updateWeightEditText.isEnabled = false
            return
        }

        val bmi = preferences.getFloat("history_${dateKey}_bmi", 0f)
        val weight = preferences.getFloat("history_${dateKey}_weight", 0f)
        val calories = preferences.getFloat("history_${dateKey}_calories", 0f)

        bmiTextView.text = if (bmi > 0f) {
            "BMI: %.1f".format(Locale.getDefault(), bmi)
        } else {
            "BMI: Not calculated"
        }

        weightTextView.text = if (weight > 0f) {
            "Current Weight: %.1f kg".format(Locale.getDefault(), weight)
        } else {
            "Current Weight: Not entered"
        }

        caloriesTextView.text = if (calories > 0f) {
            "Daily Calories: %.0f kcal".format(Locale.getDefault(), calories)
        } else {
            "Daily Calories: Not calculated"
        }

        statusTextView.text = when {
            bmi <= 0f -> "Calculate your BMI in Health Profile."
            bmi < 18.5f -> "BMI Category: Underweight"
            bmi < 25f -> "BMI Category: Normal range"
            bmi < 30f -> "BMI Category: Overweight"
            else -> "BMI Category: Obesity range"
        }

        val isToday = dateKey == getTodayKey()
        updateWeightButton.isEnabled = isToday
        updateWeightEditText.isEnabled = isToday

        if (!isToday) {
            updateWeightEditText.hint = "Weight update is for today only"
        } else {
            updateWeightEditText.hint = "Enter current weight (kg)"
        }
    }

    private fun saveUpdatedWeight() {
        val weightText = updateWeightEditText.text.toString().trim()
        val newWeight = weightText.toFloatOrNull()

        if (newWeight == null || newWeight <= 0f) {
            Toast.makeText(
                this,
                "Please enter a valid weight",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        preferences.edit()
            .putFloat("weight", newWeight)
            .apply()

        saveTodaySnapshot()

        updateWeightEditText.text.clear()
        updateProgress(getTodayKey())

        Toast.makeText(
            this,
            "Weight updated successfully",
            Toast.LENGTH_SHORT
        ).show()
    }

    companion object {
        const val EXTRA_PROGRESS_DATE = "progress_date"
    }
}

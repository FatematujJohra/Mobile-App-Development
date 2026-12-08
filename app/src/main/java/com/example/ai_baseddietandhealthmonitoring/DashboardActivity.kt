package com.example.ai_baseddietandhealthmonitoring

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class DashboardActivity : AppCompatActivity() {

    private lateinit var bmiTextView: TextView
    private lateinit var weightTextView: TextView
    private lateinit var caloriesTextView: TextView
    private lateinit var stepsTextView: TextView
    private lateinit var homeDateTextView: TextView

    private lateinit var preferences: android.content.SharedPreferences

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)

        preferences = getSharedPreferences("HealthData", MODE_PRIVATE)

        bmiTextView = findViewById(R.id.bmiTextView)
        weightTextView = findViewById(R.id.weightTextView)
        caloriesTextView = findViewById(R.id.caloriesTextView)
        stepsTextView = findViewById(R.id.stepsTextView)
        homeDateTextView = findViewById(R.id.homeDateTextView)

        loadHealthData()
        setupButtons()
        setupBottomNavigation()

        homeDateTextView.text = SimpleDateFormat(
            "EEEE, dd MMMM yyyy",
            Locale.getDefault()
        ).format(Calendar.getInstance().time)

    }

    private fun loadHealthData() {
        val bmi = preferences.getFloat("bmi", 0f)
        val weight = preferences.getFloat("weight", 0f)
        val calories = preferences.getFloat("calories", 0f)

        bmiTextView.text = if (bmi > 0) {
            String.format(Locale.getDefault(), "%.1f", bmi)
        } else "--"

        weightTextView.text = if (weight > 0) {
            String.format(Locale.getDefault(), "%.1f kg", weight)
        } else "-- kg"

        caloriesTextView.text = if (calories > 0) {
            "${calories.toInt()} kcal"
        } else "0 kcal"

        try {
            val todaySteps = StepRepository(this).getSteps(todayKey)
            stepsTextView.text = todaySteps.toString()
        } catch (e: Exception) {
            stepsTextView.text = "0"
        }
    }

    private val todayKey: String
        get() = SimpleDateFormat(
            "yyyy-MM-dd",
            Locale.getDefault()
        ).format(Calendar.getInstance().time)

    private fun setupButtons() {

        findViewById<Button>(R.id.profileButton).setOnClickListener {
            openActivity(HealthProfileActivity::class.java)
        }

        findViewById<Button>(R.id.recommendationButton).setOnClickListener {
            val savedCalories = when (val value = preferences.all["calories"]) {
                is Number -> value.toInt()
                else -> 2000
            }
            val intent = Intent(this, RecommendationActivity::class.java)
            intent.putExtra(
                "calorie_goal",
                savedCalories
            )
            intent.putExtra("consumed_calories", 0)
            intent.putExtra("goal", "maintain")
            startActivity(intent)
        }

        findViewById<View>(R.id.stepCounterQuickAccessButton).setOnClickListener {
            openActivity(StepCounterActivity::class.java)
        }

        findViewById<View>(R.id.aiAssistantQuickAccessButton).setOnClickListener {
            openActivity(AiChatActivity::class.java)
        }

        findViewById<Button>(R.id.chooseProgressDateButton).setOnClickListener {
            showDatePicker()
        }

    }

    private fun setupBottomNavigation() {

        findViewById<Button>(R.id.bottomHome).setOnClickListener {
            Toast.makeText(this, "You are on Home", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.bottomDiet).setOnClickListener {
            openActivity(FoodTrackerActivity::class.java)
        }

        findViewById<Button>(R.id.bottomProgress).setOnClickListener {
            openActivity(ProgressActivity::class.java)
        }

        findViewById<Button>(R.id.bottomCommunity).setOnClickListener {
            openActivity(CommunityActivity::class.java)
        }

        findViewById<Button>(R.id.bottomMore).setOnClickListener {
            openActivity(MoreFeaturesActivity::class.java)
        }
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance()

        DatePickerDialog(
            this,
            { _, year, month, day ->
                calendar.set(year, month, day)

                homeDateTextView.text = SimpleDateFormat(
                    "EEEE, dd MMMM yyyy",
                    Locale.getDefault()
                ).format(calendar.time)

                Toast.makeText(
                    this,
                    "Selected date updated",
                    Toast.LENGTH_SHORT
                ).show()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun openActivity(activityClass: Class<*>) {
        startActivity(Intent(this, activityClass))
    }

    override fun onResume() {
        super.onResume()

        if (::preferences.isInitialized) {
            loadHealthData()
        }

    }
}

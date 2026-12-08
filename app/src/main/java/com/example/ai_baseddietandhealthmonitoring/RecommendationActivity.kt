package com.example.ai_baseddietandhealthmonitoring

import android.content.SharedPreferences
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RecommendationActivity : AppCompatActivity() {

    private lateinit var contentLayout: LinearLayout
    private lateinit var summaryText: TextView

    private var calorieGoal = 2000
    private var consumedCalories = 0
    private var goal = "maintain"

    private var heightCm = 0.0
    private var weightKg = 0.0
    private var bmi = 0.0
    private var age = 0
    private var displayedFoodNames = emptySet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        calorieGoal = intent.getIntExtra("calorie_goal", 2000)
        goal = intent.getStringExtra("goal") ?: "maintain"

        createUI()
        loadHealthData()
        showRecommendations()
    }

    override fun onResume() {
        super.onResume()

        if (::contentLayout.isInitialized) {
            loadHealthData()
            showRecommendations()
        }
    }

    private fun createUI() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(getColor(R.color.app_background))
        }

        val title = TextView(this).apply {
            text = "Food Recommendations"
            textSize = 24f
            setTextColor(getColor(R.color.text_accent))
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(16))
        }

        summaryText = TextView(this).apply {
            textSize = 16f
            setTextColor(getColor(R.color.text_primary))
            setPadding(8, 8, 8, 16)
        }

        contentLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(contentLayout)
        }

        val refreshButton = Button(this).apply {
            text = "Refresh Recommendations"

            setOnClickListener {
                loadHealthData()
                val previousFoodNames = displayedFoodNames
                showRecommendations(excludeCurrent = true)
                if (displayedFoodNames == previousFoodNames) {
                    Toast.makeText(
                        this@RecommendationActivity,
                        "No different food options fit your remaining calories.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        root.addView(title)
        root.addView(summaryText)
        root.addView(scrollView)
        root.addView(refreshButton)

        setContentView(root)
    }

    private fun loadHealthData() {

        val preferences = getSharedPreferences(
            "HealthData",
            MODE_PRIVATE
        )

        heightCm = readDouble(
            preferences,
            listOf("height_cm", "heightCm", "height")
        )

        weightKg = readDouble(
            preferences,
            listOf("weight", "weightKg", "weight_kg")
        )
        age = readDouble(preferences, listOf("age")).toInt()

        // Convert metres into centimetres if necessary.
        if (heightCm in 0.1..3.0) {
            heightCm *= 100.0
        }

        // Calculate BMI using the latest profile values.
        bmi = readDouble(preferences, listOf("bmi")).takeIf { it > 0 }
            ?: if (heightCm > 0 && weightKg > 0) {

            val heightMetres = heightCm / 100.0

            weightKg / (heightMetres * heightMetres)

        } else {
            0.0
        }

        val savedCalories = readDouble(
            preferences,
            listOf("calories")
        ).takeIf { it > 0 }?.toInt() ?: calorieGoal

        if (savedCalories > 0) {
            calorieGoal = savedCalories
        }
    }

    private fun readDouble(
        preferences: SharedPreferences,
        keys: List<String>
    ): Double {

        for (key in keys) {

            if (preferences.contains(key)) {

                val value = preferences.all[key]

                val number = when (value) {
                    is Number -> value.toDouble()
                    is String -> value.toDoubleOrNull() ?: 0.0
                    else -> 0.0
                }

                if (number > 0) {
                    return number
                }
            }
        }

        return 0.0
    }

    private fun getTodayConsumedCalories(): Int {

        val preferences = getSharedPreferences(
            "food_tracker",
            MODE_PRIVATE
        )

        val date = SimpleDateFormat(
            "yyyy-MM-dd",
            Locale.getDefault()
        ).format(Date())

        val savedFoods = preferences.getString(date, "[]") ?: "[]"

        return try {

            val foodsArray = JSONArray(savedFoods)
            var totalCalories = 0

            for (i in 0 until foodsArray.length()) {

                val food = foodsArray.getJSONObject(i)

                totalCalories += food
                    .optDouble("calories", 0.0)
                    .toInt()
            }

            totalCalories

        } catch (e: Exception) {
            0
        }
    }

    private fun showRecommendations(excludeCurrent: Boolean = false) {

        consumedCalories = getTodayConsumedCalories()

        val remainingCalories =
            (calorieGoal - consumedCalories).coerceAtLeast(0)

        val heightText = if (heightCm > 0) {
            String.format(Locale.getDefault(), "%.1f cm", heightCm)
        } else {
            "Not entered"
        }

        val weightText = if (weightKg > 0) {
            String.format(Locale.getDefault(), "%.1f kg", weightKg)
        } else {
            "Not entered"
        }

        val bmiText = if (bmi > 0) {
            String.format(Locale.getDefault(), "%.1f", bmi)
        } else {
            "Not available"
        }

        summaryText.text = """
            Height: $heightText
            Weight: $weightText
            BMI: $bmiText
            Age: ${if (age > 0) "$age years" else "Not entered"}

            Daily calorie goal: $calorieGoal kcal
            Consumed today: $consumedCalories kcal
            Remaining: $remainingCalories kcal
            Goal: $goal

            Suggestions use your saved profile and remaining calorie allowance.
            BMI is a screening measure, not a diagnosis.
        """.trimIndent()

        contentLayout.removeAllViews()

        val recommendations =
            FoodRecommendationEngine.getRecommendations(
                dailyCalorieGoal = calorieGoal,
                goal = goal,
                heightCm = heightCm,
                weightKg = weightKg,
                bmi = bmi,
                age = age,
                remainingCalories = remainingCalories,
                excludedFoodNames = if (excludeCurrent) displayedFoodNames else emptySet()
            )

        if (recommendations.isEmpty()) {
            displayedFoodNames = emptySet()

            val message = TextView(this).apply {
                text = "No sample food is available within the current remaining calorie allowance."
                textSize = 16f
                setTextColor(getColor(R.color.text_accent))
                setPadding(12, 12, 12, 12)
            }

            contentLayout.addView(message)
            return
        }

        displayedFoodNames = recommendations.map { it.name }.toSet()

        recommendations.forEach { food ->

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16, 16, 16, 16)
                setBackgroundColor(getColor(R.color.surface_card))
            }

            val name = TextView(this).apply {
                text = food.name
                textSize = 20f
                setTextColor(getColor(R.color.text_accent))
            }

            val details = TextView(this).apply {

                text = """
                    Calories: ${food.calories} kcal
                    Protein: ${food.protein} g
                    Carbs: ${food.carbs} g
                    Fat: ${food.fat} g

                    ${food.reason}
                """.trimIndent()

                textSize = 14f
                setTextColor(getColor(R.color.text_primary))
                setPadding(0, 8, 0, 0)
            }

            card.addView(name)
            card.addView(details)

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = 16
            }

            contentLayout.addView(card, params)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

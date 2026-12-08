package com.example.ai_baseddietandhealthmonitoring

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.pow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HealthProfileActivity : AppCompatActivity() {

    private lateinit var heightUnitSpinner: Spinner
    private lateinit var heightCmEditText: EditText
    private lateinit var heightFeetEditText: EditText
    private lateinit var heightInchEditText: EditText

    private lateinit var weightEditText: EditText
    private lateinit var weightUnitSpinner: Spinner

    private lateinit var ageEditText: EditText
    private lateinit var sexSpinner: Spinner
    private lateinit var activityLevelSpinner: Spinner

    private lateinit var calculateBMIButton: Button
    private lateinit var saveProfileButton: Button

    private lateinit var bmiTextView: TextView
    private lateinit var caloriesTextView: TextView

    private var calculatedBMI = 0.0
    private var calculatedCalories = 0.0


    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_health_profile)


        // -----------------------------
        // FIND VIEWS
        // -----------------------------

        ageEditText =
            findViewById(R.id.ageEditText)

        sexSpinner =
            findViewById(R.id.sexSpinner)

        heightUnitSpinner =
            findViewById(R.id.heightUnitSpinner)

        heightCmEditText =
            findViewById(R.id.heightCmEditText)

        heightFeetEditText =
            findViewById(R.id.heightFeetEditText)

        heightInchEditText =
            findViewById(R.id.heightInchEditText)

        weightEditText =
            findViewById(R.id.weightEditText)

        weightUnitSpinner =
            findViewById(R.id.weightUnitSpinner)

        activityLevelSpinner =
            findViewById(R.id.activityLevelSpinner)

        calculateBMIButton =
            findViewById(R.id.calculateBMIButton)

        saveProfileButton =
            findViewById(R.id.saveProfileButton)

        bmiTextView =
            findViewById(R.id.bmiTextView)

        caloriesTextView =
            findViewById(R.id.caloriesTextView)


        // -----------------------------
        // SEX
        // -----------------------------

        val sexList = arrayOf(
            "Male",
            "Female"
        )

        sexSpinner.adapter = themedSpinnerAdapter(sexList)


        // -----------------------------
        // HEIGHT UNIT
        // -----------------------------

        val heightUnits = arrayOf(
            "cm",
            "feet & inch"
        )

        heightUnitSpinner.adapter = themedSpinnerAdapter(heightUnits)


        heightUnitSpinner.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {

                    if (position == 0) {

                        // CM

                        heightCmEditText.visibility =
                            View.VISIBLE

                        heightFeetEditText.visibility =
                            View.GONE

                        heightInchEditText.visibility =
                            View.GONE

                    } else {

                        // FEET + INCH

                        heightCmEditText.visibility =
                            View.GONE

                        heightFeetEditText.visibility =
                            View.VISIBLE

                        heightInchEditText.visibility =
                            View.VISIBLE
                    }
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {
                }
            }


        // -----------------------------
        // WEIGHT UNIT
        // -----------------------------

        val weightUnits = arrayOf(
            "kg",
            "lb"
        )

        weightUnitSpinner.adapter = themedSpinnerAdapter(weightUnits)


        // -----------------------------
        // ACTIVITY LEVEL
        // -----------------------------

        val activityLevels = arrayOf(
            "Sedentary",
            "Lightly Active",
            "Moderately Active",
            "Very Active",
            "Extra Active"
        )

        activityLevelSpinner.adapter = themedSpinnerAdapter(activityLevels)

        loadSavedProfile()


        // -----------------------------
        // CALCULATE BMI + CALORIES
        // -----------------------------

        calculateBMIButton.setOnClickListener {

            // AGE

            val ageText =
                ageEditText.text.toString().trim()

            if (ageText.isEmpty()) {

                Toast.makeText(
                    this,
                    "Please enter your age",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            val age =
                ageText.toDoubleOrNull()

            if (age == null || age <= 0) {

                Toast.makeText(
                    this,
                    "Please enter a valid age",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }


            // WEIGHT

            val weightText =
                weightEditText.text.toString().trim()

            if (weightText.isEmpty()) {

                Toast.makeText(
                    this,
                    "Please enter your weight",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }

            val weightInput =
                weightText.toDoubleOrNull()

            if (
                weightInput == null ||
                weightInput <= 0
            ) {

                Toast.makeText(
                    this,
                    "Please enter a valid weight",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }


            // CONVERT WEIGHT TO KG

            val weightKg: Double

            if (
                weightUnitSpinner.selectedItemPosition == 0
            ) {

                weightKg = weightInput

            } else {

                weightKg =
                    weightInput * 0.453592
            }


            // -----------------------------
            // HEIGHT
            // -----------------------------

            val heightCm: Double

            if (
                heightUnitSpinner.selectedItemPosition == 0
            ) {

                // CM

                val heightText =
                    heightCmEditText.text.toString().trim()

                if (heightText.isEmpty()) {

                    Toast.makeText(
                        this,
                        "Please enter your height",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@setOnClickListener
                }

                val cm =
                    heightText.toDoubleOrNull()

                if (
                    cm == null ||
                    cm <= 0
                ) {

                    Toast.makeText(
                        this,
                        "Please enter a valid height",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@setOnClickListener
                }

                heightCm = cm

            } else {

                // FEET + INCH

                val feetText =
                    heightFeetEditText.text.toString().trim()

                val inchText =
                    heightInchEditText.text.toString().trim()

                if (
                    feetText.isEmpty() ||
                    inchText.isEmpty()
                ) {

                    Toast.makeText(
                        this,
                        "Please enter feet and inch",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@setOnClickListener
                }

                val feet =
                    feetText.toDoubleOrNull()

                val inch =
                    inchText.toDoubleOrNull()

                if (
                    feet == null ||
                    inch == null ||
                    feet <= 0 ||
                    inch < 0
                ) {

                    Toast.makeText(
                        this,
                        "Please enter valid height",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@setOnClickListener
                }

                val totalInches =
                    (feet * 12) + inch

                heightCm =
                    totalInches * 2.54
            }


            // -----------------------------
            // BMI
            // -----------------------------

            val heightMeters =
                heightCm / 100.0

            calculatedBMI =
                weightKg / heightMeters.pow(2)
            calculatedHeightCm = heightCm
            calculatedAge = age.toInt()
            calculatedSex =
                if (sexSpinner.selectedItemPosition == 0) "Male" else "Female"
            calculatedActivityLevel = activityLevelSpinner.selectedItemPosition


            bmiTextView.text =
                String.format(
                    "Your BMI: %.1f",
                    calculatedBMI
                )


            // -----------------------------
            // BMR
            // -----------------------------

            val bmr: Double

            if (
                sexSpinner.selectedItemPosition == 0
            ) {

                // MALE

                bmr =
                    (10 * weightKg) +
                            (6.25 * heightCm) -
                            (5 * age) +
                            5

            } else {

                // FEMALE

                bmr =
                    (10 * weightKg) +
                            (6.25 * heightCm) -
                            (5 * age) -
                            161
            }


            // -----------------------------
            // ACTIVITY MULTIPLIER
            // -----------------------------

            val activityMultiplier: Double

            when (
                activityLevelSpinner.selectedItemPosition
            ) {

                0 -> {
                    activityMultiplier = 1.2
                }

                1 -> {
                    activityMultiplier = 1.375
                }

                2 -> {
                    activityMultiplier = 1.55
                }

                3 -> {
                    activityMultiplier = 1.725
                }

                else -> {
                    activityMultiplier = 1.9
                }
            }


            // -----------------------------
            // DAILY CALORIES
            // -----------------------------

            calculatedCalories =
                bmr * activityMultiplier


            caloriesTextView.text =
                String.format(
                    "Daily Calories: %.0f kcal",
                    calculatedCalories
                )
        }


        // -----------------------------
        // SAVE PROFILE
        // -----------------------------

        saveProfileButton.setOnClickListener {

            if (calculatedBMI <= 0) {

                Toast.makeText(
                    this,
                    "Please calculate BMI first",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }


            val weightText =
                weightEditText.text.toString().trim()

            val weightInput =
                weightText.toDoubleOrNull()

            if (
                weightInput == null ||
                weightInput <= 0
            ) {

                Toast.makeText(
                    this,
                    "Please enter a valid weight",
                    Toast.LENGTH_SHORT
                ).show()

                return@setOnClickListener
            }


            val weightKg: Double

            if (
                weightUnitSpinner.selectedItemPosition == 0
            ) {

                weightKg = weightInput

            } else {

                weightKg =
                    weightInput * 0.453592
            }


            // SAVE

            val preferences =
                getSharedPreferences(
                    "HealthData",
                    MODE_PRIVATE
                )

            val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            preferences.edit()
                .putFloat(
                    "bmi",
                    calculatedBMI.toFloat()
                )
                .putFloat(
                    "height_cm",
                    calculatedHeightCm.toFloat()
                )
                .putFloat(
                    "weight",
                    weightKg.toFloat()
                )
                .putInt("age", calculatedAge)
                .putString("sex", calculatedSex)
                .putInt("activity_level", calculatedActivityLevel)
                .putFloat(
                    "calories",
                    calculatedCalories.toFloat()
                )
                .putFloat("history_${todayKey}_bmi", calculatedBMI.toFloat())
                .putFloat("history_${todayKey}_weight", weightKg.toFloat())
                .putFloat("history_${todayKey}_calories", calculatedCalories.toFloat())
                .putBoolean("history_${todayKey}_saved", true)
                .apply()


            // HOME

            val intent =
                Intent(
                    this,
                    DashboardActivity::class.java
                )

            startActivity(intent)

            finish()
        }
    }

    private var calculatedHeightCm = 0.0
    private var calculatedAge = 0
    private var calculatedSex = "Male"
    private var calculatedActivityLevel = 0

    private fun themedSpinnerAdapter(items: Array<String>) =
        object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            items
        ) {
            init {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }

            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup) =
                (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(getColor(R.color.text_primary))
                }

            override fun getDropDownView(
                position: Int,
                convertView: View?,
                parent: android.view.ViewGroup
            ) = (super.getDropDownView(position, convertView, parent) as TextView).apply {
                setTextColor(getColor(R.color.text_primary))
                setBackgroundColor(getColor(R.color.surface_card))
            }
        }

    private fun loadSavedProfile() {
        val preferences = getSharedPreferences("HealthData", MODE_PRIVATE)
        if (!preferences.contains("height_cm")) return

        val heightCm = preferences.getFloat("height_cm", 0f)
        val weightKg = preferences.getFloat("weight", 0f)
        val age = preferences.getInt("age", 0)
        if (heightCm <= 0f || weightKg <= 0f || age <= 0) return

        heightUnitSpinner.setSelection(0)
        heightCmEditText.setText(heightCm.toString())
        weightUnitSpinner.setSelection(0)
        weightEditText.setText(weightKg.toString())
        ageEditText.setText(age.toString())
        sexSpinner.setSelection(
            if (preferences.getString("sex", "Male") == "Female") 1 else 0
        )
        activityLevelSpinner.setSelection(
            preferences.getInt("activity_level", 0).coerceIn(0, 4)
        )
        calculatedHeightCm = heightCm.toDouble()
        calculatedAge = age
        calculatedSex = preferences.getString("sex", "Male") ?: "Male"
        calculatedActivityLevel = preferences.getInt("activity_level", 0).coerceIn(0, 4)
        calculatedBMI = preferences.getFloat("bmi", 0f).toDouble()
        calculatedCalories = preferences.getFloat("calories", 0f).toDouble()
        bmiTextView.text = String.format("Your BMI: %.1f", calculatedBMI)
        caloriesTextView.text = String.format(
            "Daily Calories: %.0f kcal",
            calculatedCalories
        )
    }
}
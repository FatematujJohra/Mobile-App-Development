package com.example.ai_baseddietandhealthmonitoring

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun formatNutrientNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString()
    else String.format(Locale.US, "%.1f", value)

data class FoodItem(
    val name: String,
    val calories: Int,
    val carbs: Float,
    val protein: Float,
    val fat: Float,
    val meal: String
)

class FoodTrackerActivity : AppCompatActivity() {

    private val purple by lazy { getColor(R.color.text_accent) }
    private val darkPurple by lazy { getColor(R.color.text_primary) }
    private val pageBackground by lazy { getColor(R.color.app_background) }

    private lateinit var repository: FoodRepository
    private lateinit var foodListLayout: LinearLayout
    private lateinit var totalCaloriesText: TextView
    private lateinit var selectedDateText: TextView
    private lateinit var foodDateHeading: TextView
    private lateinit var foodNameInput: EditText
    private lateinit var caloriesInput: EditText
    private lateinit var carbsInput: EditText
    private lateinit var proteinInput: EditText
    private lateinit var fatInput: EditText
    private lateinit var mealSpinner: Spinner

    private val foods = mutableListOf<FoodItem>()
    private var selectedDate = todayKey()

    private val barcodeScannerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->

            val data = result.data

            if (result.resultCode == RESULT_OK && data != null) {

                foodNameInput.setText(
                    data.getStringExtra(
                        BarcodeScannerActivity.EXTRA_FOOD_NAME
                    ).orEmpty()
                )

                setOptionalNutritionField(
                    caloriesInput,
                    data,
                    BarcodeScannerActivity.EXTRA_CALORIES,
                    integer = true
                )

                setOptionalNutritionField(
                    carbsInput,
                    data,
                    BarcodeScannerActivity.EXTRA_CARBS
                )

                setOptionalNutritionField(
                    proteinInput,
                    data,
                    BarcodeScannerActivity.EXTRA_PROTEIN
                )

                setOptionalNutritionField(
                    fatInput,
                    data,
                    BarcodeScannerActivity.EXTRA_FAT
                )

                val barcode =
                    data.getStringExtra(BarcodeScannerActivity.EXTRA_BARCODE)

                val missingCalories =
                    !data.hasExtra(BarcodeScannerActivity.EXTRA_CALORIES)

                Toast.makeText(
                    this,
                    if (missingCalories) {
                        "Barcode $barcode scanned. Product details aren't listed; enter the food name and calories."
                    } else {
                        "Food details filled. Select a meal and tap Add Food."
                    },
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        repository = FoodRepository(this)

        selectedDate = getSharedPreferences(
            "food_tracker",
            MODE_PRIVATE
        ).getString(SELECTED_DATE_KEY, todayKey())
            ?.takeIf {
                isValidDateKey(it) && it <= todayKey()
            } ?: todayKey()

        createScreen()
        loadSelectedDate()
    }

    private fun createScreen() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        // Header

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(38), dp(24), dp(30))
            setBackgroundColor(
                getColor(R.color.food_tracker_header)
            )

            addView(TextView(this@FoodTrackerActivity).apply {
                text = "FOOD TRACKER"
                textSize = 28f
                setTextColor(Color.WHITE)
                setTypeface(typeface, Typeface.BOLD)
            })

            addView(TextView(this@FoodTrackerActivity).apply {
                text = "Track meals and daily nutrition"
                textSize = 15f
                setTextColor(0xFFE8DFFF.toInt())
                setPadding(0, dp(8), 0, 0)
            })
        }

        root.addView(header, rowParams())

        // Main content

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(28))
        }

        content.addView(TextView(this).apply {
            text = "Your Nutrition"
            textSize = 21f
            setTextColor(darkPurple)
            setTypeface(typeface, Typeface.BOLD)
        })

        content.addView(TextView(this).apply {
            text = "Log meals and keep track of your daily nutrition."
            textSize = 14f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(4), 0, dp(16))
        })

        selectedDateText = TextView(this).apply {
            textSize = 16f
            setTextColor(darkPurple)
            gravity = Gravity.CENTER_VERTICAL
        }

        content.addView(selectedDateText, rowParams())

        content.addView(
            actionButton("Choose a date") {
                showDatePicker()
            },
            rowParams(top = 8)
        )

        // Meal entry card

        val mealEntryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))

            background = GradientDrawable().apply {
                setColor(getColor(R.color.surface_card))
                cornerRadius = dp(20).toFloat()
                setStroke(
                    dp(1),
                    getColor(R.color.community_border)
                )
            }
        }

        content.addView(
            mealEntryCard,
            rowParams(top = 8)
        )

        mealEntryCard.addView(TextView(this).apply {
            text = "Add a meal"
            textSize = 20f
            setTextColor(darkPurple)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, 0, 0, dp(12))
        })

        // LARGE FOOD NAME BOX

        foodNameInput = input(
            "Food name",
            InputType.TYPE_CLASS_TEXT,
            largeCardStyle = true
        )

        // LARGE CALORIES BOX

        caloriesInput = input(
            "Calories (kcal)",
            InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL,
            largeCardStyle = true
        )

        // Macro fields

        carbsInput = input(
            "Carbohydrates (g)",
            InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL
        )

        proteinInput = input(
            "Protein (g)",
            InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL
        )

        fatInput = input(
            "Fat (g)",
            InputType.TYPE_CLASS_NUMBER or
                    InputType.TYPE_NUMBER_FLAG_DECIMAL
        )

        // Food Name and Calories use large card-like height

        mealEntryCard.addView(
            foodNameInput,
            largeInputParams(bottom = 14)
        )

        mealEntryCard.addView(
            caloriesInput,
            largeInputParams(bottom = 14)
        )

        // Macro row

        val macroRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        listOf(
            carbsInput,
            proteinInput,
            fatInput
        ).forEach { editText ->

            macroRow.addView(
                editText,
                LinearLayout.LayoutParams(
                    0,
                    dp(64),
                    1f
                ).apply {
                    marginEnd = dp(6)
                }
            )
        }

        mealEntryCard.addView(
            macroRow,
            rowParams(bottom = 8)
        )

        // Meal selector

        mealSpinner = Spinner(this).apply {
            adapter = themedMealAdapter()
            background = getDrawable(R.drawable.bg_profile_input)
            minimumHeight = dp(64)
            setPadding(dp(12), 0, dp(12), 0)
        }

        mealEntryCard.addView(
            mealSpinner,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(64)
            ).apply {
                marginStart = -dp(8)
                marginEnd = -dp(8)
                bottomMargin = dp(8)
            }
        )

        // Barcode button

        mealEntryCard.addView(
            actionButton("Scan food barcode") {
                barcodeScannerLauncher.launch(
                    Intent(
                        this,
                        BarcodeScannerActivity::class.java
                    )
                )
            },
            rowParams(bottom = 8)
        )

        // Add food button

        mealEntryCard.addView(
            actionButton("Add Food") {
                addFood()
            },
            rowParams()
        )

        // Total calories card

        totalCaloriesText = TextView(this).apply {
            textSize = 19f
            setTextColor(purple)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(18), dp(16), dp(18), dp(16))

            background = GradientDrawable().apply {
                setColor(getColor(R.color.surface_card))
                cornerRadius = dp(18).toFloat()
                setStroke(
                    dp(1),
                    getColor(R.color.community_border)
                )
            }
        }

        content.addView(
            totalCaloriesText,
            rowParams(top = 16)
        )

        // Food date heading

        foodDateHeading = TextView(this).apply {
            textSize = 20f
            setTextColor(darkPurple)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(8), 0, dp(8))
        }

        content.addView(foodDateHeading)

        foodListLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        content.addView(foodListLayout)

        val scrollView = ScrollView(this).apply {
            setBackgroundColor(pageBackground)
            isFillViewport = true
            root.addView(content, rowParams())
            addView(root)
        }

        setContentView(scrollView)
    }

    // Input design

    private fun input(
        hintText: String,
        type: Int,
        largeCardStyle: Boolean = false
    ) = EditText(this).apply {

        hint = hintText
        inputType = type

        textSize = if (largeCardStyle) 22f else 16f

        setTextColor(darkPurple)

        setHintTextColor(
            getColor(R.color.text_secondary)
        )

        setTypeface(
            typeface,
            if (largeCardStyle) Typeface.BOLD else Typeface.NORMAL
        )

        gravity = Gravity.CENTER_VERTICAL

        background = if (largeCardStyle) {
            largeInputBackground()
        } else {
            fieldBackground()
        }

        setPadding(
            dp(if (largeCardStyle) 22 else 16),
            0,
            dp(16),
            0
        )

        setSingleLine(true)
    }

    // BMI / Current Weight style large box

    private fun largeInputBackground() =
        GradientDrawable().apply {

            setColor(
                getColor(R.color.surface_card)
            )

            cornerRadius = dp(20).toFloat()

            setStroke(
                dp(1),
                getColor(R.color.community_border)
            )
        }

    // Normal macro input background

    private fun fieldBackground() =
        GradientDrawable().apply {

            setColor(
                getColor(R.color.surface_card)
            )

            cornerRadius = dp(16).toFloat()

            setStroke(
                dp(2),
                getColor(R.color.text_accent)
            )
        }

    // Fixed large height so EditText looks like a card

    private fun largeInputParams(
        bottom: Int = 0
    ) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        dp(96)
    ).apply {

        if (bottom > 0) {
            bottomMargin = dp(bottom)
        }
    }

    private fun themedMealAdapter() =
        object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            listOf("Breakfast", "Lunch", "Dinner", "Snack")
        ) {

            init {
                setDropDownViewResource(
                    android.R.layout.simple_spinner_dropdown_item
                )
            }

            override fun getView(
                position: Int,
                convertView: android.view.View?,
                parent: android.view.ViewGroup
            ) = (
                    super.getView(
                        position,
                        convertView,
                        parent
                    ) as TextView
                    ).apply {
                    setTextColor(
                        getColor(R.color.text_primary)
                    )
                }

            override fun getDropDownView(
                position: Int,
                convertView: android.view.View?,
                parent: android.view.ViewGroup
            ) = (
                    super.getDropDownView(
                        position,
                        convertView,
                        parent
                    ) as TextView
                    ).apply {

                    setTextColor(
                        getColor(R.color.text_primary)
                    )

                    setBackgroundColor(
                        getColor(R.color.surface_card)
                    )
                }
        }

    private fun actionButton(
        label: String,
        action: () -> Unit
    ) = Button(this).apply {

        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)

        backgroundTintList =
            android.content.res.ColorStateList.valueOf(purple)

        setOnClickListener {
            action()
        }
    }

    private fun addFood() {

        val name = foodNameInput.text.toString().trim()

        val calories = caloriesInput.text
            .toString()
            .trim()
            .toFloatOrNull()

        val carbs = carbsInput.text
            .toString()
            .trim()
            .toFloatOrNull() ?: 0f

        val protein = proteinInput.text
            .toString()
            .trim()
            .toFloatOrNull() ?: 0f

        val fat = fatInput.text
            .toString()
            .trim()
            .toFloatOrNull() ?: 0f

        if (name.isEmpty()) {
            foodNameInput.error = "Enter a food name"
            return
        }

        if (
            calories == null ||
            calories < 0f ||
            carbs < 0f ||
            protein < 0f ||
            fat < 0f
        ) {
            caloriesInput.error =
                "Enter valid non-negative nutrition values"
            return
        }

        foods.add(
            FoodItem(
                name = name,
                calories = calories.toInt(),
                carbs = carbs,
                protein = protein,
                fat = fat,
                meal = mealSpinner.selectedItem.toString()
            )
        )

        repository.saveFoods(
            selectedDate,
            foods
        )

        clearInputs()
        renderFoods()

        Toast.makeText(
            this,
            "Food saved for ${displayDate(selectedDate)}.",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun clearInputs() {

        foodNameInput.text.clear()
        caloriesInput.text.clear()
        carbsInput.text.clear()
        proteinInput.text.clear()
        fatInput.text.clear()

        foodNameInput.requestFocus()
    }

    private fun setOptionalNutritionField(
        field: EditText,
        data: Intent,
        key: String,
        integer: Boolean = false
    ) {

        if (!data.hasExtra(key)) {
            field.text.clear()
            return
        }

        val value = data.getDoubleExtra(
            key,
            Double.NaN
        )

        if (!value.isFinite()) {
            field.text.clear()
        } else if (integer) {
            field.setText(value.toInt().toString())
        } else {
            field.setText(
                formatNutrientNumber(value)
            )
        }
    }

    private fun showDatePicker() {

        val calendar = Calendar.getInstance()

        SimpleDateFormat(
            "yyyy-MM-dd",
            Locale.US
        ).parse(selectedDate)?.let {
            calendar.time = it
        }

        val picker = DatePickerDialog(
            this,
            { _, year, month, day ->

                calendar.set(
                    year,
                    month,
                    day
                )

                selectedDate = SimpleDateFormat(
                    "yyyy-MM-dd",
                    Locale.US
                ).format(calendar.time)

                getSharedPreferences(
                    "food_tracker",
                    MODE_PRIVATE
                ).edit()
                    .putString(
                        SELECTED_DATE_KEY,
                        selectedDate
                    )
                    .apply()

                loadSelectedDate()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )

        picker.datePicker.maxDate =
            System.currentTimeMillis()

        picker.show()
    }

    private fun loadSelectedDate() {

        foods.clear()

        foods.addAll(
            repository.loadFoods(selectedDate)
        )

        selectedDateText.text =
            "Selected date: ${displayDate(selectedDate)}"

        foodDateHeading.text =
            "Food on ${displayDate(selectedDate)}"

        renderFoods()
    }

    private fun renderFoods() {

        foodListLayout.removeAllViews()

        val totalCalories = foods.sumOf {
            it.calories
        }

        totalCaloriesText.text =
            "Total: $totalCalories kcal"

        if (foods.isEmpty()) {

            foodListLayout.addView(
                TextView(this).apply {

                    text = "No food logged for this date yet."
                    textSize = 14f

                    setTextColor(
                        getColor(R.color.text_secondary)
                    )

                    setPadding(
                        0,
                        dp(8),
                        0,
                        dp(8)
                    )
                }
            )

            return
        }

        foods.forEachIndexed { index, food ->

            val card = LinearLayout(this).apply {

                orientation = LinearLayout.HORIZONTAL

                gravity = Gravity.CENTER_VERTICAL

                background = GradientDrawable().apply {

                    setColor(
                        getColor(R.color.surface_card)
                    )

                    cornerRadius = dp(16).toFloat()

                    setStroke(
                        dp(1),
                        getColor(R.color.text_accent)
                    )
                }

                setPadding(
                    dp(12),
                    dp(8),
                    dp(4),
                    dp(8)
                )
            }

            val details = TextView(this).apply {

                text =
                    "${food.meal} · ${food.name}\n" +
                            "${food.calories} kcal  |  C ${
                                formatNutrientNumber(food.carbs.toDouble())
                            }g" +
                            "  P ${
                                formatNutrientNumber(food.protein.toDouble())
                            }g" +
                            "  F ${
                                formatNutrientNumber(food.fat.toDouble())
                            }g"

                textSize = 14f

                setTextColor(
                    getColor(R.color.text_primary)
                )

                setPadding(
                    0,
                    dp(4),
                    0,
                    dp(4)
                )
            }

            card.addView(
                details,
                LinearLayout.LayoutParams(
                    0,
                    -2,
                    1f
                )
            )

            card.addView(
                TextView(this).apply {

                    text = "Delete"
                    textSize = 13f

                    setTextColor(
                        Color.rgb(180, 45, 65)
                    )

                    isClickable = true
                    isFocusable = true

                    setPadding(
                        dp(8),
                        dp(12),
                        dp(8),
                        dp(12)
                    )

                    setOnClickListener {

                        foods.removeAt(index)

                        repository.saveFoods(
                            selectedDate,
                            foods
                        )

                        renderFoods()
                    }
                }
            )

            foodListLayout.addView(
                card,
                rowParams(bottom = 8)
            )
        }
    }

    private fun displayDate(date: String): String =
        SimpleDateFormat(
            "EEE, dd MMM yyyy",
            Locale.getDefault()
        ).format(
            SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
            ).parse(date) ?: Date()
        )

    private fun todayKey(): String =
        SimpleDateFormat(
            "yyyy-MM-dd",
            Locale.US
        ).format(Date())

    private fun isValidDateKey(
        value: String
    ): Boolean {

        val formatter = SimpleDateFormat(
            "yyyy-MM-dd",
            Locale.US
        ).apply {
            isLenient = false
        }

        val position = ParsePosition(0)

        val parsedDate = formatter.parse(
            value,
            position
        ) ?: return false

        return position.index == value.length &&
                formatter.format(parsedDate) == value
    }

    private companion object {
        const val SELECTED_DATE_KEY = "selected_food_date"
    }

    private fun rowParams(
        top: Int = 0,
        bottom: Int = 0
    ) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply {

        if (top > 0) {
            topMargin = dp(top)
        }

        if (bottom > 0) {
            bottomMargin = dp(bottom)
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

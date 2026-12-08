package com.example.ai_baseddietandhealthmonitoring

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.google.firebase.auth.FirebaseAuth
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class HealthReportDay(
    val dateKey: String,
    val foods: List<FoodItem>,
    val bmi: Float?,
    val weightKg: Float?,
    val calorieGoal: Float?,
    val steps: Int?
) {
    val calories: Int
        get() = foods.sumOf { it.calories }
}

private data class HealthReportData(
    val userName: String,
    val startDate: String,
    val endDate: String,
    val heightCm: Float?,
    val age: Int?,
    val sex: String?,
    val bmi: Float?,
    val weightKg: Float?,
    val calorieGoal: Float?,
    val days: List<HealthReportDay>,
    val recommendations: List<RecommendedFood>
) {
    val foodDays: List<HealthReportDay>
        get() = days.filter { it.foods.isNotEmpty() }

    val totalCalories: Int
        get() = foodDays.sumOf { it.calories }

    val trackedSteps: List<Int>
        get() = days.mapNotNull { it.steps }
}

class HealthReportActivity : ComponentActivity() {

    private lateinit var report: HealthReportData

    private val pdfPicker = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) savePdf(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        report = loadReportData()
        showReportPreview()
    }

    private fun loadReportData(): HealthReportData {
        val healthPrefs = getSharedPreferences("HealthData", MODE_PRIVATE)
        val foodPrefs = getSharedPreferences("food_tracker", MODE_PRIVATE)
        val stepPrefs = getSharedPreferences("step_counter", MODE_PRIVATE)
        val foodsRepository = FoodRepository(this)
        val calendar = Calendar.getInstance()
        val endDate = dateKey(calendar.time)
        calendar.add(Calendar.DAY_OF_YEAR, -29)
        val startDate = dateKey(calendar.time)

        val days = (0 until 30).map { offset ->
            val dayCalendar = Calendar.getInstance().apply {
                time = calendar.time
                add(Calendar.DAY_OF_YEAR, offset)
            }
            val key = dateKey(dayCalendar.time)
            val hasHistory = healthPrefs.getBoolean("history_${key}_saved", false)
            val isToday = key == endDate
            HealthReportDay(
                dateKey = key,
                foods = foodsRepository.loadFoods(key),
                bmi = if (hasHistory) {
                    healthPrefs.getFloat("history_${key}_bmi", 0f).takeIf { it > 0f }
                } else if (isToday) {
                    healthPrefs.getFloat("bmi", 0f).takeIf { it > 0f }
                } else null,
                weightKg = if (hasHistory) {
                    healthPrefs.getFloat("history_${key}_weight", 0f).takeIf { it > 0f }
                } else if (isToday) {
                    healthPrefs.getFloat("weight", 0f).takeIf { it > 0f }
                } else null,
                calorieGoal = if (hasHistory) {
                    healthPrefs.getFloat("history_${key}_calories", 0f).takeIf { it > 0f }
                } else if (isToday) {
                    healthPrefs.getFloat("calories", 0f).takeIf { it > 0f }
                } else null,
                steps = if (stepPrefs.contains("steps_$key")) {
                    stepPrefs.getInt("steps_$key", 0)
                } else null
            )
        }

        val height = healthPrefs.getFloat("height_cm", 0f).takeIf { it > 0f }
        val weight = healthPrefs.getFloat("weight", 0f).takeIf { it > 0f }
        val age = healthPrefs.getInt("age", 0).takeIf { it > 0 }
        val bmi = healthPrefs.getFloat("bmi", 0f).takeIf { it > 0f }
        val calorieGoal = healthPrefs.getFloat("calories", 0f).takeIf { it > 0f }
        val user = FirebaseAuth.getInstance().currentUser
        val userName = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "App User"
        val recommendations = FoodRecommendationEngine.getRecommendations(
            dailyCalorieGoal = calorieGoal?.toInt() ?: 2000,
            goal = "maintain",
            heightCm = height?.toDouble() ?: 0.0,
            weightKg = weight?.toDouble() ?: 0.0,
            bmi = bmi?.toDouble() ?: 0.0,
            age = age ?: 0,
            remainingCalories = calorieGoal?.toInt() ?: 2000
        ).take(3)

        return HealthReportData(
            userName = userName,
            startDate = startDate,
            endDate = endDate,
            heightCm = height,
            age = age,
            sex = healthPrefs.getString("sex", null),
            bmi = bmi,
            weightKg = weight,
            calorieGoal = calorieGoal,
            days = days,
            recommendations = recommendations
        )
    }

    private fun showReportPreview() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(0xFFF7F5FC.toInt())
        }
        root.addView(TextView(this).apply {
            text = "30-Day Health Report"
            textSize = 26f
            setTextColor(0xFF49328B.toInt())
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "${displayDate(report.startDate)} – ${displayDate(report.endDate)}"
            textSize = 15f
            setTextColor(0xFF6D6680.toInt())
            setPadding(0, dp(4), 0, dp(16))
        })

        val details = buildString {
            appendLine("USER PROFILE")
            appendLine("Name: ${report.userName}")
            appendLine("Height: ${report.heightCm?.let { "%.1f cm".format(Locale.getDefault(), it) } ?: "Not recorded"}")
            appendLine("Weight: ${report.weightKg?.let { "%.1f kg".format(Locale.getDefault(), it) } ?: "Not recorded"}")
            appendLine("BMI: ${report.bmi?.let { "%.1f (%s)".format(Locale.getDefault(), it, bmiCategory(it)) } ?: "Not recorded"}")
            appendLine("Age: ${report.age?.let { "$it years" } ?: "Not recorded"}")
            appendLine("Sex: ${report.sex ?: "Not recorded"}")
            appendLine("Daily calorie goal: ${report.calorieGoal?.let { "%.0f kcal".format(Locale.getDefault(), it) } ?: "Not recorded"}")
            appendLine()
            appendLine("30-DAY SUMMARY")
            appendLine("Days with food entries: ${report.foodDays.size} / 30")
            appendLine("Logged food calories: ${report.totalCalories} kcal")
            val trackedSteps = report.trackedSteps
            appendLine("Tracked steps: ${if (trackedSteps.isEmpty()) "No step records" else trackedSteps.sum().toString()}")
            appendLine("Health progress records: ${report.days.count { it.weightKg != null || it.bmi != null }} / 30")
            appendLine()
            appendLine("DIET RECOMMENDATIONS")
            if (report.recommendations.isEmpty()) {
                appendLine("No recommendations are available for the current profile.")
            } else {
                report.recommendations.forEach {
                    appendLine("• ${it.name} — ${it.calories} kcal")
                }
            }
            appendLine()
            appendLine("The report contains daily food logs, calories, health snapshots and steps when recorded.")
            appendLine("BMI is a screening measure, not a medical diagnosis. Recommendations are general guidance.")
            appendLine()
            appendLine("Choose Save PDF to create a printable report containing the full day-by-day details.")
        }
        val preview = TextView(this).apply {
            text = details
            textSize = 15f
            setTextColor(0xFF302B3D.toInt())
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(android.graphics.Color.WHITE)
                cornerRadius = dp(14).toFloat()
            }
        }
        val scrollView = ScrollView(this).apply {
            addView(preview)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        root.addView(scrollView)

        root.addView(Button(this).apply {
            text = "Save printable PDF"
            isAllCaps = false
            setOnClickListener {
                pdfPicker.launch("health_report_30_days.pdf")
            }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(52)
        ).apply { topMargin = dp(14) })

        root.addView(Button(this).apply {
            text = "Back"
            isAllCaps = false
            gravity = Gravity.CENTER
            setOnClickListener { finish() }
        })

        setContentView(root)
    }

    private fun savePdf(uri: Uri) {
        val document = createPdf()
        try {
            val output = contentResolver.openOutputStream(uri)
            if (output == null) {
                Toast.makeText(this, "Could not open the selected location.", Toast.LENGTH_LONG).show()
                return
            }
            output.use { document.writeTo(it) }
            Toast.makeText(this, "Health report PDF saved.", Toast.LENGTH_LONG).show()
        } catch (error: IOException) {
            Toast.makeText(
                this,
                "Could not save the PDF: ${error.localizedMessage ?: "Storage error"}",
                Toast.LENGTH_LONG
            ).show()
        } catch (error: SecurityException) {
            Toast.makeText(
                this,
                "Access to the selected location was denied.",
                Toast.LENGTH_LONG
            ).show()
        } finally {
            document.close()
        }
    }

    private fun createPdf(): PdfDocument =
        ReportPdfRenderer(report).render()

    private fun bmiCategory(bmi: Float): String = when {
        bmi < 18.5f -> "underweight"
        bmi < 25f -> "normal range"
        bmi < 30f -> "overweight"
        else -> "obesity range"
    }

    private fun displayDate(key: String): String =
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            .format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(key) ?: Date())

    private fun dateKey(date: Date): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

private class ReportPdfRenderer(
    private val report: HealthReportData
) {
    private val document = PdfDocument()
    private val pageWidth = 595
    private val pageHeight = 842
    private val margin = 42f
    private val contentWidth = pageWidth - margin * 2
    private val bottom = pageHeight - 48f
    private var pageNumber = 0
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var y = 0f

    fun render(): PdfDocument {
        newPage()
        drawCover()
        drawProfile()
        drawSummary()
        drawRecommendations()
        drawDailyDetails()
        finishPage()
        return document
    }

    private fun drawCover() {
        val pageCanvas = canvas ?: return
        val banner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6246C7.toInt()
        }
        pageCanvas.drawRoundRect(
            RectF(margin, 42f, pageWidth - margin, 148f),
            14f,
            14f,
            banner
        )
        drawText("AI DIET & HEALTH", margin + 18f, 76f, 12f, 0xFFE5DEFF.toInt(), bold = true)
        drawText("30-Day Health Report", margin + 18f, 108f, 25f, android.graphics.Color.WHITE, bold = true)
        drawText(
            "${formatDate(report.startDate)} – ${formatDate(report.endDate)}",
            margin + 18f,
            132f,
            12f,
            android.graphics.Color.WHITE
        )
        y = 178f
        drawParagraph("Prepared for ${report.userName}", 16f, 0xFF30235C.toInt(), bold = true)
    }

    private fun drawProfile() {
        section("USER PROFILE")
        val rows = listOf(
            "Height" to (report.heightCm?.let { "%.1f cm".format(Locale.getDefault(), it) } ?: "Not recorded"),
            "Current weight" to (report.weightKg?.let { "%.1f kg".format(Locale.getDefault(), it) } ?: "Not recorded"),
            "Current BMI" to (report.bmi?.let { "%.1f (%s)".format(Locale.getDefault(), it, bmiCategory(it)) } ?: "Not recorded"),
            "Age / sex" to "${report.age?.let { "$it years" } ?: "Not recorded"} / ${report.sex ?: "Not recorded"}",
            "Daily calorie goal" to (report.calorieGoal?.let { "%.0f kcal".format(Locale.getDefault(), it) } ?: "Not recorded")
        )
        rows.forEach { (label, value) -> drawParagraph("$label: $value", 11f) }
        drawParagraph(
            "BMI is a screening measure and does not diagnose a health condition.",
            9f,
            0xFF777777.toInt()
        )
    }

    private fun drawSummary() {
        section("30-DAY SUMMARY")
        drawParagraph("Days with food entries: ${report.foodDays.size} of 30", 11f)
        drawParagraph("Total logged food calories: ${report.totalCalories} kcal", 11f)
        val trackedSteps = report.trackedSteps
        val stepsSummary = if (trackedSteps.isEmpty()) {
            "Step records: Not available"
        } else {
            "Steps: ${trackedSteps.sum()} total across ${trackedSteps.size} tracked days"
        }
        drawParagraph(stepsSummary, 11f)

        val progress = report.days.mapNotNull { day ->
            day.weightKg?.let { day.dateKey to it }
        }
        val progressSummary = if (progress.size >= 2) {
            val delta = progress.last().second - progress.first().second
            val sign = if (delta > 0f) "+" else ""
            "Recorded weight change: $sign${"%.1f".format(Locale.getDefault(), delta)} kg " +
                "(${formatDate(progress.first().first)} to ${formatDate(progress.last().first)})"
        } else {
            "Recorded weight change: Not enough dated weight records"
        }
        drawParagraph(progressSummary, 11f)
    }

    private fun drawRecommendations() {
        section("DIET RECOMMENDATIONS")
        if (report.recommendations.isEmpty()) {
            drawParagraph("No suggestions are available for the saved profile.", 11f)
            return
        }
        report.recommendations.forEach { item ->
            drawParagraph("${item.name} — ${item.calories} kcal", 11f, bold = true)
            drawParagraph(item.reason, 9.5f, 0xFF66616F.toInt())
        }
        drawParagraph(
            "General nutrition suggestions only; not a personalized medical diet.",
            9f,
            0xFF777777.toInt()
        )
    }

    private fun drawDailyDetails() {
        section("DAILY FOOD & HEALTH HISTORY")
        report.days.forEach { day ->
            ensureRoom(54f)
            drawParagraph(formatDate(day.dateKey), 12f, 0xFF49328B.toInt(), bold = true)
            val details = buildString {
                append("Food calories: ${if (day.foods.isEmpty()) "No log" else "${day.calories} kcal"}")
                append("   |   BMI: ${day.bmi?.let { "%.1f".format(Locale.getDefault(), it) } ?: "—"}")
                append("   |   Weight: ${day.weightKg?.let { "%.1f kg".format(Locale.getDefault(), it) } ?: "—"}")
                append("   |   Goal: ${day.calorieGoal?.let { "%.0f kcal".format(Locale.getDefault(), it) } ?: "—"}")
                append("   |   Steps: ${day.steps?.toString() ?: "—"}")
            }
            drawParagraph(details, 9.5f, 0xFF45414D.toInt())
            if (day.foods.isEmpty()) {
                drawParagraph("No foods recorded.", 9.5f, 0xFF777777.toInt())
            } else {
                day.foods.forEach { food ->
                    drawParagraph(
                        "• ${food.meal}: ${food.name} — ${food.calories} kcal " +
                            "(P ${formatAmount(food.protein)}g, C ${formatAmount(food.carbs)}g, F ${formatAmount(food.fat)}g)",
                        9.5f
                    )
                }
            }
            y += 5f
        }
    }

    private fun section(title: String) {
        ensureRoom(34f)
        y += 7f
        val rect = RectF(margin, y, pageWidth - margin, y + 22f)
        canvas?.drawRoundRect(
            rect,
            5f,
            5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF0ECFA.toInt() }
        )
        drawText(title, margin + 8f, y + 15.5f, 10f, 0xFF49328B.toInt(), bold = true)
        y += 31f
    }

    private fun drawParagraph(
        text: String,
        size: Float,
        color: Int = 0xFF302B3D.toInt(),
        bold: Boolean = false
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            typeface = if (bold) android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT,
                android.graphics.Typeface.BOLD
            ) else android.graphics.Typeface.DEFAULT
            this.color = color
        }
        var remaining = text
        while (remaining.isNotEmpty()) {
            val count = paint.breakText(remaining, true, contentWidth, null)
                .coerceAtLeast(1)
            var lineEnd = count
            if (count < remaining.length) {
                val lastSpace = remaining.lastIndexOf(' ', count - 1)
                if (lastSpace > 0) lineEnd = lastSpace
            }
            val line = remaining.substring(0, lineEnd).trim()
            ensureRoom(size + 6f)
            canvas?.drawText(line, margin, y + size, paint)
            y += size + 5f
            remaining = remaining.substring(lineEnd).trimStart()
        }
    }

    private fun drawText(
        text: String,
        x: Float,
        baseline: Float,
        size: Float,
        color: Int,
        bold: Boolean = false
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) android.graphics.Typeface.create(
                android.graphics.Typeface.DEFAULT,
                android.graphics.Typeface.BOLD
            ) else android.graphics.Typeface.DEFAULT
        }
        canvas?.drawText(text, x, baseline, paint)
    }

    private fun ensureRoom(height: Float) {
        if (y + height > bottom) {
            finishPage()
            newPage()
        }
    }

    private fun newPage() {
        pageNumber++
        val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        page = document.startPage(info)
        canvas = page?.canvas
        canvas?.drawColor(android.graphics.Color.WHITE)
        y = 48f
        if (pageNumber > 1) {
            drawText("AI DIET & HEALTH · 30-DAY REPORT", margin, 30f, 9f, 0xFF777777.toInt(), bold = true)
        }
    }

    private fun finishPage() {
        val currentPage = page ?: return
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF777777.toInt()
            textSize = 9f
        }
        canvas?.drawText(
            "Page $pageNumber",
            pageWidth - margin - footerPaint.measureText("Page $pageNumber"),
            pageHeight - 22f,
            footerPaint
        )
        document.finishPage(currentPage)
        page = null
        canvas = null
    }

    private fun formatDate(key: String): String =
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
            .format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(key) ?: Date())

    private fun formatAmount(value: Float): String =
        if (value % 1f == 0f) value.toInt().toString()
        else "%.1f".format(Locale.getDefault(), value)

    private fun bmiCategory(bmi: Float): String = when {
        bmi < 18.5f -> "underweight"
        bmi < 25f -> "normal"
        bmi < 30f -> "overweight"
        else -> "obesity range"
    }
}

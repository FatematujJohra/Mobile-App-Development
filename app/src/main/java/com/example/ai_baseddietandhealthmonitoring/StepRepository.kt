package com.example.ai_baseddietandhealthmonitoring

import android.content.Context

class StepRepository(context: Context) {

    val sharedPreferences = context.applicationContext
        .getSharedPreferences("step_counter", Context.MODE_PRIVATE)

    companion object {
        const val MODE_STEP_COUNTER = "step_counter"
        const val MODE_STEP_DETECTOR = "step_detector"
        const val MODE_ACCELEROMETER = "accelerometer"
    }

    fun saveSteps(date: String, steps: Int) {
        sharedPreferences.edit()
            .putInt("steps_$date", steps.coerceAtLeast(0))
            .apply()
    }

    fun getSteps(date: String): Int {
        return sharedPreferences.getInt("steps_$date", 0)
    }

    fun saveBaseline(date: String, baseline: Float) {
        sharedPreferences.edit()
            .putFloat("baseline_$date", baseline)
            .apply()
    }

    fun getBaseline(date: String): Float {
        return sharedPreferences.getFloat("baseline_$date", -1f)
    }

    fun setTracking(isTracking: Boolean, mode: String = "") {
        sharedPreferences.edit()
            .putBoolean("tracking_active", isTracking)
            .putString("tracking_mode", mode)
            .apply()
    }

    fun isTracking(): Boolean =
        sharedPreferences.getBoolean("tracking_active", false)

    fun getTrackingMode(): String =
        sharedPreferences.getString("tracking_mode", "").orEmpty()

    fun setTrackingError(message: String?) {
        sharedPreferences.edit()
            .putString("tracking_error", message)
            .apply()
    }

    fun getTrackingError(): String? =
        sharedPreferences.getString("tracking_error", null)

    fun deleteSteps(date: String) {
        sharedPreferences.edit()
            .remove("steps_$date")
            .remove("baseline_$date")
            .apply()
    }

    fun getTotalSteps(date: String): Int {
        return getSteps(date)
    }
}
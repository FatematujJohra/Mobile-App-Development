package com.example.ai_baseddietandhealthmonitoring

import android.app.Activity
import android.graphics.Typeface
import android.widget.TextView

object UiPreferences {
    private val activities = linkedSetOf<Activity>()

    fun register(activity: Activity) {
        activities += activity
        applyFont(activity)
    }

    fun unregister(activity: Activity) {
        activities -= activity
    }

    fun refreshActivities() {
        activities.toList().forEach { activity ->
            if (!activity.isFinishing && !activity.isDestroyed) {
                activity.recreate()
            }
        }
    }

    private fun applyFont(activity: Activity) {
        val preferences = activity.getSharedPreferences("app_settings", Activity.MODE_PRIVATE)
        val family = preferences.getString("font_family", "sans-serif") ?: "sans-serif"
        val scale = preferences.getFloat("font_scale", 1f)
        val density = activity.resources.displayMetrics.scaledDensity

        fun applyTo(view: android.view.View) {
            if (view is TextView) {
                val originalSizeSp = view.textSize / density
                view.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, originalSizeSp * scale)
                view.typeface = Typeface.create(family, view.typeface?.style ?: Typeface.NORMAL)
            }
            if (view is android.view.ViewGroup) {
                for (index in 0 until view.childCount) {
                    applyTo(view.getChildAt(index))
                }
            }
        }

        applyTo(activity.findViewById(android.R.id.content))
    }
}

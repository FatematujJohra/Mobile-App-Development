package com.example.ai_baseddietandhealthmonitoring

import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

class SettingsActivity : AppCompatActivity() {

    private val languages = arrayOf("", "en", "bn")
    private val themeModes = intArrayOf(
        AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
        AppCompatDelegate.MODE_NIGHT_NO,
        AppCompatDelegate.MODE_NIGHT_YES
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<Button>(R.id.settingsThemeButton).setOnClickListener {
            showThemeOptions()
        }
        findViewById<Button>(R.id.settingsLanguageButton).setOnClickListener {
            showLanguageOptions()
        }
        findViewById<Button>(R.id.settingsFontButton).setOnClickListener {
            showFontOptions()
        }
        findViewById<Button>(R.id.applyFontButton).setOnClickListener {
            applyFontSelection()
        }
    }

    private fun showLanguageOptions() {
        val options = arrayOf(
            getString(R.string.language_system),
            getString(R.string.language_english),
            getString(R.string.language_bengali)
        )
        val current = AppCompatDelegate.getApplicationLocales()
            .toLanguageTags()
            .substringBefore(',')
        val selected = languages.indexOf(current).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(R.string.settings_language)
            .setSingleChoiceItems(options, selected) { dialog, index ->
                val language = languages[index]
                getSharedPreferences("app_settings", MODE_PRIVATE)
                    .edit()
                    .putString("language", language)
                    .apply()
                AppCompatDelegate.setApplicationLocales(
                    LocaleListCompat.forLanguageTags(language)
                )
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showFontOptions() {
        val options = arrayOf(
            getString(R.string.font_small),
            getString(R.string.font_default),
            getString(R.string.font_large),
            getString(R.string.font_serif),
            getString(R.string.font_monospace)
        )
        val preferences = getSharedPreferences("app_settings", MODE_PRIVATE)
        val selectedFamily = preferences.getString(
            "pending_font_family",
            preferences.getString("font_family", "sans-serif")
        )
        val selectedScale = preferences.getFloat(
            "pending_font_scale",
            preferences.getFloat("font_scale", 1f)
        )
        val selected = when {
            selectedFamily == "serif" -> 3
            selectedFamily == "monospace" -> 4
            selectedScale < 1f -> 0
            selectedScale > 1f -> 2
            else -> 1
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.settings_font)
            .setSingleChoiceItems(options, selected) { dialog, index ->
                preferences.edit()
                    .putString(
                        "pending_font_family",
                        if (index == 3) "serif" else if (index == 4) "monospace" else "sans-serif"
                    )
                    .putFloat("pending_font_scale", when (index) {
                        0 -> 0.9f
                        2 -> 1.15f
                        else -> 1f
                    })
                    .apply()
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun applyFontSelection() {
        val preferences = getSharedPreferences("app_settings", MODE_PRIVATE)
        val editor = preferences.edit()
        if (preferences.contains("pending_font_family")) {
            editor.putString(
                "font_family",
                preferences.getString("pending_font_family", "sans-serif")
            )
        }
        if (preferences.contains("pending_font_scale")) {
            editor.putFloat(
                "font_scale",
                preferences.getFloat("pending_font_scale", 1f)
            )
        }
        editor.remove("pending_font_family")
            .remove("pending_font_scale")
            .apply()
        UiPreferences.refreshActivities()
    }

    private fun showThemeOptions() {
        val options = arrayOf(
            getString(R.string.theme_system),
            getString(R.string.theme_light),
            getString(R.string.theme_dark)
        )
        val currentMode = AppCompatDelegate.getDefaultNightMode()
        val selectedMode = themeModes.indexOf(currentMode).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle(R.string.settings_theme)
            .setSingleChoiceItems(options, selectedMode) { dialog, index ->
                val mode = themeModes[index]
                getSharedPreferences("app_settings", MODE_PRIVATE)
                    .edit()
                    .putInt("theme_mode", mode)
                    .apply()
                AppCompatDelegate.setDefaultNightMode(mode)
                dialog.dismiss()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}

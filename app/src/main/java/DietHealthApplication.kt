package com.example.ai_baseddietandhealthmonitoring

import android.app.Application
import android.app.Activity
import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.os.LocaleListCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

class DietHealthApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        val themeMode = getSharedPreferences("app_settings", MODE_PRIVATE)
            .getInt("theme_mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        AppCompatDelegate.setDefaultNightMode(themeMode)
        val language = getSharedPreferences("app_settings", MODE_PRIVATE)
            .getString("language", "")
            .orEmpty()
        if (language.isNotEmpty() &&
            AppCompatDelegate.getApplicationLocales().isEmpty
        ) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(language)
            )
        }

        FirebaseApp.initializeApp(this)

        val appCheck = FirebaseAppCheck.getInstance()

        if (BuildConfig.DEBUG) {
            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
        } else {
            appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
        }

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                UiPreferences.register(activity)
                if (activity is AiChatActivity) return

                val content = activity.findViewById<View>(android.R.id.content) ?: return
                val left = content.paddingLeft
                val top = content.paddingTop
                val right = content.paddingRight
                val bottom = content.paddingBottom
                ViewCompat.setOnApplyWindowInsetsListener(content) { view, windowInsets ->
                    val bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
                    view.setPadding(
                        left + bars.left,
                        top + bars.top,
                        right + bars.right,
                        bottom + bars.bottom
                    )
                    windowInsets
                }
                ViewCompat.requestApplyInsets(content)
            }

            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) {
                UiPreferences.unregister(activity)
            }
        })
    }
}
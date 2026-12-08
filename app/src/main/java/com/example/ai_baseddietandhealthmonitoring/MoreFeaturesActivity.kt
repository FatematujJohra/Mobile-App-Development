package com.example.ai_baseddietandhealthmonitoring

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import com.google.firebase.auth.FirebaseAuth

class MoreFeaturesActivity : AppCompatActivity() {
    private val starAnimators = mutableListOf<AnimatorSet>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_more_features)

        findViewById<Button>(R.id.moreRatingButton).setOnClickListener {
            openActivity(EvaluationFeatureActivity::class.java)
        }
        findViewById<Button>(R.id.moreMapsButton).setOnClickListener {
            openActivity(MapDemoActivity::class.java)
        }
        findViewById<View>(R.id.moreVideoButton).setOnClickListener {
            openActivity(EmbeddedVideoActivity::class.java)
        }
        findViewById<View>(R.id.moreAnimationButton).setOnClickListener {
            openActivity(AnimationDemoActivity::class.java)
        }
        listOf(
            R.id.animationStarLeft to 0L,
            R.id.animationStarCenter to 180L,
            R.id.animationStarRight to 360L
        ).forEach { (starId, delay) ->
            val star = findViewById<TextView>(starId)
            val animations = listOf(
                ObjectAnimator.ofFloat(star, View.ROTATION, -18f, 18f, -18f),
                ObjectAnimator.ofFloat(star, View.SCALE_X, 0.8f, 1.15f, 0.8f),
                ObjectAnimator.ofFloat(star, View.SCALE_Y, 0.8f, 1.15f, 0.8f),
                ObjectAnimator.ofFloat(star, View.ALPHA, 0.55f, 1f, 0.55f)
            )
            animations.forEach {
                it.repeatCount = ObjectAnimator.INFINITE
                it.repeatMode = ObjectAnimator.REVERSE
            }
            AnimatorSet().apply {
                playTogether(
                    animations
                )
                duration = 900
                startDelay = delay
                interpolator = AccelerateDecelerateInterpolator()
                starAnimators += this
                start()
            }
        }
        findViewById<Button>(R.id.moreGraphQLButton).setOnClickListener {
            openActivity(GraphQLDemoActivity::class.java)
        }
        findViewById<Button>(R.id.moreReportButton).setOnClickListener {
            openActivity(HealthReportActivity::class.java)
        }

        findViewById<Button>(R.id.moreOverflowButton).setOnClickListener { anchor ->
            PopupMenu(this, anchor).apply {
                menu.add(Menu.NONE, MENU_SETTINGS, Menu.NONE, R.string.more_settings)
                menu.add(Menu.NONE, MENU_LOGOUT, Menu.NONE, R.string.logout_title)
                setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        MENU_SETTINGS -> openActivity(SettingsActivity::class.java)
                        MENU_LOGOUT -> confirmLogout()
                        else -> return@setOnMenuItemClickListener false
                    }
                    true
                }
                show()
            }
        }
    }

    private fun confirmLogout() {
        AlertDialog.Builder(this)
            .setTitle(R.string.logout_title)
            .setMessage(R.string.logout_confirmation)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.logout_title) { _, _ ->
                FirebaseAuth.getInstance().signOut()
                startActivity(
                    Intent(this, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                )
                finishAffinity()
            }
            .show()
    }

    private fun openActivity(activityClass: Class<*>) {
        startActivity(Intent(this, activityClass))
    }

    override fun onDestroy() {
        starAnimators.forEach(AnimatorSet::cancel)
        starAnimators.clear()
        super.onDestroy()
    }

    private companion object {
        const val MENU_SETTINGS = 1
        const val MENU_LOGOUT = 2
    }
}

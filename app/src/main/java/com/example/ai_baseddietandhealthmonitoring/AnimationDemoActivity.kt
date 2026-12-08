package com.example.ai_baseddietandhealthmonitoring

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.BounceInterpolator
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class AnimationDemoActivity : AppCompatActivity() {

    private lateinit var foodEmoji: TextView
    private lateinit var foodName: TextView
    private lateinit var foodDescription: TextView

    private var currentFoodIndex = 0

    private val healthyFoods = listOf(
        Triple("🥗", "Fresh Salad", "A refreshing mix of vegetables and fiber."),
        Triple("🍎", "Fresh Apple", "A delicious fruit with fiber and vitamins."),
        Triple("🥑", "Avocado", "Contains healthy fats and useful nutrients."),
        Triple("🥦", "Broccoli", "A nutritious vegetable rich in fiber."),
        Triple("🥚", "Boiled Egg", "A convenient source of protein."),
        Triple("🍌", "Banana", "A fruit containing potassium and carbohydrates."),
        Triple("🥕", "Carrot", "A crunchy vegetable rich in beta-carotene."),
        Triple("🥛", "Milk", "Provides protein and calcium.")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_animation)

        foodEmoji = findViewById(R.id.foodEmoji)
        foodName = findViewById(R.id.foodName)
        foodDescription = findViewById(R.id.foodDescription)

        val playButton =
            findViewById<Button>(R.id.playAnimationButton)

        val swapButton =
            findViewById<Button>(R.id.swapFoodButton)

        showFood()

        playButton.setOnClickListener {
            AnimatorSet().apply {
                playTogether(
                    ObjectAnimator.ofFloat(foodEmoji, View.ROTATION, 0f, 360f),
                    ObjectAnimator.ofFloat(foodEmoji, View.SCALE_X, 1f, 1.4f, 1f),
                    ObjectAnimator.ofFloat(foodEmoji, View.SCALE_Y, 1f, 1.4f, 1f)
                )
                duration = 900
                interpolator = BounceInterpolator()
                start()
            }
            playButton.animate()
                .scaleX(0.96f)
                .scaleY(0.96f)
                .setDuration(100)
                .withEndAction {
                    playButton.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
                }
                .start()
        }

        swapButton.setOnClickListener {

            currentFoodIndex =
                (currentFoodIndex + 1) % healthyFoods.size

            showFood()
            listOf(foodEmoji, foodName, foodDescription).forEach { view ->
                view.alpha = 0f
                view.translationY = 24f
                view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(450)
                    .setInterpolator(AccelerateDecelerateInterpolator())
                    .start()
            }
        }
    }

    private fun showFood() {

        val food = healthyFoods[currentFoodIndex]

        foodEmoji.text = food.first
        foodName.text = food.second
        foodDescription.text = food.third
    }
}

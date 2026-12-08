package com.example.ai_baseddietandhealthmonitoring

import java.util.Locale

data class RecommendedFood(
    val name: String,
    val calories: Int,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val reason: String
)

object FoodRecommendationEngine {

    private val sampleFoods = listOf(
        RecommendedFood(
            "Grilled Chicken Salad",
            350, 30.0, 10.0, 12.0,
            "Provides protein, vegetables and a variety of nutrients."
        ),
        RecommendedFood(
            "Oats with Berries and Almonds",
            280, 8.0, 45.0, 7.0,
            "Provides carbohydrates and fiber for energy."
        ),
        RecommendedFood(
            "Greek Yogurt with Honey",
            200, 18.0, 22.0, 4.0,
            "Provides protein and calcium."
        ),
        RecommendedFood(
            "Quinoa and Salmon Bowl",
            500, 35.0, 40.0, 18.0,
            "Provides protein and omega-3 fatty acids."
        ),
        RecommendedFood(
            "Avocado Toast on Whole Grain",
            300, 8.0, 30.0, 16.0,
            "Provides fiber and unsaturated fats."
        ),
        RecommendedFood(
            "Lentil Soup",
            250, 14.0, 38.0, 4.0,
            "Provides plant protein and fiber."
        ),
        RecommendedFood(
            "Protein Smoothie with Banana",
            320, 25.0, 42.0, 5.0,
            "Provides protein and carbohydrates."
        ),
        RecommendedFood(
            "Steamed Tofu and Broccoli",
            220, 16.0, 12.0, 10.0,
            "Provides plant protein and vegetables."
        )
    )

    fun getRecommendations(
        dailyCalorieGoal: Int,
        goal: String,
        heightCm: Double,
        weightKg: Double,
        bmi: Double,
        age: Int,
        remainingCalories: Int,
        excludedFoodNames: Set<String> = emptySet()
    ): List<RecommendedFood> {

        val normalizedGoal = goal
            .lowercase(Locale.getDefault())
            .trim()
            .replace(" ", "_")

        val profileBmi = bmi.takeIf { it > 0 } ?: if (
            heightCm > 0 && weightKg > 0
        ) {
            weightKg / (heightCm / 100.0).let { it * it }
        } else {
            0.0
        }
        val isAdultBmiAvailable = age >= 20 && profileBmi > 0
        val lowerEnergyPreference =
            normalizedGoal in setOf("weight_loss", "lose_weight") ||
                (normalizedGoal !in setOf("weight_gain", "gain_weight") &&
                isAdultBmiAvailable && profileBmi >= 25.0)
        val nutrientDensePreference =
            normalizedGoal in setOf("weight_gain", "gain_weight") ||
                (normalizedGoal !in setOf("weight_loss", "lose_weight") &&
                isAdultBmiAvailable && profileBmi < 18.5)

        val targetCalories = when {
            lowerEnergyPreference -> 280
            nutrientDensePreference -> 420
            else -> 350
        }

        val mealBudget = remainingCalories.coerceAtLeast(0)
        if (mealBudget == 0) return emptyList()

        val targetWithinBudget = minOf(
            targetCalories,
            (dailyCalorieGoal / 3).coerceAtLeast(200),
            mealBudget
        )

        val rankedFoods = sampleFoods
            .asSequence()
            .filter { it.calories <= mealBudget }
            .sortedBy { food ->
                val calorieDistance =
                    kotlin.math.abs(food.calories - targetWithinBudget)
                val proteinDensity = food.protein / food.calories.coerceAtLeast(1)
                val proteinPreference = when {
                    normalizedGoal in setOf(
                        "protein",
                        "high_protein",
                        "muscle_gain"
                    ) -> 180.0
                    lowerEnergyPreference -> 120.0
                    nutrientDensePreference -> 80.0
                    else -> 45.0
                }

                calorieDistance - proteinDensity * proteinPreference
            }
            .toList()

        val alternatives = rankedFoods.filterNot { it.name in excludedFoodNames }
        return (alternatives.ifEmpty { rankedFoods }).take(5)
    }
}

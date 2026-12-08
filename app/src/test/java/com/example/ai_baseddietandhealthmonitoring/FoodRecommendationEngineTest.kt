package com.example.ai_baseddietandhealthmonitoring

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FoodRecommendationEngineTest {

    @Test
    fun recommendationsUseAdultProfileAndRemainingAllowance() {
        val lowerBmiFoods = FoodRecommendationEngine.getRecommendations(
            dailyCalorieGoal = 2_000,
            goal = "maintain",
            heightCm = 170.0,
            weightKg = 52.0,
            bmi = 18.0,
            age = 30,
            remainingCalories = 1_500
        )
        val higherBmiFoods = FoodRecommendationEngine.getRecommendations(
            dailyCalorieGoal = 2_000,
            goal = "maintain",
            heightCm = 170.0,
            weightKg = 90.0,
            bmi = 31.1,
            age = 30,
            remainingCalories = 1_500
        )

        assertNotEquals(
            lowerBmiFoods.map { it.name },
            higherBmiFoods.map { it.name }
        )
        assertTrue(lowerBmiFoods.all { it.calories <= 1_500 })
        assertTrue(higherBmiFoods.all { it.calories <= 1_500 })
    }

    @Test
    fun recommendationsRespectSmallRemainingAllowance() {
        val foods = FoodRecommendationEngine.getRecommendations(
            dailyCalorieGoal = 2_000,
            goal = "maintain",
            heightCm = 170.0,
            weightKg = 70.0,
            bmi = 24.2,
            age = 30,
            remainingCalories = 220
        )

        assertTrue(foods.all { it.calories <= 220 })
    }
}

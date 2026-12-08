package com.example.ai_baseddietandhealthmonitoring

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class FoodRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("food_tracker", Context.MODE_PRIVATE)

    fun saveFoods(date: String, foods: List<FoodItem>) {
        val array = JSONArray()

        foods.forEach { food ->
            val obj = JSONObject().apply {
                put("name", food.name)
                put("calories", food.calories)
                put("carbs", food.carbs.toDouble())
                put("protein", food.protein.toDouble())
                put("fat", food.fat.toDouble())
                put("meal", food.meal)
            }
            array.put(obj)
        }

        prefs.edit()
            .putString(date, array.toString())
            .apply()
    }

    fun loadFoods(date: String): MutableList<FoodItem> {
        val foods = mutableListOf<FoodItem>()
        val raw = prefs.getString(date, null) ?: return foods

        try {
            val array = JSONArray(raw)

            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)

                foods.add(
                    FoodItem(
                        name = obj.getString("name"),
                        calories = obj.getInt("calories"),
                        carbs = obj.getDouble("carbs").toFloat(),
                        protein = obj.getDouble("protein").toFloat(),
                        fat = obj.getDouble("fat").toFloat(),
                        meal = obj.getString("meal")
                    )
                )
            }
        } catch (e: Exception) {
            foods.clear()
        }

        return foods
    }

    fun deleteAllFoods(date: String) {
        prefs.edit().remove(date).apply()
    }
}
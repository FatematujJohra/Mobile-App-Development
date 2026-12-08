package com.example.ai_baseddietandhealthmonitoring

import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class FoodDatabaseItem(
    val name: String,
    val barcode: String,
    val calories: Double?,
    val carbs: Double?,
    val protein: Double?,
    val fat: Double?,
    val servingSize: String
)

class FoodDatabaseRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(25, TimeUnit.SECONDS)
        .build()

    fun getFoodByBarcode(
        barcode: String,
        onResult: (FoodDatabaseItem?) -> Unit,
        onError: (String) -> Unit
    ) {
        val cleanBarcode = barcode.trim()

        if (cleanBarcode.isEmpty()) {
            onError("Barcode is empty.")
            return
        }

        // Open Food Facts API v2 product endpoint.
        // Do not put Markdown link syntax inside this URL.
        val url = "https://world.openfoodfacts.org/api/v2/product/$cleanBarcode.json"

        val request = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", "AIBasedDietAndHealthMonitoring/1.0 (Android)")
            .header("Accept", "application/json")
            .build()

        client.newCall(request).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {
                onError(e.localizedMessage ?: "Network connection failed.")
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    if (!res.isSuccessful) {
                        val serverMessage = res.body?.string()
                            ?.take(250)
                            ?.takeIf { it.isNotBlank() }

                        onError(
                            if (serverMessage != null) {
                                "HTTP ${res.code}: $serverMessage"
                            } else {
                                "HTTP ${res.code}: Server could not process the request."
                            }
                        )
                        return
                    }

                    try {
                        val responseBody = res.body?.string()
                            ?: throw IOException("The server returned an empty response.")

                        val json = JSONObject(responseBody)

                        if (json.optInt("status", 0) != 1) {
                            onResult(null)
                            return
                        }

                        val product = json.optJSONObject("product")
                        if (product == null) {
                            onResult(null)
                            return
                        }

                        val productName = product.optString("product_name")
                            .takeIf { it.isNotBlank() && it != "null" }
                            ?: product.optString("product_name_en")
                                .takeIf { it.isNotBlank() && it != "null" }
                            ?: product.optString("brands")
                                .takeIf { it.isNotBlank() && it != "null" }
                            ?: "Product $cleanBarcode"

                        val nutriments = product.optJSONObject("nutriments")
                        val calories = nutriments?.firstNumber(
                            "energy-kcal_100g",
                            "energy-kcal_value",
                            "energy-kcal"
                        ) ?: nutriments?.firstNumber(
                            "energy-kj_100g",
                            "energy-kj_value",
                            "energy-kj"
                        )?.div(4.184)
                        val carbs = nutriments?.firstNumber(
                            "carbohydrates_100g",
                            "carbohydrates_value",
                            "carbohydrates"
                        )
                        val protein = nutriments?.firstNumber(
                            "proteins_100g",
                            "proteins_value",
                            "proteins"
                        )
                        val fat = nutriments?.firstNumber(
                            "fat_100g",
                            "fat_value",
                            "fat"
                        )
                        val servingSize = product.optString("serving_size")
                            .takeIf { it.isNotBlank() && it != "null" } ?: "100g"

                        onResult(
                            FoodDatabaseItem(
                                name = productName,
                                barcode = cleanBarcode,
                                calories = calories,
                                carbs = carbs,
                                protein = protein,
                                fat = fat,
                                servingSize = servingSize
                            )
                        )
                    } catch (e: Exception) {
                        onError(
                            e.localizedMessage
                                ?: "Could not read the food information."
                        )
                    }

                }
            }
        })
    }

    private fun JSONObject.firstNumber(vararg keys: String): Double? {
        for (key in keys) {
            val value = opt(key)
            val number = when (value) {
                is Number -> value.toDouble()
                is String -> value.toDoubleOrNull()
                else -> null
            }
            if (number != null && number.isFinite() && number >= 0.0) {
                return number
            }
        }
        return null
    }
}

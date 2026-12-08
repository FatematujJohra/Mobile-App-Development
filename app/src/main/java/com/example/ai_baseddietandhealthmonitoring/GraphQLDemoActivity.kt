package com.example.ai_baseddietandhealthmonitoring

import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

class GraphQLDemoActivity : AppCompatActivity() {

    private val httpClient = OkHttpClient()
    private lateinit var queryButton: Button
    private lateinit var resultText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(getColor(R.color.app_background))
        }

        content.addView(TextView(this).apply {
            text = "GraphQL"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_accent))
            setPadding(0, dp(18), 0, dp(8))
        }, matchWidth())

        content.addView(TextView(this).apply {
            text = "Fetch country names from a public GraphQL API."
            textSize = 16f
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(16), 0, dp(12))
        }, matchWidth())

        queryButton = Button(this).apply {
            text = "Run GraphQL Query"
            setTextColor(getColor(R.color.white))
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                getColor(R.color.community_header)
            )
            setOnClickListener { runQuery() }
        }
        content.addView(queryButton, matchWidth())

        resultText = TextView(this).apply {
            text = "Tap the button to run the query."
            textSize = 15f
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, dp(16), 0, dp(8))
            setBackgroundColor(getColor(R.color.app_background))
        }
        content.addView(resultText, matchWidth())

        setContentView(ScrollView(this).apply {
            setBackgroundColor(getColor(R.color.app_background))
            isFillViewport = true
            addView(content)
        })
        window.statusBarColor = getColor(R.color.app_background)
        window.navigationBarColor = getColor(R.color.app_background)
    }

    private fun runQuery() {
        queryButton.isEnabled = false
        resultText.text = "Loading GraphQL response..."

        val requestUrl = ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("query", QUERY)
            .build()
        val request = Request.Builder()
            .url(requestUrl)
            .get()
            .build()

        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                showResult("GraphQL request failed: ${e.localizedMessage ?: "network error"}")
            }

            override fun onResponse(call: Call, response: Response) {
                val result = response.use {
                    val body = it.body?.string()
                    when {
                        !it.isSuccessful -> "GraphQL request failed (HTTP ${it.code})."
                        body == null -> "GraphQL server returned an empty response."
                        else -> try {
                            formatResponse(body)
                        } catch (e: JSONException) {
                            "Could not read the GraphQL response: ${e.localizedMessage ?: "invalid JSON"}"
                        }
                    }
                }
                showResult(result)
            }
        })
    }

    @Throws(JSONException::class)
    private fun formatResponse(body: String): String {
        val response = JSONObject(body)
        val errors = response.optJSONArray("errors")
        if (errors != null && errors.length() > 0) {
            return "GraphQL error: ${
                errors.optJSONObject(0)?.optString("message")
                    ?.takeIf { it.isNotBlank() } ?: "unknown server error"
            }"
        }

        val countries = response.optJSONObject("data")
            ?.optJSONArray("countries")
            ?: return "GraphQL response did not contain country data."

        if (countries.length() == 0) {
            return "GraphQL succeeded, but the server returned no countries."
        }

        return (0 until minOf(countries.length(), 20)).joinToString("\n") { index ->
            val country = countries.getJSONObject(index)
            "${country.optString("code")}: ${country.optString("name")}"
        }
    }

    private fun showResult(message: String) {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            resultText.text = message
            queryButton.isEnabled = true
        }
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val ENDPOINT = "https://countries.trevorblades.com/"
        private const val QUERY = "{ countries { code name } }"
    }
}

package com.example.ai_baseddietandhealthmonitoring

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.google.firebase.Firebase
import com.google.firebase.ai.Chat
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiChatActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "AiChatActivity"
        private const val MODEL_NAME = "gemini-3.5-flash-lite"
        private val FALLBACK_MODEL_NAMES = listOf(
            "gemini-3.5-flash",
            "gemini-2.5-flash"
        )

        private const val SYSTEM_INSTRUCTION = """
            You are a friendly AI Nutrition and Healthy Lifestyle Assistant
            inside an Android app called AI Based Diet and Health Monitoring.

            Your responsibilities:
            1. Answer questions about food, nutrition and balanced meals.
            2. Explain calories, carbohydrates, protein, fats, vitamins and minerals.
            3. Provide general healthy breakfast, lunch and dinner suggestions.
            4. Explain BMI as a general screening measure, not a diagnosis.
            5. Encourage balanced eating, hydration, sleep and regular physical activity.
            6. Explain food labels and nutrition information.
            7. Maintain context throughout the conversation.

            Response guidelines:
            - Be friendly, supportive and easy to understand.
            - Answer in the language used by the user.
            - Use headings and bullet points when helpful.
            - Give practical and realistic food suggestions.
            - Never encourage restrictive dieting or unhealthy weight-control practices.
            - Never judge someone's body or appearance.
            - Do not invent a user's BMI, weight, height or health information.
            - Do not claim to diagnose or treat medical conditions.
            - Recommend a qualified healthcare professional for medical concerns.
            - If a question is unrelated to nutrition or healthy living,
              you may still answer briefly and helpfully.
        """
    }

    private lateinit var messagesLayout: LinearLayout
    private lateinit var messagesScroll: ScrollView
    private lateinit var messageInput: EditText
    private lateinit var sendButton: Button
    private lateinit var statusText: TextView

    private lateinit var chat: Chat

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_chat)

        initializeViews()
        initializeFirebaseAI()
        setupWindowInsets()
        setupListeners()

        addMessageBubble(
            "Hi! I am your AI Nutrition Assistant. " +
                    "I can help you with food, nutrition, calories " +
                    "and healthy habits. What would you like to know?",
            isUser = false
        )
    }

    private fun initializeViews() {
        messagesLayout = findViewById(R.id.chatMessages)
        messagesScroll = findViewById(R.id.chatScrollView)
        messageInput = findViewById(R.id.chatMessageInput)
        sendButton = findViewById(R.id.chatSendButton)
        statusText = findViewById(R.id.chatStatusText)
    }

    private fun initializeFirebaseAI() {
        try {
            chat = createChat(MODEL_NAME)

            Log.d(TAG, "Firebase AI Logic initialized successfully.")

        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI initialization failed.", e)

            statusText.text = "AI initialization failed."
            sendButton.isEnabled = false
        }
    }

    private fun createChat(
        modelName: String,
        history: List<Content> = emptyList()
    ): Chat {
        val model = Firebase.ai(
            backend = GenerativeBackend.googleAI()
        ).generativeModel(
            modelName = modelName,
            systemInstruction = content {
                text(SYSTEM_INSTRUCTION)
            }
        )
        return model.startChat(history)
    }

    private fun setupWindowInsets() {
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val chatRoot = findViewById<LinearLayout>(R.id.chatRoot)

        val initialLeft = chatRoot.paddingLeft
        val initialTop = chatRoot.paddingTop
        val initialRight = chatRoot.paddingRight
        val initialBottom = chatRoot.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(chatRoot) {
                view, windowInsets ->

            val systemBars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars()
            )

            val ime = windowInsets.getInsets(
                WindowInsetsCompat.Type.ime()
            )

            view.setPadding(
                initialLeft + systemBars.left,
                initialTop + systemBars.top,
                initialRight + systemBars.right,
                initialBottom + maxOf(
                    systemBars.bottom,
                    ime.bottom
                )
            )

            if (ime.bottom > 0) {
                messagesScroll.post {
                    messagesScroll.fullScroll(
                        ScrollView.FOCUS_DOWN
                    )
                }
            }

            windowInsets
        }

        ViewCompat.requestApplyInsets(chatRoot)
    }

    private fun setupListeners() {

        sendButton.setOnClickListener {
            sendMessage()
        }

        messageInput.setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) {
                messagesScroll.post {
                    messagesScroll.fullScroll(
                        ScrollView.FOCUS_DOWN
                    )
                }
            }
        }

        messageInput.setOnEditorActionListener {
                _, actionId, _ ->

            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendMessage()
                true
            } else {
                false
            }
        }
    }

    private fun sendMessage() {

        val userMessage = messageInput.text
            .toString()
            .trim()

        if (userMessage.isEmpty()) return

        if (!::chat.isInitialized) {
            addMessageBubble(
                "AI service is not initialized. " +
                        "Please check your Firebase configuration.",
                isUser = false
            )
            return
        }

        if (!sendButton.isEnabled) return

        addMessageBubble(userMessage, isUser = true)

        messageInput.text.clear()

        sendButton.isEnabled = false
        statusText.text = "Thinking..."

        lifecycleScope.launch {

            try {

                // Send message to Gemini through Firebase AI Logic.
                val response = withContext(Dispatchers.IO) {
                    sendWithModelFallback(userMessage)
                }

                val aiReply = response.text
                    ?.trim()
                    .orEmpty()

                if (aiReply.isNotBlank()) {

                    addMessageBubble(
                        aiReply,
                        isUser = false
                    )

                } else {

                    addMessageBubble(
                        "The AI returned an empty response. Please try again.",
                        isUser = false
                    )
                }

            } catch (e: Exception) {

                Log.e(TAG, "Gemini request failed.", e)

                addMessageBubble(
                    getErrorMessage(e),
                    isUser = false
                )

            } finally {

                sendButton.isEnabled = true
                statusText.text = ""
            }
        }
    }

    private suspend fun sendWithModelFallback(userMessage: String) =
        sendWithModelFallbackInternal(userMessage)

    private suspend fun sendWithModelFallbackInternal(
        userMessage: String
    ): GenerateContentResponse {
        val history = chat.history.toList()
        var lastRetryableError: Exception? = null
        val modelNames = listOf(MODEL_NAME) + FALLBACK_MODEL_NAMES

        modelNames.forEachIndexed { index, modelName ->
            if (index > 0) {
                withContext(Dispatchers.Main) {
                    statusText.text =
                        "Trying backup AI model ${index} of ${FALLBACK_MODEL_NAMES.size}..."
                }
                delay(index * 900L)
            }

            val candidateChat = if (index == 0) {
                chat
            } else {
                createChat(modelName, history)
            }

            try {
                val response = candidateChat.sendMessage(userMessage)
                chat = candidateChat
                return response
            } catch (error: Exception) {
                if (!isServiceOverloaded(error) && !isModelUnavailable(error)) throw error
                lastRetryableError = error
                Log.w(TAG, "$modelName is unavailable; trying a backup model.", error)
            }
        }

        throw lastRetryableError
            ?: IllegalStateException("No Gemini models were available for the request.")
    }

    private fun getErrorMessage(error: Exception): String {

        val details = error.localizedMessage.orEmpty()
        val errorText = generateSequence(error as Throwable?) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()

        return when {

            "app check" in errorText ||
                    "appcheck" in errorText ->

                "Firebase App Check blocked the request. " +
                        "Please register your Debug Token in Firebase Console."

            "quota" in errorText ||
                    "resource_exhausted" in errorText ->

                "Gemini usage limit reached. Please try again later."

            isServiceOverloaded(error) ->

                "Gemini is temporarily overloaded across the available models. Please wait a few minutes and try again."

            isModelUnavailable(error) ->

                "The configured Gemini models are unavailable. Update Firebase AI Logic to a currently supported model."

            "permission_denied" in errorText ||
                    "permission denied" in errorText ->

                "Firebase permission denied. " +
                        "Check your Firebase AI Logic setup."

            "not found" in errorText ||
                    "404" in errorText ->

                "Gemini model or API configuration could not be found. " +
                        "Please check your Firebase AI Logic configuration."

            "network" in errorText ||
                    "unable to resolve host" in errorText ->

                "Network connection problem. Please check your internet."

            else ->

                "Could not get an AI response.\n" +
                        "Details: ${details.ifBlank {
                            error.javaClass.simpleName
                        }}"
        }
    }

    private fun isServiceOverloaded(error: Throwable): Boolean {
        val errorText = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return "overloaded" in errorText ||
            "service unavailable" in errorText ||
            "503" in errorText ||
            "temporarily unavailable" in errorText
    }

    private fun isModelUnavailable(error: Throwable): Boolean {
        val errorText = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase()
        return "no longer available" in errorText ||
            "model is unavailable" in errorText ||
            "unknown model" in errorText ||
            "model not found" in errorText
    }

    private fun addMessageBubble(
        text: String,
        isUser: Boolean
    ) {

        val row = LinearLayout(this).apply {

            gravity = if (isUser) {
                Gravity.END
            } else {
                Gravity.START
            }

            setPadding(
                dp(12),
                dp(4),
                dp(12),
                dp(4)
            )
        }

        val bubble = TextView(this).apply {

            this.text = text
            textSize = 16f

            setTextColor(
                if (isUser) {
                    getColor(R.color.white)
                } else {
                    getColor(R.color.text_primary)
                }
            )

            if (isUser) {
                typeface = Typeface.DEFAULT_BOLD
            }

            setPadding(
                dp(14),
                dp(10),
                dp(14),
                dp(10)
            )

            maxWidth = (
                    resources.displayMetrics.widthPixels * 0.78f
                    ).toInt()

            background = GradientDrawable().apply {

                setColor(
                    if (isUser) {
                        getColor(R.color.ai_user_bubble)
                    } else {
                        getColor(R.color.surface_card)
                    }
                )

                cornerRadius = dp(18).toFloat()
            }
        }

        row.addView(
            bubble,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        messagesLayout.addView(row)

        messagesScroll.post {
            messagesScroll.fullScroll(
                ScrollView.FOCUS_DOWN
            )
        }
    }

    private fun dp(value: Int): Int {
        return (
                value * resources.displayMetrics.density
                ).toInt()
    }
}

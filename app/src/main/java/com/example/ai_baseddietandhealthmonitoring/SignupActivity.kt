package com.example.ai_baseddietandhealthmonitoring

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import android.text.method.PasswordTransformationMethod
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.FirebaseException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import java.util.concurrent.TimeUnit

class SignupActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore

    private lateinit var nameEditText: EditText
    private lateinit var usernameEditText: EditText
    private lateinit var emailEditText: EditText
    private lateinit var phoneEditText: EditText
    private lateinit var passwordEditText: EditText
    private lateinit var otpEditText: EditText

    private lateinit var usernameStatusText: TextView
    private lateinit var sendOtpButton: Button
    private lateinit var verifyOtpButton: Button
    private lateinit var signupButton: Button

    private var verificationId: String? = null
    private var phoneVerified = false
    private var usernameAvailable = false
    private var usernameCheckFinished = false
    private var verifiedPhone = ""

    private val handler = Handler(Looper.getMainLooper())
    private var usernameCheckRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_signup)

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        nameEditText = findViewById(R.id.nameEditText)
        usernameEditText = findViewById(R.id.usernameEditText)
        emailEditText = findViewById(R.id.emailEditText)
        phoneEditText = findViewById(R.id.phoneEditText)
        passwordEditText = findViewById(R.id.passwordEditText)
        configurePasswordVisibilityToggle(
            findViewById(R.id.passwordVisibilityButton)
        )
        otpEditText = findViewById(R.id.otpEditText)

        usernameStatusText = findViewById(R.id.usernameStatusText)
        sendOtpButton = findViewById(R.id.sendOtpButton)
        verifyOtpButton = findViewById(R.id.verifyOtpButton)
        signupButton = findViewById(R.id.signupButton)

        val backButton = findViewById<Button>(R.id.backToLoginButton)

        usernameEditText.addTextChangedListener(object : TextWatcher {

            override fun beforeTextChanged(
                s: CharSequence?,
                start: Int,
                count: Int,
                after: Int
            ) {}

            override fun onTextChanged(
                s: CharSequence?,
                start: Int,
                before: Int,
                count: Int
            ) {
                usernameAvailable = false
                usernameCheckFinished = false

                usernameCheckRunnable?.let {
                    handler.removeCallbacks(it)
                }

                val username = s.toString().trim().lowercase()

                if (!username.matches(Regex("^[a-z0-9_]{3,20}$"))) {
                    usernameStatusText.text =
                        "Use 3–20 letters, numbers or underscores"

                    usernameStatusText.setTextColor(
                        android.graphics.Color.RED
                    )
                    return
                }

                usernameStatusText.text = "Checking username..."

                usernameStatusText.setTextColor(
                    android.graphics.Color.GRAY
                )

                usernameCheckRunnable = Runnable {
                    checkUsername(username)
                }

                handler.postDelayed(usernameCheckRunnable!!, 500)
            }

            override fun afterTextChanged(s: Editable?) {}
        })

        sendOtpButton.setOnClickListener {
            sendPhoneOtp()
        }

        verifyOtpButton.setOnClickListener {
            verifyPhoneOtp()
        }

        signupButton.setOnClickListener {
            createAccount()
        }

        backButton.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    private fun configurePasswordVisibilityToggle(button: ImageButton) {
        button.setOnClickListener {
            val isPasswordVisible = passwordEditText.transformationMethod == null
            val selection = passwordEditText.selectionStart

            passwordEditText.transformationMethod =
                if (isPasswordVisible) PasswordTransformationMethod.getInstance() else null
            button.setImageResource(
                if (isPasswordVisible) R.drawable.ic_visibility else R.drawable.ic_visibility_off
            )
            button.contentDescription =
                if (isPasswordVisible) "Show password" else "Hide password"
            passwordEditText.setSelection(
                selection.coerceIn(0, passwordEditText.text.length)
            )
        }
    }

    private fun checkUsername(username: String) {

        db.collection("usernames")
            .document(username)
            .get(Source.SERVER)
            .addOnSuccessListener { document ->

                val currentUsername =
                    usernameEditText.text.toString()
                        .trim()
                        .lowercase()

                if (currentUsername != username) return@addOnSuccessListener

                usernameCheckFinished = true
                usernameAvailable = !document.exists()

                if (usernameAvailable) {
                    usernameStatusText.text = "Username is available"

                    usernameStatusText.setTextColor(
                        android.graphics.Color.rgb(0, 140, 0)
                    )
                } else {
                    usernameStatusText.text = "Username already taken"

                    usernameStatusText.setTextColor(
                        android.graphics.Color.RED
                    )
                }
            }
            .addOnFailureListener { error ->

                usernameCheckFinished = true
                usernameAvailable = false

                usernameStatusText.text =
                    "Username check failed: ${error.localizedMessage}"

                usernameStatusText.setTextColor(
                    android.graphics.Color.RED
                )
            }
    }

    private fun sendPhoneOtp() {

        val phone = phoneEditText.text.toString().trim()

        if (!phone.matches(Regex("^\\+[1-9][0-9]{7,14}$"))) {
            phoneEditText.error =
                "Use international format, e.g. +8801XXXXXXXXX"
            phoneEditText.requestFocus()
            return
        }

        sendOtpButton.isEnabled = false

        val callbacks =
            object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {

                override fun onVerificationCompleted(
                    credential: PhoneAuthCredential
                ) {
                    signInWithPhoneCredential(credential)
                }

                override fun onVerificationFailed(
                    e: FirebaseException
                ) {
                    sendOtpButton.isEnabled = true

                    Toast.makeText(
                        this@SignupActivity,
                        "OTP error: ${e.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }

                override fun onCodeSent(
                    id: String,
                    token: PhoneAuthProvider.ForceResendingToken
                ) {
                    verificationId = id
                    sendOtpButton.isEnabled = true

                    Toast.makeText(
                        this@SignupActivity,
                        "OTP sent successfully",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

        val options = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phone)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(this)
            .setCallbacks(callbacks)
            .build()

        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    private fun verifyPhoneOtp() {

        val id = verificationId

        if (id == null) {
            Toast.makeText(
                this,
                "Please request OTP first",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val code = otpEditText.text.toString().trim()

        if (code.length != 6) {
            otpEditText.error = "Enter the 6-digit OTP"
            return
        }

        val credential =
            PhoneAuthProvider.getCredential(id, code)

        signInWithPhoneCredential(credential)
    }

    private fun signInWithPhoneCredential(
        credential: PhoneAuthCredential
    ) {

        verifyOtpButton.isEnabled = false
        sendOtpButton.isEnabled = false

        auth.signInWithCredential(credential)
            .addOnCompleteListener { task ->

                verifyOtpButton.isEnabled = true
                sendOtpButton.isEnabled = true

                if (task.isSuccessful) {

                    phoneVerified = true
                    verifiedPhone =
                        auth.currentUser?.phoneNumber ?: ""

                    Toast.makeText(
                        this,
                        "Phone number verified successfully",
                        Toast.LENGTH_LONG
                    ).show()

                    phoneEditText.isEnabled = false
                    otpEditText.isEnabled = false
                    sendOtpButton.isEnabled = false
                    verifyOtpButton.isEnabled = false

                } else {

                    phoneVerified = false

                    Toast.makeText(
                        this,
                        "OTP verification failed: ${
                            task.exception?.localizedMessage
                        }",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    private fun createAccount() {

        val name = nameEditText.text.toString().trim()
        val username = usernameEditText.text.toString()
            .trim().lowercase()
        val email = emailEditText.text.toString().trim()
        val phone = phoneEditText.text.toString().trim()
        val password = passwordEditText.text.toString()

        if (name.isEmpty()) {
            nameEditText.error = "Enter your name"
            return
        }

        if (!username.matches(Regex("^[a-z0-9_]{3,20}$"))) {
            usernameEditText.error = "Invalid username"
            return
        }

        if (!usernameCheckFinished) {
            Toast.makeText(
                this,
                "Please wait for username checking",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (!usernameAvailable) {
            usernameEditText.error =
                "Choose an available username"
            return
        }

        if (email.isEmpty() ||
            !android.util.Patterns.EMAIL_ADDRESS
                .matcher(email).matches()
        ) {
            emailEditText.error = "Enter a valid email"
            return
        }

        if (!phoneVerified || verifiedPhone != phone) {
            Toast.makeText(
                this,
                "Please verify your phone number first",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        if (password.length < 6) {
            passwordEditText.error =
                "Password must be at least 6 characters"
            return
        }

        val currentUser = auth.currentUser

        if (currentUser == null) {
            Toast.makeText(
                this,
                "Verify your phone number first",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        signupButton.isEnabled = false

        val uid = currentUser.uid

        val usernameRef = db.collection("usernames")
            .document(username)

        val userRef = db.collection("users")
            .document(uid)

        db.runTransaction { transaction ->

            val existing = transaction.get(usernameRef)

            if (existing.exists()) {
                throw IllegalStateException("Username already taken")
            }

            transaction.set(
                usernameRef,
                mapOf(
                    "uid" to uid,
                    "username" to username
                )
            )

        }.addOnSuccessListener {

            val emailCredential =
                EmailAuthProvider.getCredential(email, password)

            currentUser.linkWithCredential(emailCredential)
                .addOnCompleteListener { linkTask ->

                    if (!linkTask.isSuccessful) {

                        usernameRef.delete()
                        signupButton.isEnabled = true

                        Toast.makeText(
                            this,
                            "Account linking failed: ${
                                linkTask.exception?.localizedMessage
                            }",
                            Toast.LENGTH_LONG
                        ).show()

                        return@addOnCompleteListener
                    }

                    auth.currentUser?.sendEmailVerification()
                        ?.addOnCompleteListener { emailTask ->

                            if (!emailTask.isSuccessful) {

                                signupButton.isEnabled = true

                                Toast.makeText(
                                    this,
                                    "Could not send verification email: ${
                                        emailTask.exception?.localizedMessage
                                    }",
                                    Toast.LENGTH_LONG
                                ).show()

                                return@addOnCompleteListener
                            }

                            val userData = hashMapOf(
                                "uid" to uid,
                                "name" to name,
                                "username" to username,
                                "email" to email,
                                "phone" to verifiedPhone,
                                "emailVerified" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )

                            userRef.set(userData, SetOptions.merge())
                                .addOnSuccessListener {

                                    signupButton.isEnabled = true

                                    Toast.makeText(
                                        this,
                                        "Account created. Check your email and verify it before logging in.",
                                        Toast.LENGTH_LONG
                                    ).show()

                                    auth.signOut()

                                    startActivity(
                                        Intent(
                                            this,
                                            LoginActivity::class.java
                                        )
                                    )

                                    finish()
                                }
                                .addOnFailureListener { error ->

                                    signupButton.isEnabled = true

                                    Toast.makeText(
                                        this,
                                        "Profile save failed: ${error.localizedMessage}",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                        }
                }
        }.addOnFailureListener { error ->

            signupButton.isEnabled = true

            Toast.makeText(
                this,
                error.localizedMessage ?: "Username reservation failed",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onDestroy() {
        usernameCheckRunnable?.let {
            handler.removeCallbacks(it)
        }

        super.onDestroy()
    }
}

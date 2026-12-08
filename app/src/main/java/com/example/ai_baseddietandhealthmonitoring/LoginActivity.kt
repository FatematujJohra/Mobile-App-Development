package com.example.ai_baseddietandhealthmonitoring

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import android.text.method.PasswordTransformationMethod
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var emailEditText: EditText
    private lateinit var passwordEditText: EditText
    private lateinit var loginButton: Button
    private lateinit var resendVerificationButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        auth = FirebaseAuth.getInstance()

        emailEditText = findViewById(R.id.emailEditText)
        passwordEditText = findViewById(R.id.passwordEditText)
        configurePasswordVisibilityToggle(
            findViewById(R.id.passwordVisibilityButton)
        )
        loginButton = findViewById(R.id.loginButton)
        resendVerificationButton = findViewById(R.id.resendVerificationButton)
        findViewById<TextView>(R.id.forgotPasswordTextView).setOnClickListener {
            sendPasswordResetEmail()
        }
        resendVerificationButton.setOnClickListener {
            resendVerificationEmail()
        }

        val backToHomeButton =
            findViewById<Button>(R.id.backToHomeButton)

        // Check whether a user is already logged in.
        checkExistingSession()

        loginButton.setOnClickListener {
            loginUser()
        }

        backToHomeButton.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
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

    private fun checkExistingSession() {
        val user = auth.currentUser ?: return

        loginButton.isEnabled = false
        loginButton.text = "Checking session..."

        user.reload().addOnCompleteListener { task ->

            loginButton.isEnabled = true
            loginButton.text = "LOGIN"

            if (!task.isSuccessful) {
                Toast.makeText(
                    this,
                    "Could not verify session. Please login again.",
                    Toast.LENGTH_SHORT
                ).show()
                return@addOnCompleteListener
            }

            val refreshedUser = auth.currentUser

            if (refreshedUser != null &&
                refreshedUser.isEmailVerified
            ) {
                openHome()
            } else {
                auth.signOut()
            }
        }
    }

    private fun loginUser() {
        val email = emailEditText.text.toString().trim()
        val password = passwordEditText.text.toString()

        if (email.isEmpty()) {
            emailEditText.error = "Enter your email"
            return
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailEditText.error = "Enter a valid email"
            return
        }

        if (password.isEmpty()) {
            passwordEditText.error = "Enter your password"
            return
        }

        loginButton.isEnabled = false
        loginButton.text = "Logging in..."

        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->

                if (!task.isSuccessful) {
                    loginButton.isEnabled = true
                    loginButton.text = "LOGIN"

                    Toast.makeText(
                        this,
                        "Login failed: ${
                            task.exception?.localizedMessage
                                ?: "Please try again"
                        }",
                        Toast.LENGTH_LONG
                    ).show()

                    return@addOnCompleteListener
                }

                val user = auth.currentUser

                if (user == null) {
                    loginButton.isEnabled = true
                    loginButton.text = "LOGIN"
                    auth.signOut()
                    return@addOnCompleteListener
                }

                user.reload().addOnCompleteListener { reloadTask ->

                    loginButton.isEnabled = true
                    loginButton.text = "LOGIN"

                    if (!reloadTask.isSuccessful) {
                        Toast.makeText(
                            this,
                            "Could not verify your account. Try again.",
                            Toast.LENGTH_LONG
                        ).show()
                        auth.signOut()
                        return@addOnCompleteListener
                    }

                    val refreshedUser = auth.currentUser

                    if (refreshedUser?.isEmailVerified == true) {
                        Toast.makeText(
                            this,
                            "Login successful!",
                            Toast.LENGTH_SHORT
                        ).show()

                        // Firebase automatically keeps the login session.
                        openHome()

                    } else {
                        auth.signOut()

                        Toast.makeText(
                            this,
                            "Please verify your email before logging in.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
    }

    private fun sendPasswordResetEmail() {
        val email = emailEditText.text.toString().trim()
        if (email.isEmpty()) {
            emailEditText.error = "Enter your email"
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailEditText.error = "Enter a valid email"
            return
        }

        auth.sendPasswordResetEmail(email)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    Toast.makeText(
                        this,
                        "Password reset email sent.",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(
                        this,
                        "Could not send reset email: ${
                            task.exception?.localizedMessage ?: "Please try again."
                        }",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    private fun resendVerificationEmail() {
        val email = emailEditText.text.toString().trim()
        val password = passwordEditText.text.toString()

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailEditText.error = "Enter the email used to create your account"
            return
        }
        if (password.isBlank()) {
            passwordEditText.error = "Enter your password to resend the link"
            return
        }

        resendVerificationButton.isEnabled = false
        resendVerificationButton.text = "Sending..."
        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { signInTask ->
                if (!signInTask.isSuccessful) {
                    auth.signOut()
                    finishResendRequest()
                    Toast.makeText(
                        this,
                        "Could not verify account: ${
                            signInTask.exception?.localizedMessage ?: "Check your email and password."
                        }",
                        Toast.LENGTH_LONG
                    ).show()
                    return@addOnCompleteListener
                }

                val user = auth.currentUser
                if (user == null) {
                    auth.signOut()
                    finishResendRequest()
                    Toast.makeText(
                        this,
                        "Could not load your account. Please try again.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@addOnCompleteListener
                }

                user.reload().addOnCompleteListener(this) { reloadTask ->
                    val refreshedUser = auth.currentUser
                    if (!reloadTask.isSuccessful || refreshedUser == null) {
                        auth.signOut()
                        finishResendRequest()
                        Toast.makeText(
                            this,
                            "Could not check verification status. Please try again.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@addOnCompleteListener
                    }

                    if (refreshedUser.isEmailVerified) {
                        auth.signOut()
                        finishResendRequest()
                        Toast.makeText(
                            this,
                            "Email is already verified. You can log in now.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@addOnCompleteListener
                    }

                    refreshedUser.sendEmailVerification()
                        .addOnCompleteListener(this) { emailTask ->
                            auth.signOut()
                            finishResendRequest()
                            Toast.makeText(
                                this,
                                if (emailTask.isSuccessful) {
                                    "Verification link sent. Check your inbox and spam folder."
                                } else {
                                    "Could not send verification email: ${
                                        emailTask.exception?.localizedMessage ?: "Please try again."
                                    }"
                                },
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
            }
    }

    private fun finishResendRequest() {
        resendVerificationButton.isEnabled = true
        resendVerificationButton.text = "Resend verification email"
    }

    private fun openHome() {
        val intent = Intent(this, DashboardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        startActivity(intent)
        finish()
    }
}

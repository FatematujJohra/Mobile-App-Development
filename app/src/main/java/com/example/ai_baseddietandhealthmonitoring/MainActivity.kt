package com.example.ai_baseddietandhealthmonitoring

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        auth = FirebaseAuth.getInstance()

        // Show the welcome page.
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.loginButton).setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
        }

        findViewById<Button>(R.id.signupButton).setOnClickListener {
            startActivity(Intent(this, SignupActivity::class.java))
        }

        // Check whether a Firebase session already exists.
        checkExistingSession()
    }

    private fun checkExistingSession() {

        val currentUser = auth.currentUser ?: return

        currentUser.reload().addOnCompleteListener(this) { task ->

            if (isFinishing || isDestroyed) return@addOnCompleteListener

            if (!task.isSuccessful) {
                Toast.makeText(
                    this,
                    "Could not verify your session. Please login again.",
                    Toast.LENGTH_SHORT
                ).show()
                return@addOnCompleteListener
            }

            val refreshedUser = auth.currentUser

            if (refreshedUser != null && refreshedUser.isEmailVerified) {
                openHome()
            }
        }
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

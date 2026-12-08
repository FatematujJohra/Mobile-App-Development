package com.example.ai_baseddietandhealthmonitoring

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class EvaluationFeatureActivity : AppCompatActivity() {

    private var ratingListener: ListenerRegistration? = null
    private var summaryListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_evaluation_feature)

        val ratingBar = findViewById<RatingBar>(R.id.ratingBar)
        val gold = ColorStateList.valueOf(Color.rgb(255, 193, 7))
        ratingBar.progressTintList = gold
        ratingBar.secondaryProgressTintList = gold
        ratingBar.setIsIndicator(false)
        ratingBar.isEnabled = true
        ratingBar.isClickable = true
        ratingBar.isFocusable = true
        ratingBar.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.parent?.requestDisallowInterceptTouchEvent(false)
            }
            false
        }
        val feedbackPreferences = getSharedPreferences("feature_feedback", MODE_PRIVATE)
        ratingBar.rating = feedbackPreferences.getFloat("rating", 4f)
        val reviewInput = findViewById<EditText>(R.id.reviewEditText)
        val savedReviewText = findViewById<TextView>(R.id.savedReviewTextView)
        val ratingSummaryText = findViewById<TextView>(R.id.ratingSummaryTextView)
        reviewInput.setText(feedbackPreferences.getString("review_text", ""))
        val savedReview = feedbackPreferences.getString("review_text", "").orEmpty()
        if (savedReview.isNotBlank()) {
            savedReviewText.text = "Your latest review\n\n$savedReview"
            savedReviewText.visibility = android.view.View.VISIBLE
        }

        ratingBar.setOnRatingBarChangeListener { _, rating, fromUser ->
            if (fromUser) {
                feedbackPreferences.edit().putFloat("rating", rating).apply()
                animateSelectedStars(ratingBar, rating)
            }
        }

        val auth = FirebaseAuth.getInstance()
        val db = FirebaseFirestore.getInstance()
        val user = auth.currentUser
        if (user != null) {
            ratingListener = db.collection("appRatings")
                .document(user.uid)
                .addSnapshotListener(this) { snapshot, error ->
                    if (error != null) {
                        Toast.makeText(
                            this,
                            "Could not load your saved review: ${error.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                        return@addSnapshotListener
                    }
                    if (snapshot?.exists() == true) {
                        val savedRating = snapshot.getLong("rating")?.toFloat()
                        if (savedRating != null) {
                            ratingBar.rating = savedRating
                            feedbackPreferences.edit().putFloat("rating", savedRating).apply()
                        }
                        val savedText = snapshot.getString("review").orEmpty()
                        reviewInput.setText(savedText)
                        feedbackPreferences.edit().putString("review_text", savedText).apply()
                        savedReviewText.text = if (savedText.isBlank()) {
                            "Your rating: ${savedRating?.toInt() ?: ratingBar.rating.toInt()}/5"
                        } else {
                            "Your latest review\n\n$savedText"
                        }
                        savedReviewText.visibility = android.view.View.VISIBLE
                    }
                }

            summaryListener = db.collection("appRatings")
                .addSnapshotListener(this) { snapshot, error ->
                    if (error != null) {
                        ratingSummaryText.text = "Live app rating is unavailable."
                        return@addSnapshotListener
                    }
                    val ratings = snapshot?.documents.orEmpty().mapNotNull {
                        it.getLong("rating")?.toInt()?.takeIf { value -> value in 1..5 }
                    }
                    ratingSummaryText.text = if (ratings.isEmpty()) {
                        "No ratings yet"
                    } else {
                        "Live app rating: %.1f/5 · %d rating%s".format(
                            java.util.Locale.getDefault(),
                            ratings.average(),
                            ratings.size,
                            if (ratings.size == 1) "" else "s"
                        )
                    }
                }
        } else {
            ratingSummaryText.text = "Login to rate the app"
        }

        findViewById<Button>(R.id.submitReviewButton).setOnClickListener {
            val currentUser = auth.currentUser
            if (currentUser == null) {
                Toast.makeText(this, "Please login to submit a rating.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val review = reviewInput.text.toString().trim()
            if (review.length > 1000) {
                reviewInput.error = "Review must be 1000 characters or fewer"
                return@setOnClickListener
            }
            val submitButton = findViewById<Button>(R.id.submitReviewButton)
            submitButton.isEnabled = false
            db.collection("appRatings")
                .document(currentUser.uid)
                .set(
                    mapOf(
                        "uid" to currentUser.uid,
                        "rating" to ratingBar.rating.toInt(),
                        "review" to review,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .addOnSuccessListener {
                    submitButton.isEnabled = true
                    Toast.makeText(this, "Your rating was saved.", Toast.LENGTH_SHORT).show()
                }
                .addOnFailureListener { error ->
                    submitButton.isEnabled = true
                    Toast.makeText(
                        this,
                        "Could not save your rating: ${error.localizedMessage}",
                        Toast.LENGTH_LONG
                    ).show()
                }

            feedbackPreferences.edit()
                .putFloat("rating", ratingBar.rating)
                .putString("review_text", review)
                .apply()
        }
    }

    override fun onDestroy() {
        ratingListener?.remove()
        summaryListener?.remove()
        super.onDestroy()
    }

    private fun animateSelectedStars(ratingBar: RatingBar, rating: Float) {
        val selectedStars = rating.toInt().coerceIn(0, ratingBar.numStars)
        if (selectedStars == 0) return
        AnimatorSet().apply {
            playTogether(
                ObjectAnimator.ofFloat(ratingBar, View.SCALE_X, 1f, 1.12f, 1f),
                ObjectAnimator.ofFloat(ratingBar, View.SCALE_Y, 1f, 1.12f, 1f),
                ObjectAnimator.ofFloat(ratingBar, View.ROTATION, 0f, 5f, 0f)
            )
            duration = 360
            startDelay = (5 - selectedStars) * 35L
            start()
        }
    }
}
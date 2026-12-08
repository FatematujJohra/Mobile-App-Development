package com.example.ai_baseddietandhealthmonitoring

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

class CommunityActivity : AppCompatActivity() {

    companion object {
        private const val POSTS_COLLECTION = "communityPosts"
        private const val CLOUDINARY_CLOUD_NAME = "omrs0gkt"
        private const val CLOUDINARY_UPLOAD_PRESET = "community_upload"
        private const val MAX_IMAGE_BYTES = 8L * 1024L * 1024L
        private const val FEED_PAGE_SIZE = 10L
        private const val SAVED_POSTS_PREFERENCES = "community_saved_posts"
        private const val SAVED_POST_IDS = "saved_post_ids"
        private const val MENU_SAVE_POST = 1
        private const val MENU_DELETE_POST = 2
        private val REACTION_TYPES = listOf("like", "love", "care", "dislike", "sad", "angry")
    }

    private val purple by lazy { getColor(R.color.community_header) }
    private val ink by lazy { getColor(R.color.text_primary) }
    private val httpClient = OkHttpClient()
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private val postListeners = mutableListOf<ListenerRegistration>()

    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private lateinit var postEditText: EditText
    private lateinit var selectedImageView: ImageView
    private lateinit var publishButton: Button
    private lateinit var chooseImageButton: Button
    private lateinit var feedContainer: LinearLayout
    private lateinit var feedProgressBar: ProgressBar
    private lateinit var loadMoreButton: Button

    private var selectedImageUri: Uri? = null
    private var feedListener: ListenerRegistration? = null
    private var loadedPosts = mutableListOf<DocumentSnapshot>()
    private var hasMorePosts = true
    private var loadingMorePosts = false

    private val imagePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        selectedImageUri = uri
        if (uri == null) {
            selectedImageView.setImageDrawable(null)
            selectedImageView.visibility = View.GONE
            chooseImageButton.text = "📷 Add photo to post"
            return@registerForActivityResult
        }

        try {
            contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Temporary read permission is enough while this screen remains open.
        }

        selectedImageView.setImageURI(uri)
        selectedImageView.visibility = View.VISIBLE
        chooseImageButton.text = "📷 Change photo"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_community)
        window.statusBarColor = purple

        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()

        postEditText = findViewById(R.id.postEditText)
        selectedImageView = findViewById(R.id.selectedImageView)
        publishButton = findViewById(R.id.publishButton)
        chooseImageButton = findViewById(R.id.chooseImageButton)
        feedContainer = findViewById(R.id.feedContainer)
        feedProgressBar = findViewById(R.id.feedProgressBar)
        loadMoreButton = findViewById(R.id.loadMorePostsButton)

        if (auth.currentUser == null) {
            Toast.makeText(this, "Please login first", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        chooseImageButton.setOnClickListener {
            imagePicker.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
        }
        publishButton.setOnClickListener { publishPost() }
        loadMoreButton.setOnClickListener { loadMorePosts() }

        listenToFeed()
    }

    private fun publishPost() {
        val user = auth.currentUser ?: return
        val caption = postEditText.text.toString().trim()
        val imageUri = selectedImageUri

        if (caption.isBlank() && imageUri == null) {
            postEditText.error = "Write something or add a photo"
            return
        }

        setPublishing(true, if (imageUri == null) "Posting..." else "Uploading photo...")
        val username = displayName(user.displayName, user.email)

        if (imageUri == null) {
            savePost(user.uid, username, caption, null)
        } else {
            uploadToCloudinary(imageUri) { imageUrl, error ->
                if (isFinishing || isDestroyed) return@uploadToCloudinary
                if (imageUrl == null) {
                    setPublishing(false)
                    Toast.makeText(
                        this,
                        "Photo upload failed: ${error ?: "Please try again."}",
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    savePost(user.uid, username, caption, imageUrl)
                }
            }
        }
    }

    private fun uploadToCloudinary(
        uri: Uri,
        onResult: (String?, String?) -> Unit
    ) {
        ioExecutor.execute {
            try {
                val mimeType = contentResolver.getType(uri) ?: "image/jpeg"
                if (mimeType !in listOf("image/jpeg", "image/png", "image/webp")) {
                    runOnUiThread { onResult(null, "Choose a JPG, PNG, or WEBP image.") }
                    return@execute
                }

                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IOException("Could not read the selected image.")

                if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) {
                    runOnUiThread {
                        onResult(null, "Image must be smaller than 8 MB.")
                    }
                    return@execute
                }

                val mediaType = mimeType.toMediaTypeOrNull()
                val filePart = bytes.toRequestBody(mediaType)
                val requestBody = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("upload_preset", CLOUDINARY_UPLOAD_PRESET)
                    .addFormDataPart(
                        "file",
                        "community_${System.currentTimeMillis()}",
                        filePart
                    )
                    .build()

                val url = "https://api.cloudinary.com/v1_1/$CLOUDINARY_CLOUD_NAME/image/upload"
                val request = Request.Builder()
                    .url(url)
                    .post(requestBody)
                    .build()

                httpClient.newCall(request).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        runOnUiThread { onResult(null, e.localizedMessage) }
                    }

                    override fun onResponse(call: Call, response: Response) {
                        response.use {
                            val body = it.body?.string().orEmpty()
                            if (!it.isSuccessful) {
                                val message = try {
                                    JSONObject(body).optString("error", "Cloudinary rejected the upload")
                                } catch (_: Exception) {
                                    "Cloudinary upload error (${it.code})"
                                }
                                runOnUiThread { onResult(null, message) }
                                return
                            }

                            val secureUrl = try {
                                JSONObject(body).optString("secure_url").takeIf { value ->
                                    value.startsWith("https://")
                                }
                            } catch (_: Exception) {
                                null
                            }

                            runOnUiThread {
                                if (secureUrl == null) {
                                    onResult(null, "Cloudinary did not return a secure image URL.")
                                } else {
                                    onResult(secureUrl, null)
                                }
                            }
                        }
                    }
                })
            } catch (e: Exception) {
                runOnUiThread { onResult(null, e.localizedMessage) }
            }
        }
    }

    private fun savePost(uid: String, username: String, caption: String, imageUrl: String?) {
        val postData = hashMapOf<String, Any>(
            "uid" to uid,
            "username" to username,
            "text" to caption,
            "createdAt" to FieldValue.serverTimestamp()
        )
        if (imageUrl != null) postData["imageUrl"] = imageUrl

        db.collection(POSTS_COLLECTION)
            .add(postData)
            .addOnSuccessListener {
                postEditText.text.clear()
                selectedImageUri = null
                selectedImageView.setImageDrawable(null)
                selectedImageView.visibility = View.GONE
                chooseImageButton.text = "📷 Add photo to post"
                setPublishing(false)
                Toast.makeText(this, "Post shared!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { error ->
                setPublishing(false)
                showError("Could not publish post", error)
            }
    }

    private fun setPublishing(isPublishing: Boolean, label: String = "Post") {
        publishButton.isEnabled = !isPublishing
        publishButton.text = if (isPublishing) label else "Post"
        chooseImageButton.isEnabled = !isPublishing
    }

    private fun listenToFeed() {
        feedListener = db.collection(POSTS_COLLECTION)
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(FEED_PAGE_SIZE)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    feedProgressBar.visibility = View.GONE
                    showError("Could not load community feed", error)
                    return@addSnapshotListener
                }
                if (snapshot == null) return@addSnapshotListener

                feedProgressBar.visibility = View.GONE
                val latestPosts = snapshot.documents
                val latestIds = latestPosts.mapTo(mutableSetOf()) { it.id }
                loadedPosts = (latestPosts + loadedPosts.filterNot {
                    it.id in latestIds
                })
                    .distinctBy { it.id }
                    .sortedByDescending {
                        it.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                    }
                    .toMutableList()
                hasMorePosts = latestPosts.size.toLong() == FEED_PAGE_SIZE
                renderFeed()
            }
    }

    private fun loadMorePosts() {
        if (loadingMorePosts || !hasMorePosts) return
        val cursor = loadedPosts.lastOrNull() ?: return

        loadingMorePosts = true
        loadMoreButton.isEnabled = false
        loadMoreButton.text = "Loading..."
        db.collection(POSTS_COLLECTION)
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .startAfter(cursor)
            .limit(FEED_PAGE_SIZE)
            .get()
            .addOnSuccessListener { snapshot ->
                val existingIds = loadedPosts.mapTo(mutableSetOf()) { it.id }
                loadedPosts.addAll(snapshot.documents.filterNot {
                    it.id in existingIds
                })
                hasMorePosts = snapshot.size().toLong() == FEED_PAGE_SIZE
                renderFeed()
            }
            .addOnFailureListener { error ->
                showError("Could not load more posts", error)
            }
            .addOnCompleteListener {
                loadingMorePosts = false
                loadMoreButton.isEnabled = hasMorePosts
                loadMoreButton.text = if (hasMorePosts) "Load more posts" else "No more posts"
                loadMoreButton.visibility = if (loadedPosts.isEmpty()) View.GONE else View.VISIBLE
            }
    }

    private fun renderFeed() {
        clearPostListeners()
        feedContainer.removeAllViews()

        if (loadedPosts.isEmpty()) {
            loadMoreButton.visibility = View.GONE
            feedContainer.addView(TextView(this).apply {
                text = "No posts yet. Share the first update!"
                textSize = 15f
                setTextColor(ink)
                setPadding(dp(18), dp(16), dp(18), dp(16))
            })
            return
        }

        loadedPosts.forEach { feedContainer.addView(createPostCard(it)) }
        loadMoreButton.visibility = View.VISIBLE
        loadMoreButton.isEnabled = hasMorePosts && !loadingMorePosts
        loadMoreButton.text = if (hasMorePosts) "Load more posts" else "No more posts"
    }

    private fun createPostCard(post: DocumentSnapshot): View {
        val postId = post.id
        val caption = post.getString("text").orEmpty()
        val imageUrl = post.getString("imageUrl")
        val username = post.getString("username") ?: "User"

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedBackground(
                getColor(R.color.community_surface),
                getColor(R.color.community_border),
                16
            )
        }
        val cardParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(dp(12), dp(8), dp(12), dp(8)) }

        val authorRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        authorRow.addView(TextView(this).apply {
            text = "👤  $username"
            textSize = 16f
            setTextColor(ink)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        authorRow.addView(Button(this).apply {
            text = "⋮"
            textSize = 24f
            isAllCaps = false
            minWidth = dp(44)
            setPadding(0, 0, 0, 0)
            setTextColor(getColor(R.color.text_primary))
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                getColor(R.color.community_surface)
            )
            contentDescription = "Post options"
            setOnClickListener { anchor ->
                showPostOptions(anchor, postId, post.getString("uid") == auth.currentUser?.uid)
            }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        card.addView(authorRow, matchWidth())

        if (caption.isNotBlank()) {
            card.addView(TextView(this).apply {
                text = caption
                textSize = 15f
                setTextColor(ink)
                setPadding(0, dp(10), 0, dp(10))
            }, matchWidth())
            extractVideoUrl(caption)?.let { videoUrl ->
                card.addView(Button(this).apply {
                    this.text = "▶ Play video"
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    background = roundedBackground(purple, 0, 18)
                    setPadding(dp(14), dp(6), dp(14), dp(6))
                    setOnClickListener { openSharedVideo(videoUrl) }
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    dp(38)
                ).apply { bottomMargin = dp(8) })
            }
        }

        if (!imageUrl.isNullOrBlank()) {
            val postImage = ImageView(this).apply {
                contentDescription = "Community post photo"
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = roundedBackground(
                    getColor(R.color.community_image_placeholder),
                    0,
                    12
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(240)
                ).apply { bottomMargin = dp(8) }
            }
            card.addView(postImage)
            loadPostImage(imageUrl, postImage)
        }

        val reactionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        val reactionButtons = mapOf(
            "like" to actionButton("\uD83D\uDC4D Like")
        )
        val reactionCounts = mutableMapOf(
            "like" to 0,
            "love" to 0,
            "care" to 0,
            "dislike" to 0,
            "sad" to 0,
            "angry" to 0
        )
        var myReaction: String? = null
        var hasLoadedReactions = false

        fun renderReactionCounts() {
            reactionButtons.forEach { (reaction, button) ->
                val shownReaction = myReaction ?: reaction
                val count = reactionCounts[shownReaction] ?: 0
                val (emoji, label) = reactionDetails(shownReaction)
                button.text = "$emoji $count"
                button.contentDescription = "$label reaction, $count"
                button.setTextColor(
                    getColor(R.color.community_action_text)
                )
            }
        }

        fun updateReactionAfterWrite(reaction: String, oldReaction: String?) {
            if (hasLoadedReactions && myReaction != oldReaction) return
            if (oldReaction == reaction) {
                reactionCounts[reaction] = ((reactionCounts[reaction] ?: 0) - 1).coerceAtLeast(0)
                myReaction = null
            } else {
                if (oldReaction != null && reactionCounts.containsKey(oldReaction)) {
                    reactionCounts[oldReaction] =
                        ((reactionCounts[oldReaction] ?: 0) - 1).coerceAtLeast(0)
                }
                reactionCounts[reaction] = (reactionCounts[reaction] ?: 0) + 1
                myReaction = reaction
            }
            renderReactionCounts()
        }

        renderReactionCounts()
        val likeButton = reactionButtons.getValue("like")
        likeButton.setOnClickListener {
            toggleReaction(postId, "like") { old ->
                updateReactionAfterWrite("like", old)
            }
        }
        likeButton.contentDescription = "Like post. Press and hold for more reactions."
        likeButton.setOnLongClickListener {
            showReactionPicker(likeButton, postId, ::updateReactionAfterWrite)
            true
        }
        val commentsButton = actionButton("💬 Comment")
        val shareButton = actionButton("↗ Share")
        commentsButton.setOnClickListener { showCommentsDialog(postId) }
        shareButton.setOnClickListener { sharePost(caption, !imageUrl.isNullOrBlank()) }

        listOf(likeButton, commentsButton, shareButton).forEachIndexed { index, button ->
            button.textSize = 11f
            reactionRow.addView(
                button,
                LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                    if (index < 2) marginEnd = dp(6)
                }
            )
        }
        card.addView(reactionRow, matchWidth())
        listenToPostActivity(
            postId,
            reactionButtons,
            commentsButton,
            onReactionsChanged = { counts, selected ->
                reactionCounts.putAll(counts)
                myReaction = selected
                hasLoadedReactions = true
                renderReactionCounts()
            }
        )
        card.layoutParams = cardParams
        return card
    }

    private fun showPostOptions(anchor: View, postId: String, isOwnPost: Boolean) {
        val savedIds = getSharedPreferences(SAVED_POSTS_PREFERENCES, MODE_PRIVATE)
            .getStringSet(SAVED_POST_IDS, emptySet())
            .orEmpty()
        val isSaved = postId in savedIds

        PopupMenu(this, anchor).apply {
            menu.add(
                Menu.NONE,
                MENU_SAVE_POST,
                Menu.NONE,
                getString(if (isSaved) R.string.community_unsave_post else R.string.community_save_post)
            )
            if (isOwnPost) {
                menu.add(Menu.NONE, MENU_DELETE_POST, Menu.NONE, R.string.community_delete_post)
            }
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_SAVE_POST -> {
                        updateSavedPost(postId, isSaved)
                        true
                    }
                    MENU_DELETE_POST -> {
                        confirmDeletePost(postId)
                        true
                    }
                    else -> false
                }
            }
            show()
        }
    }

    private fun updateSavedPost(postId: String, isSaved: Boolean) {
        val preferences = getSharedPreferences(SAVED_POSTS_PREFERENCES, MODE_PRIVATE)
        val savedIds = preferences.getStringSet(SAVED_POST_IDS, emptySet())
            .orEmpty()
            .toMutableSet()
        if (isSaved) {
            savedIds.remove(postId)
        } else {
            savedIds.add(postId)
        }
        preferences.edit().putStringSet(SAVED_POST_IDS, savedIds).apply()
        Toast.makeText(
            this,
            getString(if (isSaved) R.string.community_post_unsaved else R.string.community_post_saved),
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun confirmDeletePost(postId: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.community_delete_post)
            .setMessage(R.string.community_delete_confirmation)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.community_delete_post) { _, _ ->
                db.collection(POSTS_COLLECTION).document(postId)
                    .delete()
                    .addOnSuccessListener {
                        loadedPosts.removeAll { it.id == postId }
                        val savedIds = getSharedPreferences(
                            SAVED_POSTS_PREFERENCES,
                            MODE_PRIVATE
                        ).getStringSet(SAVED_POST_IDS, emptySet())
                            .orEmpty()
                            .toMutableSet()
                        savedIds.remove(postId)
                        getSharedPreferences(SAVED_POSTS_PREFERENCES, MODE_PRIVATE)
                            .edit()
                            .putStringSet(SAVED_POST_IDS, savedIds)
                            .apply()
                        renderFeed()
                        Toast.makeText(
                            this,
                            R.string.community_post_deleted,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .addOnFailureListener { error ->
                        showError("Could not delete post", error)
                    }
            }
            .show()
    }

    private fun actionButton(label: String) = Button(this).apply {
        text = label
        textSize = 12f
        isAllCaps = false
        minWidth = 0
        setPadding(dp(2), 0, dp(2), 0)
        setTextColor(purple)
        backgroundTintList = android.content.res.ColorStateList.valueOf(
            getColor(R.color.community_action_surface)
        )
        setTextColor(getColor(R.color.community_action_text))
    }

    private fun listenToPostActivity(
        postId: String,
        reactionButtons: Map<String, Button>,
        commentsButton: Button,
        onReactionsChanged: (Map<String, Int>, String?) -> Unit
    ) {
        val postRef = db.collection(POSTS_COLLECTION).document(postId)
        postListeners += postRef.collection("reactions").addSnapshotListener { snapshot, error ->
            if (error != null) {
                showError("Could not load post reactions", error)
                return@addSnapshotListener
            }
            val docs = snapshot?.documents.orEmpty()
            val myReaction = docs.firstOrNull { it.id == auth.currentUser?.uid }
                ?.getString("reaction")
            val counts = REACTION_TYPES.associateWith { reaction ->
                docs.count { it.getString("reaction") == reaction }
            }
            onReactionsChanged(counts, myReaction)
            reactionButtons.forEach { (reaction, button) ->
                val shownReaction = myReaction ?: reaction
                val count = docs.count { it.getString("reaction") == shownReaction }
                val (emoji, label) = reactionDetails(shownReaction)
                button.text = "$emoji $count"
                button.contentDescription = "$label reaction, $count"
                button.setTextColor(getColor(R.color.community_action_text))
            }
        }
        postListeners += postRef.collection("comments").addSnapshotListener { snapshot, error ->
            if (error != null) {
                showError("Could not load post comments", error)
                return@addSnapshotListener
            }
            commentsButton.text = "💬 Comment · ${snapshot?.size() ?: 0}"
        }
    }

    private fun reactionDetails(reaction: String): Pair<String, String> = when (reaction) {
        "love" -> "❤️" to "Love"
        "care" -> "🤗" to "Care"
        "dislike" -> "👎" to "Dislike"
        "sad" -> "😢" to "Sad"
        "angry" -> "😠" to "Angry"
        else -> "👍" to "Like"
    }

    private fun showReactionPicker(
        anchor: View,
        postId: String,
        onReactionSaved: (String, String?) -> Unit
    ) {
        val options = listOf(
            "like" to ("👍" to "Like"),
            "love" to ("❤️" to "Love"),
            "care" to ("🤗" to "Care"),
            "dislike" to ("👎" to "Dislike"),
            "sad" to ("😢" to "Sad"),
            "angry" to ("😠" to "Angry")
        )
        val width = minOf(dp(294), resources.displayMetrics.widthPixels - dp(24))
        val picker = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = roundedBackground(
                getColor(R.color.community_surface),
                getColor(R.color.community_border),
                24
            )
        }
        val popup = PopupWindow(picker, width, dp(64), true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(
                roundedBackground(
                    getColor(R.color.community_surface),
                    getColor(R.color.community_border),
                    24
                )
            )
            elevation = dp(8).toFloat()
        }
        options.forEach { (reaction, details) ->
            val (emoji, label) = details
            val option = TextView(this).apply {
                text = emoji
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_primary))
                isClickable = true
                isFocusable = true
                contentDescription = "$label reaction"
                setOnClickListener {
                    popup.dismiss()
                    toggleReaction(postId, reaction) { old ->
                        onReactionSaved(reaction, old)
                    }
                }
            }
            picker.addView(option, LinearLayout.LayoutParams(0, dp(54), 1f))
        }
        popup.showAsDropDown(anchor, (anchor.width - width) / 2, -anchor.height - dp(64))
    }

    private fun toggleReaction(
        postId: String,
        reaction: String,
        onSuccess: (String?) -> Unit = {}
    ) {
        val user = auth.currentUser
        if (user == null) {
            showError("Could not update reaction", IllegalStateException("Please sign in again."))
            return
        }
        val ref = db.collection(POSTS_COLLECTION).document(postId)
            .collection("reactions").document(user.uid)

        db.runTransaction { transaction ->
            val old = transaction.get(ref).getString("reaction")
            if (old == reaction) {
                transaction.delete(ref)
            } else {
                transaction.set(ref, mapOf(
                    "uid" to user.uid,
                    "reaction" to reaction,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            old
        }.addOnSuccessListener(onSuccess)
            .addOnFailureListener { showError("Could not update reaction", it) }
    }

    private fun showCommentsDialog(postId: String) {
        val dialog = BottomSheetDialog(this)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12))
            background = roundedBackground(getColor(R.color.community_surface), 0, 24)
        }

        sheet.addView(TextView(this).apply {
            text = "Post Comments"
            textSize = 20f
            setTextColor(ink)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(-1, dp(48)))

        val commentsList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(commentsList) }
        sheet.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(4))
        }
        val input = EditText(this).apply {
            hint = "Write a comment..."
            textSize = 14f
            maxLines = 3
            setTextColor(ink)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = roundedBackground(
                getColor(R.color.community_surface),
                getColor(R.color.community_border),
                24
            )
        }
        val send = Button(this).apply {
            text = "Send"
            isAllCaps = false
            setOnClickListener { addComment(postId, input, this) }
        }
        row.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
        row.addView(send)
        sheet.addView(row, matchWidth())

        dialog.setContentView(sheet)
        dialog.show()

        val listener = db.collection(POSTS_COLLECTION).document(postId)
            .collection("comments")
            .addSnapshotListener { snapshot, error ->
                if (!dialog.isShowing) return@addSnapshotListener
                commentsList.removeAllViews()
                if (error != null) {
                    commentsList.addView(simpleText("Could not load comments."))
                    return@addSnapshotListener
                }
                val comments = snapshot?.documents.orEmpty().sortedBy {
                    it.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                }
                if (comments.isEmpty()) {
                    commentsList.addView(simpleText("No comments yet. Be the first to comment."))
                } else {
                    comments.forEach { comment ->
                        val name = comment.getString("username") ?: "User"
                        val text = comment.getString("text").orEmpty()
                        val date = comment.getTimestamp("createdAt")?.toDate()?.let {
                            SimpleDateFormat("d/M/yyyy · h:mm a", Locale.getDefault()).format(it)
                        } ?: "Just now"
                        commentsList.addView(LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(0, dp(10), 0, dp(10))
                            addView(TextView(this@CommunityActivity).apply {
                                this.text = name
                                textSize = 15f
                                setTextColor(ink)
                                typeface = android.graphics.Typeface.DEFAULT_BOLD
                            })
                            addView(TextView(this@CommunityActivity).apply {
                                this.text = text
                                textSize = 14f
                                setTextColor(ink)
                            })
                            extractVideoUrl(text)?.let { videoUrl ->
                                addView(Button(this@CommunityActivity).apply {
                                    this.text = "▶ Play video"
                                    isAllCaps = false
                                    setTextColor(Color.WHITE)
                                    background = roundedBackground(purple, 0, 18)
                                    setPadding(dp(14), dp(6), dp(14), dp(6))
                                    setOnClickListener {
                                        openSharedVideo(videoUrl)
                                        dialog.dismiss()
                                    }
                                }, LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.WRAP_CONTENT,
                                    dp(38)
                                ).apply { topMargin = dp(8) })
                            }
                            addView(TextView(this@CommunityActivity).apply {
                                this.text = date
                                textSize = 11f
                                setTextColor(getColor(R.color.community_muted))
                            })
                        })
                    }
                }
            }
        dialog.setOnDismissListener { listener.remove() }
    }

    private fun addComment(postId: String, input: EditText, button: Button) {
        val user = auth.currentUser ?: return
        val commentText = input.text.toString().trim()
        if (commentText.isBlank()) {
            input.error = "Write a comment"
            return
        }
        if (commentText.length > 500) {
            input.error = "Maximum 500 characters"
            return
        }

        button.isEnabled = false
        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { profile ->
                val username = profile.getString("username")
                    ?: displayName(user.displayName, user.email)
                saveComment(postId, user.uid, username, commentText, input, button)
            }
            .addOnFailureListener {
                saveComment(
                    postId, user.uid,
                    displayName(user.displayName, user.email),
                    commentText, input, button
                )
            }
    }

    private fun saveComment(
        postId: String,
        uid: String,
        username: String,
        commentText: String,
        input: EditText,
        button: Button
    ) {
        db.collection(POSTS_COLLECTION).document(postId).collection("comments")
            .add(mapOf(
                "uid" to uid,
                "username" to username,
                "text" to commentText,
                "createdAt" to FieldValue.serverTimestamp()
            ))
            .addOnSuccessListener { input.text.clear() }
            .addOnFailureListener { showError("Comment failed", it) }
            .addOnCompleteListener { button.isEnabled = true }
    }

    private fun sharePost(caption: String, hasImage: Boolean) {
        val text = buildList {
            if (caption.isNotBlank()) add(caption)
            if (hasImage) add("Photo attached to this post in Health Community.")
        }.joinToString("\n")
        if (text.isBlank()) return
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        startActivity(android.content.Intent.createChooser(intent, "Share community post"))
    }

    private fun loadPostImage(url: String, imageView: ImageView) {
        imageView.tag = url
        val request = Request.Builder().url(url).build()
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                // Keep the photo placeholder if the network request fails.
            }

            override fun onResponse(call: Call, response: Response) {
                val bitmap = response.use {
                    if (!it.isSuccessful) null
                    else it.body?.byteStream()?.use(BitmapFactory::decodeStream)
                }
                runOnUiThread {
                    if (bitmap != null && imageView.tag == url) {
                        imageView.setImageBitmap(bitmap)
                    }
                }
            }
        })
    }

    private fun simpleText(value: String) = TextView(this).apply {
        text = value
        textSize = 14f
        setTextColor(ink)
        setPadding(0, dp(16), 0, dp(16))
        gravity = Gravity.CENTER
    }

    private fun clearPostListeners() {
        postListeners.forEach { it.remove() }
        postListeners.clear()
    }

    private fun displayName(name: String?, email: String?): String =
        name?.takeIf { it.isNotBlank() }
            ?: email?.substringBefore("@")
            ?: "User"

    private fun showError(action: String, error: Exception) {
        Toast.makeText(
            this,
            "$action: ${error.localizedMessage ?: "Please try again."}",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun roundedBackground(fill: Int, stroke: Int, radiusDp: Int) =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun extractVideoUrl(text: String): String? =
        Regex("""https?://[^\s]+""", RegexOption.IGNORE_CASE)
            .findAll(text)
            .map { it.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}') }
            .firstOrNull { url ->
                val host = Uri.parse(url).host.orEmpty().lowercase(Locale.ROOT)
                val path = Uri.parse(url).path.orEmpty().lowercase(Locale.ROOT)
                host == "youtu.be" ||
                    host == "youtube.com" ||
                    host.endsWith(".youtube.com") ||
                    host == "fb.watch" ||
                    host == "facebook.com" ||
                    host.endsWith(".facebook.com") ||
                    listOf(".mp4", ".m3u8", ".webm").any(path::endsWith)
            }

    private fun openSharedVideo(url: String) {
        startActivity(android.content.Intent(this, EmbeddedVideoActivity::class.java).apply {
            putExtra(EmbeddedVideoActivity.EXTRA_VIDEO_URL, url)
        })
    }

    override fun onDestroy() {
        feedListener?.remove()
        clearPostListeners()
        ioExecutor.shutdown()
        super.onDestroy()
    }
}

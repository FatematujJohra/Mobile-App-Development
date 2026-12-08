package com.example.ai_baseddietandhealthmonitoring

import android.app.Activity
import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.content.pm.ActivityInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.util.Size
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors

class EmbeddedVideoActivity : AppCompatActivity() {

    private lateinit var root: FrameLayout
    private lateinit var videoScrollView: android.widget.ScrollView
    private lateinit var mainContent: LinearLayout
    private lateinit var videoContainer: FrameLayout
    private lateinit var customViewContainer: FrameLayout
    private lateinit var searchBar: LinearLayout
    private lateinit var videoView: PlayerView
    private lateinit var youtubeWebView: WebView
    private lateinit var topicEditText: EditText
    private lateinit var statusText: TextView
    private lateinit var controlsPanel: LinearLayout
    private lateinit var playPauseButton: ImageButton
    private lateinit var speakerButton: ImageButton
    private lateinit var fullscreenButton: ImageButton
    private lateinit var seekBar: SeekBar
    private lateinit var timeText: TextView
    private lateinit var sourceStatus: TextView
    private lateinit var phoneVideoHeading: TextView
    private lateinit var phoneVideoList: LinearLayout
    private lateinit var healthyTopicChips: LinearLayout
    private var player: ExoPlayer? = null
    private var playbackSpeed = 1f

    private val progressHandler = Handler(Looper.getMainLooper())
    private var isFullscreen = false
    private var previousOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var previousVolume = 0
    private var speakerEnabled = true
    private var isYoutubeMode = false
    private var videoContainerOriginalParams: ViewGroup.LayoutParams? = null
    private var mainContentOriginalParams: ViewGroup.LayoutParams? = null
    private var mainContentOriginalPadding = intArrayOf(0, 0, 0, 0)
    private var videoContainerOriginalPadding = intArrayOf(0, 0, 0, 0)
    private var fullscreenChildVisibility: List<Pair<View, Int>> = emptyList()
    private var changingSeekBarProgrammatically = false
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private val thumbnailExecutor = Executors.newSingleThreadExecutor()

    private val videoPermissionRequest = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (hasVideoPermission()) {
            showPhoneVideos()
        } else {
            val permanentlyDenied = results.keys.any { permission ->
                !shouldShowRequestPermissionRationale(permission)
            }
            if (permanentlyDenied) {
                showToast("Allow video access in Settings to show all videos from your gallery.")
            } else {
                showToast("Video access is needed to show your gallery videos.")
            }
            videoPicker.launch(arrayOf("video/*"))
        }
    }
    private val progressRunnable = object : Runnable {
        override fun run() {
            player?.let { activePlayer ->
                val duration = activePlayer.duration.coerceAtLeast(0L).toInt()
                val position = activePlayer.currentPosition.coerceAtLeast(0L).toInt()
                if (duration > 0) {
                    changingSeekBarProgrammatically = true
                    seekBar.max = duration
                    seekBar.progress = position
                    changingSeekBarProgrammatically = false
                    timeText.text = "${formatTime(position)} / ${formatTime(duration)}"
                }
            }
            progressHandler.postDelayed(this, PROGRESS_UPDATE_MS)
        }
    }

    private val videoPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Continue with the temporary URI permission granted by the picker.
            }
            playLocalVideo(uri)
        }
    }

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
            if (!spoken.isNullOrBlank()) topicEditText.setText(spoken)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_embedded_video)

        bindViews()
        setupVideo()
        setupButtons()
        setupBackHandling()

        sourceStatus.text = "Choose Gallery or YouTube"
        statusText.text = "Select a video from your gallery"
        intent.getStringExtra(EXTRA_VIDEO_URL)?.takeIf { it.isNotBlank() }?.let {
            openSharedVideo(it)
        }
        progressHandler.post(progressRunnable)
    }

    private fun bindViews() {
        root = findViewById(R.id.videoRoot)
        videoScrollView = findViewById(R.id.videoScrollView)
        mainContent = findViewById(R.id.mainContent)
        videoContainer = findViewById(R.id.videoContainer)
        customViewContainer = findViewById(R.id.customViewContainer)
        searchBar = findViewById(R.id.videoSearchBar)
        videoView = findViewById(R.id.localVideoView)
        youtubeWebView = findViewById(R.id.youtubeWebView)
        topicEditText = findViewById(R.id.healthyTopicEditText)
        statusText = findViewById(R.id.videoStatusText)
        controlsPanel = findViewById(R.id.videoControls)
        playPauseButton = findViewById(R.id.playPauseButton)
        speakerButton = findViewById(R.id.speakerButton)
        fullscreenButton = findViewById(R.id.fullscreenButton)
        seekBar = findViewById(R.id.videoSeekBar)
        timeText = findViewById(R.id.videoTimeText)
        sourceStatus = findViewById(R.id.sourceStatusText)
        phoneVideoHeading = findViewById(R.id.phoneVideoHeading)
        phoneVideoList = findViewById(R.id.phoneVideoList)
        healthyTopicChips = findViewById(R.id.healthyTopicChips)
        val appPurple = Color.rgb(98, 70, 199)
        searchBar.background = roundedBackground(appPurple, 28)
        findViewById<ImageButton>(R.id.topicMicButton).background =
            roundedBackground(appPurple, 28)
    }

    private fun setupVideo() {
        videoView.useController = false

        youtubeWebView.settings.javaScriptEnabled = true
        youtubeWebView.settings.domStorageEnabled = true
        youtubeWebView.settings.mediaPlaybackRequiresUserGesture = false
        CookieManager.getInstance().setAcceptThirdPartyCookies(youtubeWebView, true)
        youtubeWebView.webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) {
                    callback.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                previousOrientation = requestedOrientation
                mainContent.visibility = View.GONE
                customViewContainer.visibility = View.VISIBLE
                customViewContainer.addView(
                    view,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                enterImmersiveMode()
                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }

            override fun onHideCustomView() {
                customViewContainer.removeAllViews()
                customViewContainer.visibility = View.GONE
                customView = null
                customViewCallback = null
                requestedOrientation = previousOrientation
                exitImmersiveMode()
                if (!isFullscreen) mainContent.visibility = View.VISIBLE
            }
        }
        youtubeWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (isYoutubeMode) statusText.text = "Video page is ready"
            }
        }
        youtubeWebView.visibility = View.GONE
    }

    private fun setupButtons() {
        findViewById<Button>(R.id.smartphoneButton).setOnClickListener {
            if (isFullscreen) exitFullscreen()
            isYoutubeMode = false
            youtubeWebView.stopLoading()
            youtubeWebView.visibility = View.GONE
            videoView.visibility = View.VISIBLE
            controlsPanel.visibility = View.VISIBLE
            videoPicker.launch(arrayOf("video/*"))
        }
        findViewById<ImageButton>(R.id.youtubeButton).setOnClickListener {
            openYoutube()
        }
        setupHealthyTopicChips()
        findViewById<ImageButton>(R.id.searchTopicButton).setOnClickListener {
            searchYoutube()
        }
        findViewById<ImageButton>(R.id.topicMicButton).setOnClickListener {
            startSpeechRecognition()
        }
        topicEditText.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                searchYoutube()
                true
            } else {
                false
            }
        }
        fullscreenButton.setOnClickListener {
            if (isFullscreen) exitFullscreen() else enterFullscreen()
        }
        playPauseButton.setOnClickListener {
            val activePlayer = player ?: return@setOnClickListener
            if (activePlayer.isPlaying) {
                activePlayer.pause()
                playPauseButton.setImageResource(R.drawable.ic_play)
                playPauseButton.contentDescription = "Play"
                statusText.text = "Paused"
            } else if (activePlayer.mediaItemCount > 0) {
                activePlayer.play()
                playPauseButton.setImageResource(R.drawable.ic_pause)
                playPauseButton.contentDescription = "Pause"
                statusText.text = "Playing"
            }
        }
        speakerButton.setOnClickListener { toggleSpeaker() }
        findViewById<ImageButton>(R.id.captionsButton).setOnClickListener {
            showToast("Captions are available only if they are included in the video.")
        }
        findViewById<ImageButton>(R.id.settingsButton).setOnClickListener {
            showPlaybackSettings()
        }
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) = Unit

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit

            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                if (!changingSeekBarProgrammatically && !isYoutubeMode &&
                    (player?.mediaItemCount ?: 0) > 0
                ) {
                    player?.seekTo((seekBar?.progress ?: 0).toLong())
                }
            }
        })
    }

    private fun playLocalVideo(uri: Uri) {
        isYoutubeMode = false
        youtubeWebView.stopLoading()
        youtubeWebView.visibility = View.GONE
        videoView.visibility = View.VISIBLE
        controlsPanel.visibility = View.VISIBLE
        sourceStatus.text = "Playing video from gallery"
        statusText.text = "Loading video..."
        playPauseButton.setImageResource(R.drawable.ic_play)
        playPauseButton.contentDescription = "Play"
        fullscreenButton.setImageResource(R.drawable.ic_fullscreen)
        fullscreenButton.contentDescription = "Enter fullscreen"
        seekBar.progress = 0
        timeText.text = "0:00 / 0:00"
        controlsPanel.visibility = View.VISIBLE
        playbackSpeed = 1f
        player?.release()
        val newPlayer = ExoPlayer.Builder(this).build()
        player = newPlayer
        videoView.player = newPlayer
        newPlayer.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> statusText.text = "Loading video..."
                    Player.STATE_READY -> {
                        seekBar.max = newPlayer.duration.coerceAtLeast(0L).toInt()
                        statusText.text = "Video ready"
                    }
                    Player.STATE_ENDED -> {
                        playPauseButton.setImageResource(R.drawable.ic_play)
                        playPauseButton.contentDescription = "Play"
                        statusText.text = "Video finished"
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playPauseButton.setImageResource(
                    if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                )
                playPauseButton.contentDescription = if (isPlaying) "Pause" else "Play"
            }

            override fun onPlayerError(error: PlaybackException) {
                statusText.text = readableVideoError(error)
                showToast(statusText.text.toString())
            }
        })
        newPlayer.setMediaItem(MediaItem.fromUri(uri))
        newPlayer.prepare()
        newPlayer.playWhenReady = true
    }

    private fun setupHealthyTopicChips() {
        val topics = listOf(
            "Healthy recipes",
            "Balanced diet",
            "Weight loss meals",
            "Healthy breakfast"
        )
        healthyTopicChips.removeAllViews()

        topics.forEachIndexed { index, topic ->
            val chip = Button(this).apply {
                text = topic
                textSize = 12f
                setAllCaps(false)
                setTextColor(Color.WHITE)
                setPadding(dp(14), dp(6), dp(14), dp(6))
                background = roundedBackground(Color.rgb(98, 70, 199), 18)
                setOnClickListener {
                    topicEditText.setText(topic)
                    loadYoutubeSearch(topic)
                }
            }
            healthyTopicChips.addView(
                chip,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    dp(38)
                ).apply {
                    if (index > 0) setMargins(dp(8), 0, 0, 0)
                }
            )
        }
    }

    private fun searchYoutube() {
        val topic = topicEditText.text.toString().trim()
        if (topic.isEmpty()) {
            openYoutube()
        } else {
            loadYoutubeSearch(topic)
        }
    }

    private fun openSharedVideo(url: String) {
        val cleanUrl = url.trim()
        val uri = Uri.parse(cleanUrl)
        val host = uri.host.orEmpty().lowercase(Locale.ROOT)
        val isDirectVideo = cleanUrl.lowercase(Locale.ROOT).let {
            it.contains(".mp4") || it.contains(".m3u8") || it.contains(".webm")
        }

        if (isDirectVideo) {
            playLocalVideo(uri)
            return
        }

        val embedUrl = if (host == "youtu.be" || host == "youtube.com" ||
            host.endsWith(".youtube.com")
        ) {
            val videoId = when {
                host == "youtu.be" -> uri.pathSegments.firstOrNull()
                uri.pathSegments.firstOrNull() == "embed" ->
                    uri.pathSegments.getOrNull(1)
                else ->
                    uri.getQueryParameter("v")
            }
            if (!videoId.isNullOrBlank()) {
                "https://www.youtube.com/embed/${Uri.encode(videoId)}?autoplay=1&playsinline=1"
            } else if (host == "facebook.com" || host.endsWith(".facebook.com") || host == "fb.watch") {
                "https://www.facebook.com/plugins/video.php?href=${Uri.encode(cleanUrl)}&show_text=0&autoplay=true"
            } else {
                cleanUrl
            }
        } else {
            cleanUrl
        }

        isYoutubeMode = true
        player?.pause()
        videoView.visibility = View.GONE
        youtubeWebView.visibility = View.VISIBLE
        controlsPanel.visibility = View.GONE
        phoneVideoHeading.visibility = View.GONE
        phoneVideoList.visibility = View.GONE
        sourceStatus.text = "Shared video link"
        statusText.text = "Loading shared video..."
        youtubeWebView.loadUrl(embedUrl)
    }

    private fun openYoutube() {
        val topic = topicEditText.text.toString().trim()
        if (topic.isNotEmpty()) {
            loadYoutubeSearch(topic)
            return
        }
        loadYoutubeSearch("healthy food")
    }

    private fun loadYoutubeSearch(topic: String) {
        val encodedTopic = Uri.encode(topic)
        isYoutubeMode = true
        player?.pause()
        videoView.visibility = View.GONE
        youtubeWebView.visibility = View.VISIBLE
        controlsPanel.visibility = View.GONE
        phoneVideoHeading.visibility = View.GONE
        phoneVideoList.visibility = View.GONE
        sourceStatus.text = "YouTube results for: $topic"
        statusText.text = "Loading YouTube..."
        enterFullscreen(rotateLandscape = false)
        youtubeWebView.loadUrl("https://m.youtube.com/results?search_query=$encodedTopic")
    }

    private fun requestPhoneVideos() {
        if (isFullscreen) exitFullscreen()
        isYoutubeMode = false
        youtubeWebView.stopLoading()
        youtubeWebView.visibility = View.GONE
        videoView.visibility = View.VISIBLE
        controlsPanel.visibility = View.VISIBLE
        if (hasVideoPermission()) {
            showPhoneVideos()
            return
        }
        val permissions = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        videoPermissionRequest.launch(permissions)
    }

    private fun hasVideoPermission(): Boolean = when {
        Build.VERSION.SDK_INT >= 34 ->
            checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ==
                PackageManager.PERMISSION_GRANTED
        Build.VERSION.SDK_INT >= 33 ->
            checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        else ->
            checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
    }

    private fun showPhoneVideos() {
        phoneVideoList.removeAllViews()
        phoneVideoHeading.visibility = View.VISIBLE
        phoneVideoList.visibility = View.VISIBLE
        sourceStatus.text = "Choose a video from gallery"
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION
        )
        val cursor = try {
            contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )
        } catch (_: SecurityException) {
            showToast("Video access was denied. Allow it in Settings and try again.")
            return
        }
        if (cursor == null) {
            statusText.text = "Couldn't load videos from your gallery."
            return
        }
        cursor.use {
            val idColumn = it.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameColumn = it.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durationColumn = it.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            var currentRow: LinearLayout? = null
            var itemIndex = 0
            while (it.moveToNext()) {
                val id = it.getLong(idColumn)
                val name = it.getString(nameColumn) ?: "Video"
                val duration = it.getLong(durationColumn)
                    .coerceIn(0L, Int.MAX_VALUE.toLong())
                    .toInt()
                val uri = ContentUris.withAppendedId(collection, id)
                if (itemIndex % 2 == 0) {
                    currentRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    phoneVideoList.addView(
                        currentRow,
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                }
                val card = createVideoCard(uri, name, duration)
                currentRow?.addView(
                    card,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(8))
                    }
                )
                itemIndex++
            }
            if (itemIndex % 2 != 0) {
                currentRow?.addView(
                    View(this),
                    LinearLayout.LayoutParams(0, 1, 1f).apply {
                        setMargins(dp(4), dp(4), dp(4), dp(8))
                    }
                )
            }
        }
        statusText.text = if (phoneVideoList.childCount == 0) {
            "No videos found in your gallery."
        } else {
            "Tap a video below to play it."
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun createVideoCard(uri: Uri, name: String, duration: Int): View {
        val thumbnail = ImageView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(112)
            )
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.rgb(35, 32, 42))
            contentDescription = "Preview of $name"
        }
        val durationLabel = TextView(this).apply {
            text = formatTime(duration)
            textSize = 11f
            setTextColor(Color.WHITE)
            setPadding(dp(5), dp(2), dp(5), dp(2))
            background = roundedBackground(Color.rgb(190, 0, 0), 5)
        }
        val preview = FrameLayout(this).apply {
            addView(thumbnail)
            addView(
                durationLabel,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    android.view.Gravity.BOTTOM or android.view.Gravity.END
                ).apply {
                    setMargins(0, 0, dp(5), dp(5))
                }
            )
        }
        val title = TextView(this).apply {
            text = name
            textSize = 13f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(Color.rgb(48, 35, 92))
            setPadding(dp(8), dp(7), dp(8), dp(8))
        }
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = roundedBackground(Color.WHITE, 10, Color.rgb(224, 219, 237))
            clipToOutline = true
            isClickable = true
            isFocusable = true
            addView(
                preview,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(112)
                )
            )
            addView(
                title,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
            setOnClickListener { playLocalVideo(uri) }
        }
        thumbnailExecutor.execute {
            val bitmap = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentResolver.loadThumbnail(uri, Size(dp(320), dp(180)), null)
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(this, uri)
                        retriever.getFrameAtTime(
                            1_000_000,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )
                    } finally {
                        retriever.release()
                    }
                }
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                null
            }
            if (bitmap != null) {
                runOnUiThread {
                    if (!isFinishing && thumbnail.tag == uri) {
                        thumbnail.setImageBitmap(bitmap)
                    }
                }
            }
        }
        thumbnail.tag = uri
        return card
    }

    private fun startSpeechRecognition() {
        val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            .putExtra(
                android.speech.RecognizerIntent.EXTRA_LANGUAGE,
                Locale.getDefault().toLanguageTag()
            )
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say a healthy video topic")
        try {
            speechLauncher.launch(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            showToast("Speech recognition is not available on this device.")
        }
    }

    private fun toggleSpeaker() {
        if (speakerEnabled) {
            player?.volume = 0f
            speakerButton.setImageResource(R.drawable.ic_mute)
            speakerButton.contentDescription = "Unmute"
        } else {
            player?.volume = 1f
            speakerButton.setImageResource(R.drawable.ic_volume)
            speakerButton.contentDescription = "Mute"
        }
        speakerEnabled = !speakerEnabled
    }

    private fun setupBackHandling() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) {
                    youtubeWebView.webChromeClient?.onHideCustomView()
                } else if (isFullscreen) {
                    exitFullscreen()
                } else if (youtubeWebView.canGoBack()) {
                    youtubeWebView.goBack()
                } else {
                    finish()
                }
            }
        })
    }

    private fun enterFullscreen(rotateLandscape: Boolean = true) {
        if (isFullscreen || customView != null) return
        previousOrientation = requestedOrientation
        videoContainerOriginalParams = videoContainer.layoutParams
        mainContentOriginalParams = mainContent.layoutParams
        mainContentOriginalPadding = intArrayOf(
            mainContent.paddingLeft,
            mainContent.paddingTop,
            mainContent.paddingRight,
            mainContent.paddingBottom
        )
        videoContainerOriginalPadding = intArrayOf(
            videoContainer.paddingLeft,
            videoContainer.paddingTop,
            videoContainer.paddingRight,
            videoContainer.paddingBottom
        )
        fullscreenChildVisibility = (0 until mainContent.childCount).map { index ->
            val child = mainContent.getChildAt(index)
            child to child.visibility
        }
        fullscreenChildVisibility.forEach { (child, _) ->
            if (child !== videoContainer) child.visibility = View.GONE
        }

        mainContent.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        mainContent.setPadding(0, 0, 0, 0)
        videoContainer.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        videoContainer.setPadding(0, 0, 0, 0)
        videoScrollView.scrollTo(0, 0)
        fullscreenButton.setImageResource(R.drawable.ic_fullscreen_exit)
        fullscreenButton.contentDescription = "Exit fullscreen"
        isFullscreen = true
        root.setBackgroundColor(Color.BLACK)
        videoContainer.clipChildren = true
        videoContainer.clipToPadding = true
        enterImmersiveMode()
        if (rotateLandscape) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }

    private fun enterImmersiveMode() {
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            (View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
    }

    private fun exitFullscreen() {
        if (!isFullscreen) return
        videoContainerOriginalParams?.let { videoContainer.layoutParams = it }
        videoContainer.setPadding(
            videoContainerOriginalPadding[0],
            videoContainerOriginalPadding[1],
            videoContainerOriginalPadding[2],
            videoContainerOriginalPadding[3]
        )
        mainContentOriginalParams?.let { mainContent.layoutParams = it }
        mainContent.setPadding(
            mainContentOriginalPadding[0],
            mainContentOriginalPadding[1],
            mainContentOriginalPadding[2],
            mainContentOriginalPadding[3]
        )
        fullscreenChildVisibility.forEach { (child, visibility) ->
            child.visibility = visibility
        }
        fullscreenChildVisibility = emptyList()
        requestedOrientation = previousOrientation
        exitImmersiveMode()
        root.setBackgroundColor(Color.rgb(244, 241, 250))
        fullscreenButton.setImageResource(R.drawable.ic_fullscreen)
        fullscreenButton.contentDescription = "Enter fullscreen"
        isFullscreen = false
    }

    private fun exitImmersiveMode() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
    }

    private fun showPlaybackSettings() {
        val speeds = floatArrayOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
        val labels = speeds.map { speed ->
            val selected = speed == playbackSpeed
            "${if (selected) "✓ " else ""}${speed}x"
        }.toTypedArray()
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Playback speed")
            .setItems(labels) { _, which ->
                val speed = speeds[which]
                try {
                    player?.setPlaybackSpeed(speed) ?: return@setItems
                    playbackSpeed = speed
                } catch (_: IllegalArgumentException) {
                    showToast("Playback speed isn't available for this video.")
                }
            }
            .show()
    }

    private fun roundedBackground(color: Int, radiusDp: Int, strokeColor: Int? = null) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radiusDp * resources.displayMetrics.density
            if (strokeColor != null) {
                setStroke((resources.displayMetrics.density).toInt().coerceAtLeast(1), strokeColor)
            }
        }

    private fun formatTime(milliseconds: Int): String {
        val totalSeconds = (milliseconds / 1000).coerceAtLeast(0)
        return String.format(
            Locale.getDefault(),
            "%d:%02d",
            totalSeconds / 60,
            totalSeconds % 60
        )
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    private fun readableVideoError(error: PlaybackException): String {
        val details = error.cause?.localizedMessage
            ?: error.localizedMessage
            ?: error.errorCodeName
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                "This video's file format isn't supported. Try MP4 (H.264/AAC)."
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
                "This video's codec isn't supported by this phone. Try MP4 (H.264/AAC)."
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                "The selected video can't be accessed. Choose it again from your gallery."
            else -> "Couldn't play this video: $details"
        }
    }

    override fun onDestroy() {
        progressHandler.removeCallbacks(progressRunnable)
        thumbnailExecutor.shutdownNow()
        thumbnailExecutor.shutdownNow()
        videoView.player = null
        player?.release()
        player = null
        if (customView != null) {
            customViewContainer.removeAllViews()
            customView = null
            customViewCallback?.onCustomViewHidden()
            customViewCallback = null
        }
        if (isFullscreen) exitFullscreen()
        youtubeWebView.stopLoading()
        youtubeWebView.destroy()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_VIDEO_URL = "extra_video_url"
        private const val PROGRESS_UPDATE_MS = 500L
    }
}

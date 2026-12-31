package com.example.youtubeadguard.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.youtubeadguard.R
import com.example.youtubeadguard.data.AdGuardPreferences
import com.example.youtubeadguard.databinding.ActivityPlayerBinding
import com.example.youtubeadguard.player.PlaybackBridge
import com.example.youtubeadguard.player.YouTubeUrlParser
import com.example.youtubeadguard.service.BackgroundPlaybackService
import kotlinx.coroutines.launch

/**
 * Built-in YouTube web player supporting:
 * - Automatic Picture-in-Picture (PiP) when pressing Home (including Android 12+ gesture auto-enter)
 * - Continuous background & lock-screen audio playback via [BackgroundPlaybackService]
 * - Share-from-YouTube intent handling (`ACTION_SEND` / `ACTION_VIEW`)
 * - Basic in-player Skip Ad auto-click inside the WebView
 */
class PlayerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPlayerBinding
    private lateinit var prefs: AdGuardPreferences

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private var isPlaying = false
    private var currentTitle = "YouTube"
    private var currentUrl = YouTubeUrlParser.MOBILE_HOME_URL
    private var systemBarsTop = 0
    private var systemBarsBottom = 0
    private var systemBarsLeft = 0
    private var systemBarsRight = 0

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_PIP_TOGGLE_PLAY_PAUSE) {
                togglePlayPauseInWebView()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefs = AdGuardPreferences(this)
        currentTitle = getString(R.string.player_title)

        requestNotificationPermissionIfNeeded()
        applySystemBarInsets()
        syncSystemBarIcons()
        setupToolbar()
        setupWebView()
        setupBackNavigation()
        registerPipReceiver()
        observePlaybackCommands()

        val initialUrl = resolveIncomingUrl(intent) ?: YouTubeUrlParser.MOBILE_HOME_URL
        loadYouTubeUrl(initialUrl)
        updatePipParams()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        resolveIncomingUrl(intent)?.let { url ->
            loadYouTubeUrl(url)
        }
    }

    override fun onResume() {
        super.onResume()
        binding.playerWebView.keepPlayingInBackground = prefs.backgroundPlayEnabled
        binding.playerWebView.onResume()
        binding.playerWebView.resumeTimers()
        updatePipParams()
    }

    override fun onPause() {
        if (!prefs.backgroundPlayEnabled && !isInPictureInPictureMode) {
            binding.playerWebView.onPause()
        } else if (isPlaying || YouTubeUrlParser.isVideoPage(currentUrl)) {
            BackgroundPlaybackService.startOrUpdate(this, currentTitle, isPlaying)
        }
        super.onPause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (shouldAutoEnterPip()) {
            enterPipMode()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (isInPictureInPictureMode) {
            binding.playerTopBar.visibility = View.GONE
            binding.playerProgress.visibility = View.GONE
            binding.playerContent.setPadding(0, 0, 0, 0)
        } else {
            binding.playerTopBar.visibility = View.VISIBLE
            binding.playerContent.setPadding(
                systemBarsLeft,
                systemBarsTop,
                systemBarsRight,
                systemBarsBottom
            )
            updatePipParams()
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        hideCustomFullscreenView()
        BackgroundPlaybackService.stop(this)
        PlaybackBridge.reset()
        binding.playerWebView.apply {
            stopLoading()
            removeJavascriptInterface(JS_BRIDGE_NAME)
            destroy()
        }
        super.onDestroy()
    }

    private fun applySystemBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.playerRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            systemBarsLeft = bars.left
            systemBarsTop = bars.top
            systemBarsRight = bars.right
            systemBarsBottom = bars.bottom
            if (!isInPictureInPictureMode) {
                binding.playerContent.setPadding(
                    systemBarsLeft,
                    systemBarsTop,
                    systemBarsRight,
                    systemBarsBottom
                )
            }
            insets
        }
    }

    private fun syncSystemBarIcons() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
    }

    private fun setupToolbar() {
        binding.btnPlayerBack.setOnClickListener {
            if (binding.playerWebView.canGoBack()) {
                binding.playerWebView.goBack()
            } else {
                finish()
            }
        }

        binding.btnPlayerHome.setOnClickListener {
            loadYouTubeUrl(YouTubeUrlParser.MOBILE_HOME_URL)
        }

        binding.btnPlayerPip.setOnClickListener {
            if (prefs.pipEnabled) {
                enterPipMode()
            } else {
                Toast.makeText(this, R.string.toast_pip_disabled, Toast.LENGTH_SHORT).show()
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val webView = binding.playerWebView
        webView.keepPlayingInBackground = prefs.backgroundPlayEnabled

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }

        webView.addJavascriptInterface(PlayerJsBridge(), JS_BRIDGE_NAME)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                val host = uri.host?.lowercase().orEmpty()
                val scheme = uri.scheme?.lowercase().orEmpty()

                if (scheme == "http" || scheme == "https") {
                    if (isAllowedInPlayerHost(host)) {
                        return false
                    }
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                    return true
                }
                return true
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                currentUrl = url ?: currentUrl
                val title = view?.title?.removeSuffix(" - YouTube")?.trim()
                if (!title.isNullOrBlank()) {
                    currentTitle = title
                    binding.tvPlayerTitle.text = title
                }
                PlaybackBridge.updateMetadata(currentTitle, currentUrl)
                injectPlayerHelperJs()
                updatePipParams()
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                binding.playerProgress.visibility =
                    if (newProgress in 1..99 && !isInPictureInPictureMode) View.VISIBLE else View.GONE
                binding.playerProgress.progress = newProgress
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                val clean = title?.removeSuffix(" - YouTube")?.trim()
                if (!clean.isNullOrBlank()) {
                    currentTitle = clean
                    binding.tvPlayerTitle.text = clean
                    PlaybackBridge.updateMetadata(clean, currentUrl)
                    if (isPlaying) {
                        BackgroundPlaybackService.startOrUpdate(this@PlayerActivity, clean, true)
                    }
                }
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view == null) return
                if (customView != null) {
                    callback?.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                binding.playerContent.visibility = View.GONE
                binding.fullscreenContainer.apply {
                    removeAllViews()
                    addView(view)
                    visibility = View.VISIBLE
                }
            }

            override fun onHideCustomView() {
                hideCustomFullscreenView()
            }
        }
    }

    private fun hideCustomFullscreenView() {
        customView?.let {
            binding.fullscreenContainer.removeView(it)
            binding.fullscreenContainer.visibility = View.GONE
            binding.playerContent.visibility = View.VISIBLE
            customView = null
        }
        runCatching { customViewCallback?.onCustomViewHidden() }
        customViewCallback = null
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    customView != null -> hideCustomFullscreenView()
                    binding.playerWebView.canGoBack() -> binding.playerWebView.goBack()
                    else -> finish()
                }
            }
        })
    }

    private fun registerPipReceiver() {
        val filter = IntentFilter(ACTION_PIP_TOGGLE_PLAY_PAUSE)
        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun observePlaybackCommands() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                PlaybackBridge.commands.collect { command ->
                    when (command) {
                        PlaybackBridge.Command.PLAY -> setVideoPlayingInWebView(true)
                        PlaybackBridge.Command.PAUSE -> setVideoPlayingInWebView(false)
                        PlaybackBridge.Command.TOGGLE_PLAY_PAUSE -> togglePlayPauseInWebView()
                        PlaybackBridge.Command.STOP -> {
                            setVideoPlayingInWebView(false)
                            isPlaying = false
                            PlaybackBridge.updatePlayback(false)
                            updatePipParams()
                        }
                    }
                }
            }
        }
    }

    private fun injectPlayerHelperJs() {
        val backgroundEnabled = prefs.backgroundPlayEnabled
        val js = """
            (function() {
                if (window.__adGuardInjected) {
                    window.__adGuardBg = $backgroundEnabled;
                    return;
                }
                window.__adGuardInjected = true;
                window.__adGuardBg = $backgroundEnabled;

                try {
                    var origHidden = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden');
                    var origVisibility = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState');
                    Object.defineProperty(document, 'hidden', {
                        get: function() {
                            if (window.__adGuardBg) return false;
                            return origHidden && origHidden.get ? origHidden.get.call(document) : false;
                        },
                        configurable: true
                    });
                    Object.defineProperty(document, 'visibilityState', {
                        get: function() {
                            if (window.__adGuardBg) return 'visible';
                            return origVisibility && origVisibility.get ? origVisibility.get.call(document) : 'visible';
                        },
                        configurable: true
                    });
                } catch (e) {}

                document.addEventListener('visibilitychange', function(e) {
                    if (window.__adGuardBg) {
                        e.stopImmediatePropagation();
                    }
                }, true);

                var lastUrl = location.href;
                var lastPlaying = null;
                setInterval(function() {
                    if (location.href !== lastUrl) {
                        lastUrl = location.href;
                        try { window.$JS_BRIDGE_NAME.onUrlChanged(location.href, document.title || ''); } catch (e) {}
                    }

                    // Skip ad button helper inside the built-in WebView player
                    var skipSelectors = [
                        '.ytp-skip-ad-button',
                        '.ytp-ad-skip-button',
                        '.ytp-ad-skip-button-modern',
                        'button.ytp-skip-ad-button'
                    ];
                    for (var i = 0; i < skipSelectors.length; i++) {
                        var btn = document.querySelector(skipSelectors[i]);
                        if (btn && btn.offsetParent !== null) {
                            btn.click();
                            break;
                        }
                    }

                    var video = document.querySelector('video');
                    if (video) {
                        var playingNow = !video.paused && !video.ended;
                        if (playingNow !== lastPlaying) {
                            lastPlaying = playingNow;
                            try { window.$JS_BRIDGE_NAME.onPlaybackStateChanged(playingNow); } catch (e) {}
                        }
                    }
                }, 700);
            })();
        """.trimIndent()
        binding.playerWebView.evaluateJavascript(js, null)
    }

    private fun togglePlayPauseInWebView() {
        binding.playerWebView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(!v)return;if(v.paused){v.play();}else{v.pause();}})();",
            null
        )
    }

    private fun setVideoPlayingInWebView(play: Boolean) {
        val action = if (play) "v.play();" else "v.pause();"
        binding.playerWebView.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v){$action}})();",
            null
        )
    }

    private fun shouldAutoEnterPip(): Boolean {
        return prefs.pipEnabled &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE) &&
            (isPlaying || YouTubeUrlParser.isVideoPage(currentUrl))
    }

    private fun enterPipMode() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            Toast.makeText(this, R.string.toast_pip_unsupported, Toast.LENGTH_SHORT).show()
            return
        }
        val params = buildPipParams() ?: return
        runCatching { enterPictureInPictureMode(params) }
            .onFailure {
                Toast.makeText(this, R.string.toast_pip_unsupported, Toast.LENGTH_SHORT).show()
            }
    }

    private fun updatePipParams() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        val params = buildPipParams() ?: return
        runCatching { setPictureInPictureParams(params) }
    }

    private fun buildPipParams(): PictureInPictureParams? {
        val iconRes = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        val label = getString(if (isPlaying) R.string.player_pause else R.string.player_play)
        val pendingIntent = PendingIntent.getBroadcast(
            this,
            101,
            Intent(ACTION_PIP_TOGGLE_PLAY_PAUSE).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val action = RemoteAction(
            Icon.createWithResource(this, iconRes),
            label,
            label,
            pendingIntent
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(action))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(shouldAutoEnterPip())
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }

    private fun loadYouTubeUrl(url: String) {
        val safeUrl = YouTubeUrlParser.normalizeToMobileUrl(url) ?: YouTubeUrlParser.MOBILE_HOME_URL
        currentUrl = safeUrl
        PlaybackBridge.updateMetadata(currentTitle, safeUrl)
        binding.playerWebView.loadUrl(safeUrl)
    }

    private fun resolveIncomingUrl(intent: Intent?): String? {
        if (intent == null) return null
        intent.getStringExtra(EXTRA_START_URL)?.let { explicit ->
            YouTubeUrlParser.normalizeToMobileUrl(explicit)?.let { return it }
        }
        return when (intent.action) {
            Intent.ACTION_SEND -> YouTubeUrlParser.extractMobileYouTubeUrl(
                intent.getStringExtra(Intent.EXTRA_TEXT)
            )
            Intent.ACTION_VIEW -> YouTubeUrlParser.normalizeToMobileUrl(intent.dataString)
            else -> null
        }
    }

    private fun isAllowedInPlayerHost(host: String): Boolean {
        val allowedRoots = listOf(
            "youtube.com",
            "youtu.be",
            "googlevideo.com",
            "ytimg.com",
            "google.com",
            "gstatic.com",
            "googleapis.com"
        )
        return allowedRoots.any { root -> host == root || host.endsWith(".$root") }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    REQ_POST_NOTIFICATIONS
                )
            }
        }
    }

    /**
     * Kept via ProGuard so R8 preserves `@JavascriptInterface` callbacks in release builds.
     */
    inner class PlayerJsBridge {
        @JavascriptInterface
        fun onPlaybackStateChanged(playing: Boolean) {
            runOnUiThread {
                isPlaying = playing
                PlaybackBridge.updatePlayback(playing)
                updatePipParams()
                if (prefs.backgroundPlayEnabled) {
                    if (playing || YouTubeUrlParser.isVideoPage(currentUrl)) {
                        BackgroundPlaybackService.startOrUpdate(
                            this@PlayerActivity,
                            currentTitle,
                            playing
                        )
                    }
                }
            }
        }

        @JavascriptInterface
        fun onUrlChanged(url: String, title: String) {
            runOnUiThread {
                currentUrl = url
                val clean = title.removeSuffix(" - YouTube").trim()
                if (clean.isNotBlank()) {
                    currentTitle = clean
                    binding.tvPlayerTitle.text = clean
                }
                PlaybackBridge.updateMetadata(currentTitle, currentUrl)
                updatePipParams()
            }
        }
    }

    companion object {
        const val EXTRA_START_URL = "extra_start_url"
        private const val JS_BRIDGE_NAME = "AdGuardPlayer"
        private const val ACTION_PIP_TOGGLE_PLAY_PAUSE =
            "com.example.youtubeadguard.action.PIP_TOGGLE_PLAY_PAUSE"
        private const val REQ_POST_NOTIFICATIONS = 2001
    }
}

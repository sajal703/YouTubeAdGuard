# Keep components referenced by AndroidManifest.xml
-keep class com.example.youtubeadguard.AdGuardApplication { *; }
-keep class com.example.youtubeadguard.ui.MainActivity { *; }
-keep class com.example.youtubeadguard.ui.PlayerActivity { *; }
-keep class com.example.youtubeadguard.player.BackgroundWebView { *; }
-keep class com.example.youtubeadguard.service.BackgroundPlaybackService { *; }

# Keep @JavascriptInterface callbacks used by the built-in PiP/background WebView player
-keepclassmembers class com.example.youtubeadguard.ui.PlayerActivity$PlayerJsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface

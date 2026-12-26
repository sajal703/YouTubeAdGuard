# YouTube AdGuard (Android)

An offline, Kotlin-based Android utility that **activates only when the official YouTube app (`com.google.android.youtube`) is open** and sleeps completely otherwise.

> **How it works:** Android does not support browser extensions inside the native YouTube app, and YouTube serves video ads from its video domains. YouTube AdGuard works within Android's Accessibility framework to **auto-click "Skip Ad"**, **auto-mute unskippable ads**, **dismiss confirmed ad overlays**, and optionally **swipe past Sponsored Shorts**—with **no root**, **no tracking**, and **zero `INTERNET` permission**.

---

## Features

- **Strictly YouTube-Only Scoping**
  - Configured with `android:packageNames="com.google.android.youtube"` so Android never delivers events from any other app (zero background polling when YouTube is closed).
  - Double-checked in `YouTubeAdGuardService.onAccessibilityEvent`.
- **Multi-Language Auto-Skip**
  - Detects YouTube Skip button resource IDs and anchored button labels across **English, Hindi, Spanish, Portuguese, Italian, French, German, Indonesian, Russian, Arabic, Japanese, and Korean** while ignoring countdown labels (e.g., `"Skip in 5"`).
  - Falls back to a tap gesture when YouTube swallows standard button clicks.
- **Safe Auto-Mute for Unskippable Ads**
  - Mutes `STREAM_MUSIC` during ads and restores audio after an 850 ms debounce once the ad ends.
  - Respects manual user mute/unmute and stops the 1-second watchdog immediately if you raise the volume manually, leave YouTube, pause protection, or turn off the screen.
- **Optional Sponsored Shorts Auto-Skip (Beta)**
  - Off by default. When enabled, swipes past confirmed `Sponsored` cards inside the YouTube Shorts player container.
- **Conservative Ad Overlay Dismissal**
  - Closes only explicit ad-dismiss IDs or contextual close buttons inside a confirmed ad overlay.
- **Smart Pause Timer & Quick Settings Tile**
  - Pause protection for **15 minutes** or **1 hour** from the dashboard, or toggle instantly from Android's Quick Settings shade.
- **Today vs. All-Time Stats & Local Diagnostics**
  - Tracks *Ads Skipped*, *Ads Muted*, and actual *Time Muted* split between **Today** and **All-Time**.
  - Opt-in **Local Diagnostics Log** records the last 25 matched view IDs on-device (no video titles or personal data) to help maintain detection rules when YouTube updates its UI.
- **Modern Android 15 UI**
  - Material 3 with **Material You dynamic colors** (Android 12+), full Light/Dark themes, and **edge-to-edge system bar insets** for Android 15 (`targetSdk = 35`).
  - **Guided Quick Setup Checklist** with one-tap Accessibility, App Info (for Android 13+), and Battery Optimization shortcuts.
  - **100% Offline Update Check:** Opens GitHub Releases in your browser—zero `INTERNET` permission required.
- **Memory-Safe Node Recycling**
  - Safely recycles traversed `AccessibilityNodeInfo` instances on Android 8–12 (API 26–32).

---

## Simple Install Guide (For Users)

1. Go to **[Releases](https://github.com/sajal703/YouTubeAdGuard/releases/latest)** and download the latest **`YouTubeAdGuard-vX.Y.Z-release.apk`**.
   - *(If upgrading from an older **debug** APK, uninstall the debug app once first because signing keys differ. Future release APKs update right in place.)*
2. Tap the downloaded `.apk` to install it on any **Android 8.0+ (API 26+)** device.
3. Open **YouTube AdGuard** and follow the on-screen **Quick Setup Checklist** to enable **YouTube AdGuard (YouTube Only)**.
   - *Tip for Android 13+ users:* Android applies a built-in OS confirmation step to sideloaded apps that use Accessibility (no app can bypass this from code). If the toggle is greyed out, tap the **Open App Info** button inside our checklist → tap the top-right **⋮** menu → enable access for this app, then return to Accessibility and turn it on.
   - *Tip for Samsung, Xiaomi, OnePlus & Vivo:* Tap **Battery Settings** in the checklist and set YouTube AdGuard to **Unrestricted** so the OS does not stop it in the background.
   - *Alternative install without browser sideload prompts:* Install via ADB (`adb install YouTubeAdGuard-v1.1.0-release.apk`) or a session-based updater like Obtainium.
4. Open **YouTube** — YouTube AdGuard wakes up automatically and sleeps the instant you leave.

---

## Project Structure

```text
YouTubeAdGuard/
├── .github/workflows/
│   ├── build-apk.yml                              # CI: unit tests + lint + debug APK
│   └── release.yml                                # Release: signed APK + SHA-256 + GitHub Release
├── app/
│   ├── build.gradle.kts                           # App ID, SDK 35, R8, dynamic release signing
│   ├── proguard-rules.pro                         # Keep rules for Application/Activity/Services
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/youtubeadguard/
│       │   │   ├── AdGuardApplication.kt          # Material You dynamic colors
│       │   │   ├── data/
│       │   │   │   ├── AdGuardPreferences.kt      # Pause timer, Today/All-Time stats & settings
│       │   │   │   ├── DiagnosticsLog.kt          # Opt-in local ring buffer (last 25 events)
│       │   │   │   └── ServiceState.kt            # Live StateFlow status for dashboard
│       │   │   ├── logic/
│       │   │   │   └── AdDetector.kt              # Multi-language & Shorts detection rules
│       │   │   ├── service/
│       │   │   │   ├── AdGuardTileService.kt      # Quick Settings tile (supports pause timer)
│       │   │   │   ├── MediaMuter.kt              # Safe mute/restore + manual unmute sync
│       │   │   │   └── YouTubeAdGuardService.kt   # YouTube-only AccessibilityService
│       │   │   └── ui/
│       │   │       └── MainActivity.kt            # Edge-to-edge Material 3 dashboard
│       │   └── res/
│       │       ├── drawable/                      # Shield icon, badges, launcher foreground
│       │       ├── layout/activity_main.xml       # Dashboard + setup checklist + stats UI
│       │       ├── mipmap-anydpi-v26/             # Adaptive launcher icons
│       │       ├── values/ & values-night/        # Light/Dark Material 3 themes & strings
│       │       └── xml/accessibility_service_config.xml
│       └── test/
│           └── java/com/example/youtubeadguard/logic/
│               └── AdDetectorTest.kt              # JUnit tests (multi-lang, Shorts, guards)
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/gradle-wrapper.properties
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```

---

## GitHub Actions: Build & Publish `v1.1.0` (Zero Local Installs)

### First-Time Release Signing Setup
If you haven't set up signing secrets yet:

1. In **Google Cloud Shell** (`https://shell.cloud.google.com/`) or **GitHub Codespaces**, generate a keystore once:
   ```bash
   keytool -genkeypair -v -keystore release.jks -alias youtubeadguard -keyalg RSA -keysize 2048 -validity 10000
   base64 -w 0 release.jks
   ```
   *(Keep `release.jks` and the base64 output strictly private — never commit them or share them publicly. If a keystore was ever exposed, generate a fresh one before public distribution.)*
2. Add these 4 secrets under **Settings → Secrets and variables → Actions → New repository secret**:
   - `KEYSTORE_BASE64` — single-line base64 string of `release.jks`
   - `KEYSTORE_PASSWORD` — keystore password
   - `KEY_ALIAS` — `youtubeadguard`
   - `KEY_PASSWORD` — key password

### Updating Your Existing GitHub Repo to `v1.1.0`
Upload/replace these files from `d:\Project\YouTubeAdGuard` into your GitHub repo:

**New files (use `Add file → Create new file` or upload):**
- `app/src/main/java/com/example/youtubeadguard/AdGuardApplication.kt`
- `app/src/main/java/com/example/youtubeadguard/data/DiagnosticsLog.kt`

**Updated files (replace contents on GitHub):**
- `app/build.gradle.kts`
- `app/proguard-rules.pro`
- `app/src/main/AndroidManifest.xml`
- `app/src/main/java/com/example/youtubeadguard/data/AdGuardPreferences.kt`
- `app/src/main/java/com/example/youtubeadguard/logic/AdDetector.kt`
- `app/src/main/java/com/example/youtubeadguard/service/MediaMuter.kt`
- `app/src/main/java/com/example/youtubeadguard/service/YouTubeAdGuardService.kt`
- `app/src/main/java/com/example/youtubeadguard/service/AdGuardTileService.kt`
- `app/src/main/java/com/example/youtubeadguard/ui/MainActivity.kt`
- `app/src/main/res/layout/activity_main.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values/themes.xml`
- `app/src/main/res/values-night/themes.xml`
- `app/src/test/java/com/example/youtubeadguard/logic/AdDetectorTest.kt`
- `.github/workflows/build-apk.yml`
- `.github/workflows/release.yml`
- `README.md`

**Trigger the `v1.1.0` Release:**
1. Go to **Actions → Release Signed APK → Run workflow**.
2. Keep tag **`v1.1.0`** and click **Run workflow**.
3. Wait ~3–5 minutes — GitHub runs unit tests, runs Android Lint, builds the R8-minified signed APK, verifies the signature with `apksigner`, generates a `.sha256` checksum, and publishes **`YouTubeAdGuard-v1.1.0-release.apk`** on your **Releases** page.

---

## Building Locally in Android Studio

1. Open `d:\Project\YouTubeAdGuard` in **Android Studio** (Ladybug or newer) with JDK 17+ and Android SDK Platform 35.
2. Run unit tests anytime with `gradle testDebugUnitTest`.
3. Build a debug APK via `Build → Build Bundle(s) / APK(s) → Build APK(s)`.

## Privacy & Permissions

- **Zero `INTERNET` permission** — the app cannot send data anywhere.
- **Scoped strictly to `com.google.android.youtube`** — Android blocks events from every other app.
- **Diagnostics Log is opt-in and local-only** — stores only timestamps, action tags, and resource IDs (never video titles, comments, or account info).

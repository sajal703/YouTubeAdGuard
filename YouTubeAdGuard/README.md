# YouTube AdGuard (Android Companion Utility)

An offline, Kotlin-based Android Accessibility utility that **automatically activates only when the official YouTube app (`com.google.android.youtube`) is open** and sleeps completely otherwise.

> **Important Note:** Android does not allow extensions inside the official native YouTube app, and YouTube serves video ads from the same servers as regular videos. This app works cleanly within Android's Accessibility framework to **auto-click "Skip Ad"**, **auto-mute unskippable ads**, and **dismiss confirmed ad promo overlays**—it does not modify YouTube's APK, bypass DRM, or block feed banners before load.

## Key Features

- **Strictly YouTube-Only Scoping**
  - Configured with `android:packageNames="com.google.android.youtube"` in `accessibility_service_config.xml`, so Android never sends accessibility events from any other app (zero background polling, zero visibility into other apps).
  - Double-checked inside `YouTubeAdGuardService.onAccessibilityEvent`.
- **Auto-Skip Ads**
  - Watches for YouTube's Skip button resource IDs and anchored button labels (`"Skip"`, `"Skip ad"`, `"Skip video"`) while ignoring countdown states (`"Skip in 5"`).
  - Walks up parent containers to find the clickable view and falls back to a tap gesture if YouTube ignores standard `ACTION_CLICK`.
- **Auto-Mute Unskippable Ads (Safe Restore)**
  - Mutes `STREAM_MUSIC` while an ad is playing and restores it after an 850 ms debounce once the ad ends.
  - Respects manual user mute/unmute (won't unmute if you already had your phone muted, and won't fight you if you raise volume during an ad).
  - Runs a lightweight 1-second watchdog **only while holding audio muted** so volume is immediately restored if you press Home or switch apps mid-ad. Also restores audio on screen-off, service unbind, or process reconnect.
- **Conservative Ad Overlay Dismissal**
  - Only clicks dedicated ad-dismiss IDs, or a contextual close button when an ad indicator is confirmed visible on screen.
- **Quick Settings Tile & Companion Dashboard**
  - Live status indicator (`Setup Required`, `Standby — Waiting for YouTube`, `Active on YouTube`, `Ad Detected`).
  - Counters for ads skipped, ads muted, and actual seconds muted.
  - Toggle protection on/off from the app or the Android Quick Settings shade.
- **100% Offline & Private**
  - No `INTERNET` permission, no analytics, no root required.

## Project Structure

```text
YouTubeAdGuard/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/youtubeadguard/
│       │   │   ├── data/
│       │   │   │   ├── AdGuardPreferences.kt      # On-device SharedPreferences & stats
│       │   │   │   └── ServiceState.kt            # Live StateFlow status for dashboard
│       │   │   ├── logic/
│       │   │   │   └── AdDetector.kt              # Pure Kotlin ad/skip detection rules
│       │   │   ├── service/
│       │   │   │   ├── AdGuardTileService.kt      # Quick Settings toggle tile
│       │   │   │   ├── MediaMuter.kt              # Safe AudioManager mute/restore helper
│       │   │   │   └── YouTubeAdGuardService.kt   # YouTube-only AccessibilityService
│       │   │   └── ui/
│       │   │       └── MainActivity.kt            # Material 3 dashboard UI
│       │   └── res/
│       │       ├── drawable/                      # Shield icon, badges, launcher foreground
│       │       ├── layout/activity_main.xml       # Dashboard layout
│       │       ├── mipmap-anydpi-v26/             # Adaptive launcher icons
│       │       ├── values/ & values-night/        # Light/Dark Material 3 themes & strings
│       │       └── xml/accessibility_service_config.xml
│       └── test/
│           └── java/com/example/youtubeadguard/logic/
│               └── AdDetectorTest.kt              # JUnit unit tests for detection rules
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/gradle-wrapper.properties
├── build.gradle.kts
├── gradle.properties
└── settings.gradle.kts
```

## Build & Install Instructions

### Option 1: Zero Local Installs (Cloud Build via GitHub Actions)

You do **not** need to install Android Studio, Java, or the Android SDK on your PC:

1. Create a free GitHub repository and upload/push the contents of `d:\Project\YouTubeAdGuard` (including the hidden `.github/workflows/build-apk.yml` folder).
2. Go to the repository's **Actions** tab and open the **Build Android APK** workflow run (it starts automatically on push, or click **Run workflow**).
3. Once it finishes (~2–3 minutes), download **`YouTubeAdGuard-debug-apk`** under **Artifacts** and unzip it to get **`app-debug.apk`**.
4. Transfer `app-debug.apk` to your Android phone, install it, and follow step 4 below to enable the Accessibility Service.

### Option 2: Build Locally in Android Studio

1. **Install Android Studio** (Ladybug or newer) with Android SDK Platform 35 (API 35) and JDK 17+.
2. Open the folder `d:\Project\YouTubeAdGuard` in Android Studio.
   - Android Studio will sync Gradle (`8.10.2`), download dependencies, and let you run or build the APK.
   - *(Note: `gradle-wrapper.jar` is not committed in this environment because there is no offline Gradle installation; Android Studio downloads Gradle automatically, or run `gradle wrapper` once Gradle is installed.)*
3. **Run on your phone or emulator**:
   - Connect an Android 8.0+ (API 26+) device with USB Debugging enabled and press **Run**.
   - Or build a debug APK via `Build → Build Bundle(s) / APK(s) → Build APK(s)`.
4. **Enable the Accessibility Service on Android**:
   - Open **YouTube AdGuard** → tap **Enable Accessibility Service**.
   - Select **YouTube AdGuard (YouTube Only)** and toggle it **On**.
   - *(Android 13/14/15 sideloaded APK note: if the toggle is greyed out with "Restricted setting", open **Settings → Apps → YouTube AdGuard → ⋮ (top right) → Allow restricted settings**, then return to Accessibility Settings and enable it.)*
5. **Run Unit Tests**:
   - Right-click `AdDetectorTest.kt` in Android Studio → **Run 'AdDetectorTest'**, or run:
     ```bash
     gradle testDebugUnitTest
     ```

## Maintenance Note

YouTube periodically updates its internal Android view resource IDs. If a future YouTube update changes the Skip button ID or label, update the lists in `AdDetector.kt` (`SKIP_BUTTON_VIEW_IDS`, `AD_INDICATOR_VIEW_IDS`, `SKIP_TEXT_PATTERNS`, and `AD_LABEL_PATTERNS`) and add matching cases to `AdDetectorTest.kt`.

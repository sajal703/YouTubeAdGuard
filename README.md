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
├── .github/workflows/
│   ├── build-apk.yml                              # CI build: unit tests + debug APK
│   └── release.yml                                # Release build: signed APK + GitHub Release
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

## Build & Release Instructions

### Option 1: Release-Signed APK + GitHub Releases (Recommended, Zero Local Installs)

The workflow `.github/workflows/release.yml` compiles a **release-signed, R8-shrunk APK**, verifies its signature with `apksigner`, generates a `.sha256` checksum, and publishes it to **GitHub Releases**.

#### Step 1: Generate a signing keystore once (no local install needed)
Open **GitHub Codespaces** (from your repo: **Code → Codespaces → Create codespace on main**) or any terminal with Java `keytool` and run:

```bash
keytool -genkeypair -v \
  -keystore release.jks \
  -alias youtubeadguard \
  -keyalg RSA -keysize 2048 -validity 10000

base64 -w 0 release.jks
```

*(Save your keystore password, key password, and the base64 output somewhere safe. **Never** commit `release.jks` into the repo — keep it private!)*

#### Step 2: Add 4 GitHub Actions secrets
In your GitHub repo go to **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret Name | Value |
| --- | --- |
| `KEYSTORE_BASE64` | Single-line base64 output from `base64 -w 0 release.jks` |
| `KEYSTORE_PASSWORD` | The keystore password you chose |
| `KEY_ALIAS` | `youtubeadguard` (or whichever alias you used) |
| `KEY_PASSWORD` | The key password you chose |

#### Step 3: Publish a release
- Go to **Actions → Release Signed APK → Run workflow**, enter tag **`v1.0.0`**, and click **Run workflow** (or push a git tag starting with `v`, e.g., `v1.0.0`).
- After ~3–5 minutes, open your repo's **Releases** page to download **`YouTubeAdGuard-v1.0.0-release.apk`** and its `.sha256` checksum!
- *(Tip: Future updates signed with the same keystore install smoothly right over older versions.)*

### Option 2: Debug APK via GitHub Actions (CI)

Every push to `main` runs `.github/workflows/build-apk.yml`, which executes `testDebugUnitTest` and uploads a debug APK artifact (`YouTubeAdGuard-debug-apk`) under **Actions**.

### Option 3: Build Locally in Android Studio

1. Install **Android Studio** (Ladybug or newer) with Android SDK Platform 35 (API 35) and JDK 17+.
2. Open `d:\Project\YouTubeAdGuard` in Android Studio to sync Gradle (`8.10.2`), run tests, or build an APK.
3. Run unit tests anytime with `gradle testDebugUnitTest`.

### Installing & Enabling on Android

1. If switching from a **debug** APK to a **release-signed** APK, uninstall the debug build first (signing keys differ).
2. Install the APK on an Android 8.0+ (API 26+) device.
   - If Google Play Protect warns about a sideloaded Accessibility app, choose **More details → Install anyway** (or temporarily pause Play Protect scan during install and turn it back ON afterward), or install via `adb install YouTubeAdGuard-v1.0.0-release.apk`.
3. Open **YouTube AdGuard** → tap **Enable Accessibility Service** → enable **YouTube AdGuard (YouTube Only)**.
   - *(Android 13–15 sideloaded APK note: if the toggle is greyed out with "Restricted setting", open **Settings → Apps → YouTube AdGuard → ⋮ (top right) → Allow restricted settings**, then return to Accessibility Settings and enable it.)*

## Maintenance Note

YouTube periodically updates its internal Android view resource IDs. If a future YouTube update changes the Skip button ID or label, update the lists in `AdDetector.kt` (`SKIP_BUTTON_VIEW_IDS`, `AD_INDICATOR_VIEW_IDS`, `SKIP_TEXT_PATTERNS`, and `AD_LABEL_PATTERNS`) and add matching cases to `AdDetectorTest.kt`.

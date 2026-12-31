# YouTube AdGuard

An Android utility available in **two signed editions** built from the same codebase:

| Edition | APK | PiP & Lock-Screen Play | In-Player Skip | Official YouTube App Auto-Skip/Mute | Uses `AccessibilityService` |
| --- | --- | :---: | :---: | :---: | :---: |
| **Player-Only** *(easiest install)* | `YouTubeAdGuard-PlayerOnly-vX.Y.Z-release.apk` | Yes | Yes | No | **No** |
| **Full** | `YouTubeAdGuard-Full-vX.Y.Z-release.apk` | Yes | Yes | Yes | Yes (`com.google.android.youtube` only) |

---

## Download & Install

1. Go to **[Releases](https://github.com/sajal703/YouTubeAdGuard/releases/latest)** and pick your edition:
   - **Want the simplest direct APK install?** Download **`YouTubeAdGuard-PlayerOnly-vX.Y.Z-release.apk`** — it has **no `BIND_ACCESSIBILITY_SERVICE`**, so it avoids Android's sideloaded Accessibility Play Protect block.
   - **Want auto-skip/auto-mute inside the official YouTube app too?** Download **`YouTubeAdGuard-Full-vX.Y.Z-release.apk`**.
   - *(Optional: verify integrity using the matching `.sha256` file.)*
   - *(If upgrading from an older debug build, uninstall it once first. Future release builds update directly in place.)*
2. Tap the APK to install on any **Android 8.0+ (API 26+)** device.
3. Open the app:
   - **PiP & Lock-Screen Playback (both editions):** Tap **Open PiP & Background Player**, or tap **Share → YouTube AdGuard** on any video in the official YouTube app.
   - **Official YouTube App Companion (Full edition only):** Follow the on-screen **Quick Setup Checklist** to enable **YouTube AdGuard (YouTube Only)**.
     - On Samsung, Xiaomi, OnePlus, or Vivo devices, tap **Battery Settings** and choose **Unrestricted** so the OS keeps background playback/services active.

---

## Features

### Built-In Player (Both Editions)
- **Auto Picture-in-Picture on Home:** Automatically shrinks videos into a floating PiP window with a Play/Pause button when going to the Home screen (supports Android 12+ gesture auto-enter).
- **Background & Lock-Screen Playback:** Keeps audio playing when switching apps or locking your phone, backed by a foreground media service with notification controls (Play / Pause / Stop).
- **Share from YouTube:** Works directly with **Share → YouTube AdGuard** and `youtube.com` / `youtu.be` links.
- **In-Player Ad Skip Helper:** Automatically clicks Skip buttons inside the built-in player.

### Official YouTube App Companion (Full Edition Only)
- **Strictly YouTube-Only:** Scoped via `android:packageNames="com.google.android.youtube"` so Android never sends events from any other app.
- **Multi-Language Auto-Skip:** Supports 12 languages (English, Hindi, Spanish, Portuguese, Italian, French, German, Indonesian, Russian, Arabic, Japanese, Korean) while ignoring countdowns (`"Skip in 5"`), with a tap-gesture fallback.
- **Safe Auto-Mute:** Mutes media audio during unskippable ads and restores it automatically after the ad ends. Stops immediately if you unmute manually, leave YouTube, pause protection, or lock your screen.
- **Sponsored Shorts Auto-Skip (Beta, Optional):** Off by default. Swipes past confirmed `Sponsored` cards inside YouTube Shorts.
- **Conservative Overlay Dismissal:** Closes only explicit ad-dismiss controls or contextual close buttons inside confirmed ad overlays.
- **Pause Timer & Quick Settings Tile:** Pause for **15 minutes** or **1 hour**, or toggle from the Quick Settings shade.
- **Today & All-Time Stats + Opt-In Local Diagnostics Log:** Daily/total counters and a local ring buffer of the last 25 matched view IDs (never video titles or personal data).

### Design
- Material 3 with Material You dynamic colors (Android 12+), Light/Dark themes, and Android 15 edge-to-edge support.

---

## Privacy & Permissions

- **`INTERNET`:** Used solely by the built-in `m.youtube.com` PiP & background player. Zero tracking or analytics.
- **`FOREGROUND_SERVICE_MEDIA_PLAYBACK` / `WAKE_LOCK` / `POST_NOTIFICATIONS`:** Used solely to keep audio playing when the screen is locked and show Play/Pause/Stop controls.
- **`BIND_ACCESSIBILITY_SERVICE` (Full edition only):** Strictly scoped to `com.google.android.youtube`. Completely absent from the Player-Only APK (verified automatically during release CI).

---

## Limitations

- **Google Play Protect & Accessibility:** Play Protect runs on Android before installation and cannot be disabled by app code. Sideloaded APKs declaring `BIND_ACCESSIBILITY_SERVICE` may be blocked by Play Protect when installed via a browser or file manager — use the **Player-Only** edition for a direct tap-to-install experience, or install the **Full** edition via `adb install`.
- **Native YouTube app vs. Built-In Player:** Going Home directly inside the separate official YouTube app follows YouTube's own controls. Use the **Built-In Player** (or **Share → YouTube AdGuard**) for automatic PiP and lock-screen background playback.
- **DRM content:** Paid or DRM-protected videos may not play inside an embedded WebView.

---

## Building from Source

### Android Studio
Open the repository in **Android Studio** (Ladybug or newer) with JDK 17+ and Android SDK Platform 35, select either the `full` or `player` build variant, and run:

```bash
gradle testFullDebugUnitTest testPlayerDebugUnitTest
gradle assembleFullDebug assemblePlayerDebug
```

### Signed Release (GitHub Actions)
Push a `v*` tag (or trigger **Actions → Release Signed APKs → Run workflow**) with these repository secrets configured under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

The workflow runs unit tests and Lint for both flavors, builds R8-minified signed APKs, verifies both signatures with `apksigner`, checks that `PlayerOnly` has no `BIND_ACCESSIBILITY_SERVICE` declaration via `aapt2`, generates `.sha256` checksums, and publishes everything to **GitHub Releases**.

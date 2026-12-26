# YouTube AdGuard

An offline, lightweight Android utility that **activates only when the official YouTube app (`com.google.android.youtube`) is open** and sleeps completely otherwise.

It works within Android's Accessibility framework to **auto-click "Skip Ad"**, **auto-mute unskippable ads**, **dismiss confirmed ad overlays**, and optionally **swipe past Sponsored Shorts**—with **no root**, **no tracking**, and **zero `INTERNET` permission**.

---

## Download & Install

1. Go to **[Releases](https://github.com/sajal703/YouTubeAdGuard/releases/latest)** and download the latest **`YouTubeAdGuard-vX.Y.Z-release.apk`**.
   - *(Optional: verify integrity using the matching `.sha256` file.)*
   - *(If upgrading from an older debug APK, uninstall it once first. Future release builds update directly in place.)*
2. Tap the APK to install on any **Android 8.0+ (API 26+)** device.
3. Open **YouTube AdGuard** and follow the on-screen **Quick Setup Checklist** to enable **YouTube AdGuard (YouTube Only)**.
   - On Android 13+, if the Accessibility toggle is greyed out, tap **Open App Info** inside the checklist, open the top-right **⋮** menu, allow access for the app, and then turn the toggle on.
   - On Samsung, Xiaomi, OnePlus, or Vivo devices, tap **Battery Settings** and choose **Unrestricted** so the OS keeps the service active.
4. Open **YouTube** — protection starts automatically only while YouTube is open.

---

## Features

- **Strictly YouTube-Only:** Scoped via `android:packageNames="com.google.android.youtube"` so Android never sends events from any other app (zero background polling when YouTube is closed).
- **Multi-Language Auto-Skip:** Matches YouTube Skip button IDs and labels across 12 languages (English, Hindi, Spanish, Portuguese, Italian, French, German, Indonesian, Russian, Arabic, Japanese, Korean) while ignoring countdowns (`"Skip in 5"`), with a tap-gesture fallback.
- **Safe Auto-Mute:** Mutes media audio during unskippable ads and restores it automatically after the ad ends. Stops immediately if you unmute manually, leave YouTube, pause protection, or lock your screen.
- **Sponsored Shorts Auto-Skip (Beta, Optional):** Off by default. When enabled, swipes past confirmed `Sponsored` cards inside YouTube Shorts.
- **Conservative Overlay Dismissal:** Closes only explicit ad-dismiss controls or contextual close buttons inside confirmed ad overlays.
- **Pause Timer & Quick Settings Tile:** Pause for **15 minutes** or **1 hour** from the dashboard, or toggle protection straight from the Quick Settings shade.
- **Today & All-Time Stats:** Tracks ads skipped, ads muted, and actual muted duration.
- **Opt-In Local Diagnostics Log:** Stores the last 25 matched view IDs on-device (never video titles or personal data) to help maintain detection rules when YouTube updates its UI.
- **Modern UI:** Material 3 with Material You dynamic colors (Android 12+), Light/Dark themes, and Android 15 edge-to-edge support.

---

## Privacy & Permissions

- **No `INTERNET` permission:** The app cannot send any data off your device.
- **No root required:** Uses standard Android Accessibility APIs.
- **Strictly scoped:** Only receives UI events from `com.google.android.youtube`.
- **Update check opens browser:** Tapping **Check for Updates** opens GitHub Releases in your browser so the app stays completely offline.

---

## Limitations

Because the official YouTube Android app serves video ads from the same servers as regular videos, YouTube AdGuard **skips, mutes, and dismisses** ads rather than blocking feed banners before load. YouTube also updates its internal view IDs occasionally; if a rule stops matching, enable the local diagnostics log to identify the new view ID and update `AdDetector.kt`.

---

## Building from Source

### Android Studio
Open the repository in **Android Studio** (Ladybug or newer) with JDK 17+ and Android SDK Platform 35, then build or run unit tests:

```bash
gradle testDebugUnitTest
gradle assembleDebug
```

### Signed Release (GitHub Actions)
Push a `v*` tag (or trigger **Actions → Release Signed APK → Run workflow**) with these repository secrets configured under **Settings → Secrets and variables → Actions**:
- `KEYSTORE_BASE64`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

The workflow runs unit tests and Android Lint, builds an R8-minified signed APK, verifies it with `apksigner`, generates a `.sha256` checksum, and publishes both to **GitHub Releases**.

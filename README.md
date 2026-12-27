# Breeze Browser

**A fast, lightweight, privacy-focused Android browser built with Kotlin, Jetpack Compose, Material 3, and Android System WebView.**

> **Proposed GitHub repository description:**  
> `Lightweight, privacy-focused Android browser with Material 3, built-in ad blocking, Keystore password vault, multi-part downloads, and a native video player.`

---

## Key Features

Only features implemented in this repository are listed below:

- **Modern Material 3 UI & Theming**
  - Light, Dark, pure-black AMOLED, and System Default themes.
  - Material You dynamic color support (Android 12+) and customizable color palettes.
  - Customizable toolbar placement (top, bottom, or both) and homepage layout/wallpaper options.
- **Privacy & Ad Blocking**
  - Built-in Kotlin ad-blocking engine with filter subscriptions, URL tracking cleaner, link shortener handler, anti-adblock detector, and manual element picker.
  - Global and per-site privacy dashboards showing real WebView capabilities (and labeling unsupported surfaces honestly as `Unavailable`).
  - Per-site permissions and data controls, plus incognito tabs.
- **Security & Password Vault**
  - Profile-scoped Android Keystore-backed password vault (`AES-256-GCM`) with biometric/PIN authentication (`USE_BIOMETRIC`).
  - Password strength checks, reuse warnings, and a cryptographic password generator.
  - Exact HTTPS origin matching for autofill prompts and sensitive clipboard flags on Android 13+.
  - `android:allowBackup="false"` to prevent unencrypted cloud backups of local app data.
- **Tabs & Profiles**
  - Recent-style tab switcher with swipe gestures, tab groups, and multi-profile isolation.
  - Optional per-profile lock, custom avatar, and custom homepage wallpaper.
- **Multi-Part Downloads & Media Tools**
  - Multi-part downloader with pause/resume, scheduling, retry/speed controls, and notification actions.
  - System folder picker via Android Storage Access Framework (`OpenDocumentTree`) and separate editable file name and extension fields.
  - Built-in Media Grabber to detect downloadable/streamable media on web pages.
- **Built-in Video Player**
  - Native `MediaPlayer` + `SurfaceView` player with gesture controls, Picture-in-Picture (PiP), and quality switching.
  - Audio track selection, embedded subtitle discovery (`OnTimedTextListener` + `MediaExtractor` scan), and external `.srt`/`.vtt` subtitle loading.
- **Everyday Browsing**
  - Custom search engines, bookmarks, history, saved pages, reader mode, find in page, desktop mode, and opt-in crash diagnostics logger.
  - Built-in GitHub Releases update checker in **About**.

---

## Tech Stack & Build Configuration

| Property | Value |
|---|---|
| Language | Kotlin `2.0.21` |
| UI Framework | Jetpack Compose (BOM `2024.12.01`) + Material 3 |
| Rendering Engine | Android System WebView (`androidx.webkit:1.12.1`) |
| Android Gradle Plugin | `8.5.2` |
| Gradle Wrapper | `8.8` |
| Application ID | `app.breeze.browser` (debug: `app.breeze.browser.debug`) |
| Namespace | `app.breeze.browser` |
| SDK Versions | `minSdk 26` / `targetSdk 35` / `compileSdk 35` |
| ABI Filter | `arm64-v8a` only |
| Version | `1.0.0` (`versionCode 1`) |
| Native Code | None (no Rust, Cargo, JNI, or NDK) |

---

## Project Structure

```text
.
├── app/
│   ├── build.gradle.kts              # Android module, R8 release & signing config
│   ├── proguard-rules.pro            # Minimal ProGuard / R8 rules
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/app/breeze/browser/
│       │   │   ├── MainActivity.kt
│       │   │   ├── browser/          # WebView, ad blocker, privacy, vault, downloader
│       │   │   ├── data/             # Store, models, updater, sound effects, diagnostics
│       │   │   └── ui/               # Home, toolbars, tabs, video player, panels, theme
│       │   └── res/                  # Icons, themes, drawables, XML configs
│       └── test/java/app/breeze/browser/  # JUnit 4 unit tests
├── gradle/wrapper/                   # Gradle 8.8 wrapper
├── .github/
│   ├── workflows/                    # CI build validation & signed release automation
│   ├── ISSUE_TEMPLATE/               # Bug report & feature request forms
│   └── PULL_REQUEST_TEMPLATE.md
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

---

## Local Development

### Prerequisites
- **JDK 17** (or JDK 21 targeting JVM 17)
- **Android SDK** with Platform `35` and Build Tools `35.0.0` (or compatible)

### Common Commands

```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Build release APK (local preview uses debug signing unless release env vars are set)
./gradlew :app:assembleRelease
```

### Signed Release Build (Local)

Set these environment variables before running a production release build (never commit them):

```bash
export BREEZE_KEYSTORE_PATH="/path/to/breeze-release.jks"
export BREEZE_KEYSTORE_PASSWORD="<your-keystore-password>"
export BREEZE_KEY_ALIAS="<your-key-alias>"
export BREEZE_KEY_PASSWORD="<your-key-password>"
export BREEZE_REQUIRE_RELEASE_SIGNING=true

./gradlew :app:assembleRelease
```

---

## Automated CI & Releases

- **CI Build (`.github/workflows/ci.yml`)**: Runs on pushes to `main`, pull requests, and manual dispatch. Executes unit tests, debug build, release build validation, APK integrity checks, and uploads artifacts and logs.
- **Release (`.github/workflows/release.yml`)**: Runs on version tags (`v*`, e.g., `v1.0.0`) or manual dispatch with a tag. Requires all 4 signing secrets, builds a strictly release-signed APK (never falls back to debug signing), verifies the signature rejects debug certificates, renames it to `Breeze-Browser-<tag>.apk`, generates release notes, and publishes a GitHub Release.

### Required GitHub Repository Secrets

Add these under **Settings → Secrets and variables → Actions → New repository secret**:

| Secret Name | Description |
|---|---|
| `BREEZE_KEYSTORE_BASE64` | Single-line Base64-encoded release keystore (`.jks` / PKCS12) |
| `BREEZE_KEYSTORE_PASSWORD` | Password for the release keystore |
| `BREEZE_KEY_ALIAS` | Alias of the signing key inside the keystore |
| `BREEZE_KEY_PASSWORD` | Password for the signing key |

---

## License

No open-source license has been selected yet. Please add a `LICENSE` file before distributing source code under open-source terms.

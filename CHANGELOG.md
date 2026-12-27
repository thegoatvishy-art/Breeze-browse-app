# Changelog

All notable changes to Breeze Browser are documented in this file.

## [1.0.0] - 2026-12-26

### Added
- Native Android browser built with Kotlin, Jetpack Compose, Material 3, and Android System WebView (`arm64-v8a`).
- Multi-tab Recent-style tab switcher with swipe gestures, tab groups, incognito mode, and multi-profile isolation.
- Built-in Kotlin ad-blocking engine with filter list subscriptions, URL tracking cleaner, anti-adblock detector, and element picker.
- Profile-scoped Android Keystore-backed password vault (`AES-256-GCM`) with biometric/PIN gate, strength indicator, reuse warnings, and password generator.
- Global and per-site privacy dashboards reporting real WebView status and labeling unsupported metrics as `Unavailable`.
- Multi-part download manager with pause/resume, scheduling, retry/speed controls, Android SAF (`OpenDocumentTree`) folder picker, and separate editable filename/extension fields.
- Media Grabber and built-in `MediaPlayer` + `SurfaceView` video player with PiP, gesture controls, audio/subtitle track discovery (`OnTimedTextListener` + `MediaExtractor`), and external `.srt`/`.vtt` support.
- Light, Dark, pure-black AMOLED, and System Default themes with Material You dynamic color and customizable toolbars/homepages.
- GitHub Actions CI build validation and automated tag-based signed release workflow (`Breeze-Browser-<tag>.apk`).
- Repository documentation, issue/PR templates, and hardened `.gitignore`.

### Security
- Enforced strict HTTPS exact-origin matching for password autofill prompts.
- Enabled `ClipDescription.EXTRA_IS_SENSITIVE` for copied credentials on Android 13+.
- Configured environment-variable-only release signing with fail-closed CI checks (no debug fallback in production releases).

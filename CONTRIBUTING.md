# Contributing to Breeze Browser

Thank you for your interest in contributing to Breeze Browser!

## Development Stack

- **Kotlin** `2.0.21`
- **Jetpack Compose** (BOM `2024.12.01`) + **Material 3**
- **Android System WebView** (`androidx.webkit:1.12.1`)
- **Gradle Wrapper** `8.8` / **AGP** `8.5.2`
- **Target ABI**: `arm64-v8a` only
- No Rust, Cargo, JNI, or NDK code.

## Getting Started

1. Fork and clone the repository.
2. Ensure **JDK 17** and **Android SDK 35** are installed.
3. Run checks before making changes:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ./gradlew :app:assembleDebug
   ```

## Guidelines

- Keep changes focused and minimal; avoid upgrading `compileSdk`, `targetSdk`, Gradle, or adding unnecessary dependencies without discussion.
- Preserve existing user data formats, Android Keystore encryption, and privacy guarantees.
- Never claim guaranteed anonymity or fabricate metrics in UI dashboards; use `"Unavailable"` where Android System WebView does not expose data.
- Never commit signing keystores, passwords, API keys, `.env` files, or generated APKs.
- Add or update JUnit tests under `app/src/test/java/` when modifying core logic (ad blocking, privacy policies, password vault, download parsing, or theming math).
- Ensure accessibility standards (content descriptions and `48.dp` minimum touch targets) and Material 3 theme compatibility (Light, Dark, AMOLED).

## Pull Request Checklist

- [ ] `./gradlew :app:testDebugUnitTest` passes.
- [ ] `./gradlew :app:assembleDebug` succeeds.
- [ ] No hardcoded secrets, credentials, or unintended generated files are staged.
- [ ] Changes are summarized clearly in the PR description using the template.

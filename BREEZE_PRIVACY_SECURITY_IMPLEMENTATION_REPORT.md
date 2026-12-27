# Breeze Browser — Privacy & Security Implementation Report (Phase 4)

## Scope & Architecture Compliance
- **Stack**: Kotlin + Jetpack Compose + Material 3 + Android System WebView only (no Rust, Cargo, JNI, NDK, or new Gradle dependencies).
- **ABI & SDK**: Unchanged (`compileSdk=35`, `targetSdk=35`, `minSdk=26`, `arm64-v8a` only).
- **Preserved Subsystems**: Ad Blocking Engine (`app/src/main/java/app/breeze/browser/browser/adblock/*`, `AdBlocker.kt`), homepage, toolbar, tabs, downloads, bookmarks, and built-in video player remained unmodified in functionality.

## Implemented Features & Changed Files

### 1. Android Keystore-Backed Password Vault & Migration
- **`app/src/main/java/app/breeze/browser/browser/security/PasswordVaultManager.kt`** (new):
  - `AndroidKeystoreVaultCrypto`: Profile-scoped 256-bit `AES/GCM/NoPadding` keys stored in `AndroidKeyStore` (`breeze_pw_vault_<profileId>`), generating a fresh 96-bit IV per save (`v2:<ivB64>:<ciphertextB64>`) and 128-bit GCM authentication tag.
  - Keystore Invalidation Recovery: Detects `KeyPermanentlyInvalidatedException`, `UnrecoverableKeyException`, and `AEADBadTagException` via `VaultInvalidatedException` / `VaultStatus.KEY_INVALIDATED` without silently deleting encrypted data; user-confirmed reset recreates the key cleanly.
  - `CredentialVaultCodec`: Pure-Kotlin JSON codec + `loadAndMigrate(...)` that encrypts legacy plaintext entries, decrypt-verifies the round-trip, writes atomically (`SharedPreferences.Editor.commit()`), reads back and decrypt-verifies again, and **only then** removes the legacy `saved_credentials` plaintext key. Any failure preserves legacy plaintext untouched (`MIGRATION_FAILED`).
  - `PasswordSecurityHelper`:
    - Strict HTTPS exact-origin host matching (`isStrictOriginMatch`) rejecting `http://`, `javascript:`, `file://`, port mismatches, subdomains, suffix spoofing, and blank URLs.
    - Cryptographic password generator (`SecureRandom`, 16 chars guaranteed upper/lower/digit/symbol) and `assessPasswordStrength`.
    - In-memory SHA-256 password reuse detection (`findReusedCredentialIds`).
    - Confirmed plaintext JSON export formatter (`buildCredentialExportJson`), kept strictly separate from regular `BrowserStore.exportBackupJson`.
- **`app/src/main/java/app/breeze/browser/data/BrowserStore.kt`** (updated):
  - Migrates `KEY_CREDENTIALS` (`saved_credentials`) to encrypted `KEY_CREDENTIALS_ENC` (`saved_credentials_v2_enc`).
  - Tracks `lastVaultStatus` / `lastVaultError`, adds `resetInvalidatedCredentialVault()`, deletes Keystore key alias inside `deleteProfileStorage(profileId)`, and persists `KEY_LAST_CLEANUP_MS`.
- **`app/src/main/java/app/breeze/browser/ui/panels/SettingsPanel.kt`** & **`app/src/main/java/app/breeze/browser/ui/BreezeBrowserApp.kt`** (updated):
  - Enforces `ProfileAuthHelper.authenticate` (BiometricPrompt with PIN/pattern/password fallback) before revealing, editing, copying, exporting, or autofilling passwords.
  - Marks copied passwords with `ClipDescription.EXTRA_IS_SENSITIVE = true` on Android 13+ (API 33+).
  - Adds Vault Protection status card, reuse warnings, Strong Password Generator inside Add/Edit dialog, confirmed auth-gated password export, and confirmed Wipe All.
  - Enforces `PasswordSecurityHelper.isStrictOriginMatch` on both WebView focus hints and autofill pill display.

### 2. Data Protection & Capability Matrix Sync
- **`app/src/main/java/app/breeze/browser/browser/privacy/PrivacyModels.kt`** (updated):
  - Updated `PrivacyCapabilityMatrix` `"password_encryption"` to `ACTIVE` (`AES-256-GCM Android Keystore vault with PIN/biometric gate & allowBackup=false`).
- **`app/src/main/java/app/breeze/browser/ui/panels/PrivacySettingsContent.kt`** (updated):
  - Added honest **Data Protection** group clarifying local-only search suggestions, external app launch guard, clipboard sensitive-flag scope (and OS read limits), and zero hidden telemetry.
  - Updated `Password manager` subtitle and wired `lastCleanupAtMs` updates on `runClearBrowsingData` and `clearSiteData`.

### 3. Global & Per-Site Privacy Dashboards
- **`app/src/main/java/app/breeze/browser/browser/privacy/PrivacyDashboardModels.kt`** (new):
  - Shared pure-Kotlin summary builders (`GlobalPrivacyDashboardSummary`, `PerSiteDashboardBuilder`) reporting honest `"Unavailable"` labels for unsupported WebView surfaces instead of fabricated zeros.
- **`app/src/main/java/app/breeze/browser/ui/panels/PrivacySettingsContent.kt`** (updated):
  - Upgraded Privacy overview into a compact **Global Privacy Dashboard** displaying active preset badge (linking to existing presets without duplication), 7 status tiles (**Tracking**, **Fingerprinting**, **HTTPS**, **Cookies**, **Private Mode**, **Password Lock**, **Last Cleanup**), categorized navigation rows, and quick links.
- **`app/src/main/java/app/breeze/browser/ui/components/PerSitePrivacyDashboardDialog.kt`** (new) & **`BreezeBrowserApp.kt`** (updated):
  - Upgraded `showSiteInfoDialog` into a scrollable M3 Portrait/Landscape **Per-Site Privacy & Security Dashboard** displaying read-only Ads session total (`Per-site breakdown unavailable`), Trackers & URL params, HTTPS/cert status, 3P Cookies & Popups, Fingerprinting (`Unavailable`), Permissions summary, inline expandable `Security info`, and quick actions (**Permissions**, **Site settings**, **Cookies & data**, **Clear site data**, **Reset permissions**).

## Real WebView Limitations & Remaining Risks
- **Hardware-Backed Keystore Testing**: `AndroidKeyStore` hardware key generation/invalidation requires an Android device or emulator; JVM tests verify AES-256-GCM cipher behavior and migration logic using standard Java `Cipher` (`AES/GCM/NoPadding`).
- **System WebView Telemetry & Isolation Limits**:
  - Android System WebView does not provide per-site ad-block counts natively across subresources without extra tracking, nor native Canvas/WebGL/AudioContext/WebRTC fingerprint randomization; dashboards label these honestly as session totals or `"Unavailable"`.
  - Android WebView cannot prevent third-party apps from reading the system clipboard when granted OS focus; Breeze sets `ClipDescription.EXTRA_IS_SENSITIVE` on Android 13+ as mitigation.
- **Plaintext Export Risk**: Confirmed password export writes readable JSON by design after explicit user warning and re-authentication.

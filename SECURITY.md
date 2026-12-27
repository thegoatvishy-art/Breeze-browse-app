# Security Policy

## Reporting a Vulnerability

If you discover a security issue in Breeze Browser, **please do not open a public GitHub issue with exploit details**.

Instead, please report it privately using **GitHub Security Advisories** on this repository (or contact the maintainer privately via the repository owner's profile).

When reporting, please include:
- A clear description of the issue and potential impact.
- Steps to reproduce (and affected Breeze Browser version / Android version).
- Any relevant redacted logs or proof of concept.

## Security Design & Known Limitations

- **Password Vault**: Stored passwords use profile-scoped 256-bit `AES/GCM/NoPadding` keys in `AndroidKeyStore`, gated by biometric/device credential authentication (`USE_BIOMETRIC`).
- **Autofill Origin Checks**: Autofill prompts require strict HTTPS exact-origin host matching.
- **Clipboard Protection**: Copied passwords set `ClipDescription.EXTRA_IS_SENSITIVE` on Android 13+ (note: Android OS limits prevent blocking all third-party clipboard reads on older versions or apps with OS focus).
- **Backup Posture**: `android:allowBackup="false"` is enabled in `AndroidManifest.xml`.
- **WebView Limits**: Android System WebView does not expose native per-site subresource ad counts or full Canvas/WebGL/AudioContext/WebRTC fingerprint randomization. Breeze reports these limitations transparently rather than fabricating metrics.
- **Release Signing**: Production release APKs are signed exclusively via protected GitHub Actions secrets. Never commit keystores, passwords, or `.env` files to the repository.

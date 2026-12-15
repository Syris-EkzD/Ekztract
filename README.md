# Ekztract

**Share. Extract. Keep.**

Ekztract is a personal, local-first Android utility for downloading authorized media from shared URLs. Initial scope: video downloads from Facebook, TikTok, Instagram and X, subject to real-device compatibility testing.

## Status

M5 restricted pilot candidate; not yet accepted for distribution. Sharing a single authorized HTTPS video link to Ekztract starts a background download immediately; a completed video is saved under `Movies/Ekztract`. Manual paste is a fallback. The isolated Android 16 ARM64 qualification reported successful single-video downloads from all four initial providers; this does not establish provider-wide compatibility or final signed APK acceptance. See [M2 integration evidence](docs/M2-EVIDENCE.md) for historical verification and [M5 acceptance records](https://github.com/Syris-EkzD/Ekztract/issues/10) for current release gates.

- Application ID: `io.github.syrisekzd.ekztract`
- Repository target: `Syris-EkzD/Ekztract` (public)
- Candidate version: `0.2.0` (versionCode `2`); intended for a restricted pilot only after explicit release approval.
- Supported device scope: Android 10+ (API 29), ARM64 (`arm64-v8a`); physical qualification to date is limited to the tested Android 16 device.
- License: GPL-3.0-or-later; see [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md).

See [product requirements](docs/PRD.md), [implementation instructions](AGENTS.md), and [M0 handoff](docs/M0-HANDOFF.md).

## Build the test APK

Install JDK 17 or newer, host Python 3.13, Android SDK platform 36 and Build Tools 36.0.0. Run from the repository root:

```sh
./gradlew --version
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. It is signed with a local debug key, which is never committed. Install only on an authorized test device. If no existing Ekztract installation needs preservation, use `adb install app/build/outputs/apk/debug/app-debug.apk`; an existing installation with a different signing certificate cannot be upgraded in place. Do not uninstall or overwrite an existing app or its data without explicit authorization. The manual screen accepts one supported HTTPS provider URL. The app permits one active download, limits accepted media to 100 MB, and does not resume a task after process death or force-stop. If notifications are hidden, reopen Ekztract for status and cancellation.

The runtime candidate uses Chaquopy 17.2.0, the CPython 3.13.16 Android target and pinned yt-dlp 2026.11.23 in a non-exported disposable worker process. No runtime updater or FFmpeg. Earlier wrapper evidence is historical. See [M0 dependency notes](docs/M0-DEPENDENCIES.md) and [M1 dependency evidence](docs/M1-DEPENDENCIES.md) for extractor decisions and limits.

## Pilot limitations and release gates

- Only supported single-video links over HTTPS are admitted; cleartext HTTP, HTTPS downgrade redirects, credentials, custom ports and detected nonpublic destinations are rejected. Unsupported formats or provider changes can prevent downloads. DNS inspection is not connection address pinning, and the worker shares the application UID.
- Runtime security findings (including unresolved CPython/Expat/OpenSSL concerns) remain subject to explicit release-risk disposition. The currently qualified runtime is not claimed to contain all upstream fixes.
- Release signing, signed-artifact/source correspondence, remaining physical and recipient checks, and distribution authorization are separate gates. See [source delivery plan](docs/M5-SOURCE-DELIVERY.md) and the [M5 issue](https://github.com/Syris-EkzD/Ekztract/issues/10). No release is authorized by this candidate version label.

Download only content you own or have permission to save; no access-control or DRM bypass is in scope.

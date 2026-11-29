# Ekztract

**Share. Extract. Keep.**

Ekztract is a personal, local-first Android utility for downloading authorized media from shared URLs. Initial scope: video downloads from Facebook, TikTok, Instagram and X, subject to real-device compatibility testing.

## Status

M5D.4 runtime integration candidate; not accepted for distribution. Sharing a single authorized video link to Ekztract starts a background download immediately; a completed video is saved under `Movies/Ekztract`. Manual paste is a fallback. See [M2 integration evidence](docs/M2-EVIDENCE.md) for exact verification and limits. Provider-wide compatibility and public distribution are not established.

- Application ID: `io.github.syrisekzd.ekztract`
- Repository target: `Syris-EkzD/Ekztract` (public)
- Version label: `0.1.0`; this is not a downloader release.
- License: GPL-3.0-or-later; see [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md).

See [product requirements](docs/PRD.md), [implementation instructions](AGENTS.md), and [M0 handoff](docs/M0-HANDOFF.md).

## Build the test APK

Install JDK 17 or newer, host Python 3.13, Android SDK platform 36 and Build Tools 36.0.0. Run from the repository root:

```sh
./gradlew --version
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. It is signed with a local debug key, which is never committed. To install on an authorized connected arm64-v8a device, run `adb install -r app/build/outputs/apk/debug/app-debug.apk`. The manual screen accepts one supported HTTP(S) provider URL. The app permits one active download, limits accepted media to 100 MB, and does not resume a task after process death or force-stop. If notifications are hidden, reopen Ekztract for status and cancellation.

The runtime candidate uses Chaquopy 17.2.0, Python 3.13, and pinned yt-dlp 2026.11.23 in a non-exported disposable worker process. No runtime updater or FFmpeg. Earlier wrapper evidence is historical. See [M0 dependency notes](docs/M0-DEPENDENCIES.md) and [M1 dependency evidence](docs/M1-DEPENDENCIES.md) for extractor decisions and limits.

Download only content you own or have permission to save; no access-control or DRM bypass is in scope.

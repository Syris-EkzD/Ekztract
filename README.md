# Ekztract

**Share. Extract. Keep.**

Ekztract is a personal, local-first Android utility for downloading authorized media from shared URLs. Initial scope: video downloads from Facebook, TikTok, Instagram and X, subject to real-device compatibility testing.

## Status

M1 local test candidate, 2026-11-28. The app has a temporary foreground screen for one authorized URL and app-private video playback. See [M1 dependency evidence](docs/M1-DEPENDENCIES.md) and Issue #2 for exact device acceptance. Share intake, background execution, gallery publication, and broad provider compatibility are not implemented.

- Application ID: `io.github.syrisekzd.ekztract`
- Repository target: `Syris-EkzD/Ekztract` (private)
- Version label: `0.1.0`; this is not a downloader release.
- License: GPL-3.0-or-later; see [LICENSE](LICENSE) and [third-party notices](THIRD_PARTY_NOTICES.md).

See [product requirements](docs/PRD.md), [implementation instructions](AGENTS.md), and [M0 handoff](docs/M0-HANDOFF.md).

## Build the test APK

Install JDK 17 or newer, Android SDK platform 36 and Build Tools 36.0.0. Run from the repository root:

```sh
./gradlew --version
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. It is signed with a local debug key, which is never committed. To install on an authorized connected arm64-v8a device, run `adb install -r app/build/outputs/apk/debug/app-debug.apk`. The M1 test screen accepts one HTTP(S) URL; completed output stays app-private and is not published to the gallery.

See [M0 dependency notes](docs/M0-DEPENDENCIES.md) and [M1 dependency evidence](docs/M1-DEPENDENCIES.md) for extractor decisions and limits.

Download only content you own or have permission to save; no access-control or DRM bypass is in scope.

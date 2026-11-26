# Ekztract

**Share. Extract. Keep.**

Ekztract is a personal, local-first Android utility for downloading authorized media from shared URLs. Initial scope: video downloads from Facebook, TikTok, Instagram and X, subject to real-device compatibility testing.

## Status

M0 starter scaffold, 2026-11-26. The starter screen builds locally; downloads and provider compatibility are not implemented or verified.

- Application ID: `io.github.syrisekzd.ekztract`
- Repository target: `Syris-EkzD/Ekztract` (private)
- Starter version label: `0.1.0`; this is not a usable downloader release.
- Intended license: GPL-3.0; confirm SPDX variant and bundled dependency obligations before distribution.

See [product requirements](docs/PRD.md), [implementation instructions](AGENTS.md), and [M0 handoff](docs/M0-HANDOFF.md).

## Build the starter APK

Install JDK 17 or newer, Android SDK platform 36 and Build Tools 36.0.0. Run from the repository root:

```sh
./gradlew --version
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. It is signed with a local debug key, which is never committed. To install on an authorized connected device, run `adb install -r app/build/outputs/apk/debug/app-debug.apk`. This starter has no download action, share receiver, or network permission.

See [M0 dependency notes](docs/M0-DEPENDENCIES.md) for the extractor decision and outstanding checks.

Download only content you own or have permission to save; no access-control or DRM bypass is in scope.

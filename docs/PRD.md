# Ekztract — lightweight PRD

Date: 2026-11-26 | Target: v0.1.0 | Status: proposed baseline for owner-directed foundation work

## Goal

Download authorized video from an Android share intent or pasted link, without a third-party downloader website or remote backend. The primary user is the owner. Initially distribute only by local APK installation.

## Requirements

| ID | Requirement | Priority |
|---|---|---|
| FR-001 | Receive URL via Android share sheet | P0 |
| FR-002 | Accept pasted URL | P0 |
| FR-003 | Automatically select playable video format | P0 |
| FR-004 | Download in background using supported Android APIs | P0 |
| FR-005 | Progress feedback and cancellation | P0 |
| FR-006 | Publish completed video to gallery via MediaStore | P0 |
| FR-007 | Actionable errors; no false success | P0 |
| FR-008 | Download history | P1 |
| FR-009 | Quality selection | P1 |
| FR-010 | Download queue | P1 |
| FR-011 | Audio extraction | P2 |
| FR-012 | Image and other media support | P2 |

Initial target sites: Facebook, TikTok, Instagram and X. These are unverified compatibility targets. One video and one active download at a time is a proposed MVP limit. Explicitly reject playlists, malformed or ambiguous input, unsupported content and concurrent requests with clear feedback. No accounts, ads, cloud, backend, private or DRM-protected downloads, cookies/login flows or broad storage permission in MVP.

## Architecture candidates

- Kotlin, Jetpack Compose + Material 3, one app module, Gradle Kotlin DSL, coroutines.
- Minimum Android 10/API 29 proposed; use a stable compile/target SDK compatible with the actual installed toolchain. Primary test device: Galaxy A16 on Android 16.
- yt-dlp via youtubedl-android and FFmpeg. Pin compatible versions after dependency resolution and runtime proof; upstream README advertises 0.18.1 but release page marks it prerelease. No blind upgrade or runtime updates.
- User-initiated background execution: evaluate UIDT JobScheduler for API 34+ and a compliant fallback for older supported versions, or an appropriately typed foreground service if justified. Start from visible user interaction, handle lifecycle and cancellation. Do not claim uninterrupted execution across process death.
- Input validation -> download to isolated app-private temporary directory -> validate output -> publish via MediaStore pending entry -> report success only after successful publication. Clean up partial output on failure/cancellation. Prefer MP4 with compatible codecs; do not label non-MP4 output as MP4 or promise transcoding without a proven path.
- GPL-3.0-or-later approved for Ekztract; verify all bundled runtime licenses and redistribution obligations. No external source reuse without license review.

## Release acceptance

1. On a real Android device, share a single authorized video link from a supported app; no manual copy/paste is required.
2. App also accepts a manually pasted valid URL, rejects invalid inputs, and provides feedback.
3. Download progresses with the app backgrounded; notification denial and cancellation have clear outcomes.
4. A completed, playable video appears in the gallery; failures do not appear as successful or leave a visible partial file.
5. Network interruption, insufficient storage, duplicate/concurrent requests, unsupported links and permission denial have safe outcomes.
6. Live results recorded separately for each target provider; do not claim unsupported/unverified platforms as working.
7. CI builds/lints/tests pass at the exact release candidate SHA; physical device acceptance recorded separately.

## Milestones

M0: scaffold, documentation, dependency validation plan, CI, starter APK. M1: actual download engine on device using authorized test video. M2: share intake, background execution, cancellation, gallery publish. M3: provider and failure-path acceptance. M4: post-MVP quality of life.

## Primary references

- https://github.com/yausername/youtubedl-android
- https://github.com/yausername/youtubedl-android/releases
- https://developer.android.com/develop/background-work/background-tasks/data-transfer-options
- https://developer.android.com/develop/background-work/background-tasks/uidt
- https://developer.android.com/develop/background-work/services/fgs/timeout
- https://developer.android.com/develop/ui/compose/sharing/receive
- https://developer.android.com/training/data-storage/shared/media
- https://developer.android.com/guide/practices/page-sizes

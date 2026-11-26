# EKZ-M0-FOUNDATION-001 — Codex implementation handoff

Role: Local Codex implementation session on Nitro Ubuntu. Owner: Syris-EkzD. Objective: establish a reproducible Android project and an installable starter APK. No full downloader implementation yet.

## Preflight

1. Read README.md, AGENTS.md, docs/PRD.md and applicable WhiteTree sources. Inspect existing local/remote repo state and installed JDK, Android SDK, Gradle and adb. Do not overwrite an existing project. Report toolchain gaps; avoid unapproved system-wide installations.
2. Target remote: private `Syris-EkzD/Ekztract`. If absent and owner explicitly authorizes bootstrap, create it via authenticated GitHub CLI or owner UI. Do not create another repository or change visibility. Do not push directly to an already protected main branch. For a new empty repository, obtain authorization for initial main bootstrap, then establish protected main with CI and PR requirements; do not impose self-approval rules impossible for a solo maintainer. Report unavailable settings, including plan restrictions. Subsequent substantive work goes through a PR.
3. Check stable toolchain compatibility and Maven artifact metadata for `io.github.junkfood02.youtubedl-android:library` and `:ffmpeg`. Choose and pin compatible versions, document rationale and prerelease status. Verify bundled licenses, ABI packaging and relevant 16 KB compatibility. Do not silently replace the engine or change the SDK floor. If integration fails, record evidence and propose bounded alternatives.

## Deliverables

- One-module Kotlin/Compose/Material 3 project with Gradle wrapper, app ID `io.github.syrisekzd.ekztract`, starter screen and no fake working downloader.
- Appropriate .gitignore; no local.properties, signing files, tokens, SDK paths or build artifacts committed. Preserve foundation docs; add actual build instructions. Add approved GPL license text and applicable notices once confirmed.
- GitHub Actions workflow using documented JDK and Android SDK configuration, running unit tests, lint and assembleDebug; retain debug APK artifact if useful. Pin dependencies and avoid unneeded permissions.
- A focused smoke test and a clean debug APK; install and launch on the owner's phone only when connected and authorized. If unavailable, report installation NOT_RUN, not pass.
- Commit and PR as authorized. Suggested commit: `chore: scaffold Ekztract Android app`.

## Verification

Run `./gradlew --version`, `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug` (adapt only to the verified project tasks); inspect diff and APK metadata. Record actual commands, outputs, APK path, revision and any dependency/runtime checks. If device available, check adb connection, install debug APK and observe starter screen. Do not label device launch or dependency initialization verified without execution. No M1 or release claims.

## Stop conditions

Existing incompatible repo state, missing credentials, dependency/licensing incompatibility, material architecture change, destructive commands, or unapproved system modifications. Report actionable blocker instead of bypassing. Do not merge a PR or distribute the APK publicly without approval.

## Return

Report repository and branch, candidate SHA/PR, toolchain versions, dependency decisions, files changed, executed vs inspected vs not-run checks, APK path and next action. Include any departures from this handoff. The next task is M1: demonstrate one authorized download on physical Android hardware before investing in additional UI.

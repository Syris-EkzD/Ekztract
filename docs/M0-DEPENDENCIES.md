# M0 dependency and architecture checks

Checked 2026-11-26. The starter builds with one native Kotlin Android app module, Compose, Material 3, no backend, no broad storage permission, and no extractor integration. The API 29 floor matches the proposed Android 10 minimum. Compile and target SDK 36 use the installed stable platform; target 37 and behavior changes remain a later decision after device testing.

## Build dependencies

| Component | Pin | Reason |
|---|---|---|
| Gradle | 9.3.1 | Installed wrapper distribution; official AGP 9.1 compatibility minimum. Distribution SHA-256 is pinned; wrapper JAR SHA-256 is `b3a875ddc1f044746e1b1a55f645584505f4a10438c1afea9f15e92a7c42ec13`. CI validates the wrapper. |
| Android Gradle Plugin | 9.1.1 | Stable patch release compatible with Gradle 9.3.1, SDK 36 and Build Tools 36.0.0. |
| Kotlin and Compose compiler | 2.2.10 | AGP 9.1 built-in Kotlin uses KGP 2.2.10; Compose compiler plugin pins the same version. |
| Compose BOM | 2025.09.00 | Fixed AndroidX versions for this starter; newer BOM needs separate SDK compatibility review. |
| Activity Compose | 1.10.1 | Fixed starter activity dependency. |
| JUnit | 4.13.2 | Local unit smoke test. |

AGP 9 uses built-in Kotlin, so the legacy `org.jetbrains.kotlin.android` plugin is not applied. CI uses Temurin JDK 17 and installs SDK 36 and Build Tools 36.0.0. Local verification used the installed Android Studio JDK 25 because the system Java 21 installation lacks `javac`; this difference needs CI confirmation.

## Proposed extraction runtime, held for M1

Maven Central publishes `io.github.junkfood02.youtubedl-android:library:0.18.1` and `:ffmpeg:0.18.1` as AARs. Both POMs declare GPL-3.0 and runtime dependencies; the upstream README recommends these coordinates. [GitHub release metadata](https://github.com/yausername/youtubedl-android/releases/tag/0.18.1) marks 0.18.1 as a prerelease. Neither artifact is bundled in the starter APK, and no extractor initialization or provider download has been tested.

Upstream [issue #365](https://github.com/yausername/youtubedl-android/issues/365) reports that five WebP native libraries nested in FFmpeg 0.18.1 remain 4 KB aligned and cause a linker crash on 16 KB page devices. The upstream release note's general 16 KB claim therefore does not clear FFmpeg for this app. Before M1 integration, inspect the exact resolved AARs and nested binaries for each shipped ABI, verify license notices and redistribution obligations (including FFmpeg and bundled components), then test initialization and one authorized download on the owner's device. Do not replace or patch the engine without an owner decision.

The owner approved `GPL-3.0-or-later` for Ekztract on 2026-11-26. The resolved starter runtime uses Apache-2.0 components from AndroidX, Kotlin, JetBrains annotations, JSpecify, and Guava. Apache-2.0 is compatible with GPLv3; see [third-party notices](../THIRD_PARTY_NOTICES.md). This review does not clear the proposed extractor or FFmpeg for integration or release.

## Sources

- [AGP 9.1.1 compatibility](https://developer.android.com/build/releases/agp-9-1-0-release-notes)
- [Official Gradle distribution and wrapper checksums](https://gradle.org/release-checksums/)
- [AGP built-in Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Compose compiler setup](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler)
- [Upstream runtime README](https://github.com/yausername/youtubedl-android)
- [Upstream releases](https://github.com/yausername/youtubedl-android/releases)
- [Android 16 KB compatibility guide](https://developer.android.com/guide/practices/page-sizes)
- [Upstream FFmpeg 16 KB report](https://github.com/yausername/youtubedl-android/issues/365)

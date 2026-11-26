# M0 dependency and architecture checks

Checked 2026-11-26. The starter builds with one native Kotlin Android app module, Compose, Material 3, no backend, no broad storage permission, and no extractor integration. The API 29 floor matches the proposed Android 10 minimum. Compile and target SDK 36 use the installed stable platform; target 37 and behavior changes remain a later decision after device testing.

## Build dependencies

| Component | Pin | Reason |
|---|---|---|
| Gradle | 9.3.1 | Installed wrapper distribution; official AGP 9.1 compatibility minimum. Wrapper SHA-256 is pinned. |
| Android Gradle Plugin | 9.1.1 | Stable patch release compatible with Gradle 9.3.1, SDK 36 and Build Tools 36.0.0. |
| Kotlin and Compose compiler | 2.2.10 | AGP 9.1 built-in Kotlin uses KGP 2.2.10; Compose compiler plugin pins the same version. |
| Compose BOM | 2025.09.00 | Fixed AndroidX versions for this starter; newer BOM needs separate SDK compatibility review. |
| Activity Compose | 1.10.1 | Fixed starter activity dependency. |
| JUnit | 4.13.2 | Local unit smoke test. |

AGP 9 uses built-in Kotlin, so the legacy `org.jetbrains.kotlin.android` plugin is not applied. CI uses Temurin JDK 17 and installs SDK 36 and Build Tools 36.0.0. Local verification used the installed Android Studio JDK 25 because the system Java 21 installation lacks `javac`; this difference needs CI confirmation.

## Proposed extraction runtime, held for M1

Maven Central publishes `io.github.junkfood02.youtubedl-android:library:0.18.1` and `:ffmpeg:0.18.1` as AARs. Both POMs declare GPL-3.0 and runtime dependencies; the upstream README recommends these coordinates. Release 0.18.1 is shown as a regular release, while earlier 0.18.0 is marked prerelease. Neither artifact is bundled in the starter APK, and no extractor initialization or provider download has been tested.

Upstream [issue #365](https://github.com/yausername/youtubedl-android/issues/365) reports that five WebP native libraries nested in FFmpeg 0.18.1 remain 4 KB aligned and cause a linker crash on 16 KB page devices. The upstream release note's general 16 KB claim therefore does not clear FFmpeg for this app. Before M1 integration, inspect the exact resolved AARs and nested binaries for each shipped ABI, verify license notices and redistribution obligations (including FFmpeg and bundled components), then test initialization and one authorized download on the owner's device. Do not replace or patch the engine without an owner decision.

The owner still needs to choose whether Ekztract's intended GPL-3.0 license is `GPL-3.0-only` or `GPL-3.0-or-later` before a license file and notices are finalized. No release or redistribution is authorized by this scaffold.

## Sources

- [AGP 9.1.1 compatibility](https://developer.android.com/build/releases/agp-9-1-0-release-notes)
- [AGP built-in Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin)
- [Compose compiler setup](https://developer.android.com/develop/ui/compose/setup-compose-dependencies-and-compiler)
- [Upstream runtime README](https://github.com/yausername/youtubedl-android)
- [Upstream releases](https://github.com/yausername/youtubedl-android/releases)
- [Android 16 KB compatibility guide](https://developer.android.com/guide/practices/page-sizes)
- [Upstream FFmpeg 16 KB report](https://github.com/yausername/youtubedl-android/issues/365)

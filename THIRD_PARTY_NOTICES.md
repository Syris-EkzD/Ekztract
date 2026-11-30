# Third-party notices

Ekztract source code is licensed under `GPL-3.0-or-later`. The following components are dependencies of the M0 starter. Their own licenses and attribution requirements remain in effect. A copy of the Apache License 2.0 is in [licenses/Apache-2.0.txt](licenses/Apache-2.0.txt).

| Component in the resolved debug runtime | License | Upstream |
|---|---|---|
| AndroidX Activity 1.10.1, Compose BOM 2025.09.00 (Compose UI 1.9.1, Material 3 1.3.2), Graphics Path 1.0.1, and transitive `androidx.*` modules | Apache-2.0 | [AndroidX](https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt) |
| Kotlin standard library 2.2.10 | Apache-2.0 | [Kotlin](https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt) |
| Kotlin coroutines 1.8.1 and serialization core 1.7.3 | Apache-2.0 | [Coroutines](https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt), [serialization](https://github.com/Kotlin/kotlinx.serialization/blob/master/LICENSE.txt) |
| JetBrains annotations 23.0.0 | Apache-2.0 | [JetBrains annotations](https://github.com/JetBrains/java-annotations/blob/master/LICENSE.txt) |
| JSpecify 1.0.0 | Apache-2.0 | [Published POM](https://repo.maven.apache.org/maven2/org/jspecify/jspecify/1.0.0/jspecify-1.0.0.pom) |
| Guava `listenablefuture` 1.0 | Apache-2.0 | [Published POM](https://repo.maven.apache.org/maven2/com/google/guava/listenablefuture/1.0/listenablefuture-1.0.pom) |

The Gradle wrapper is build tooling under Apache-2.0 and is not packaged into the APK. JUnit 4.13.2 and its test dependencies are used only for local tests and are not packaged into the APK.

The M0 dependency graph was inspected with `./gradlew :app:dependencies --configuration debugRuntimeClasspath` on 2026-11-26. At that time, no yt-dlp or FFmpeg artifact was integrated.

The [GNU compatibility guidance](https://www.gnu.org/licenses/license-compatibility.html) permits combining Apache-2.0 components with GPL version 3. These permissive components retain their original Apache terms; the Ekztract license does not relicense them.

## M1 local-test runtime addition

The M1 test APK adds `io.github.junkfood02.youtubedl-android:library:0.18.1` and its `common:0.18.1` module, whose published POMs declare GPL-3.0; source is at [youtubedl-android](https://github.com/yausername/youtubedl-android/tree/0.18.1). The resolved transitive additions include AndroidX AppCompat/Core, Jackson 2.11.1, and Commons IO 2.5 (Apache-2.0). The native payload also contains Python, yt-dlp, QuickJS, OpenSSL, and Python packages without embedded license/notice files. The component-level notice and corresponding-source inventory is incomplete, so this APK is **not cleared for public distribution**. See [M1 dependency evidence](docs/M1-DEPENDENCIES.md). FFmpeg is not included.

## M2 R1 pinned extractor replacement

The owner approved bundling the official [yt-dlp 2026.11.23 zipimport executable](https://github.com/yt-dlp/yt-dlp/releases/tag/2026.11.23) for local debug testing. The binary at `app/src/main/res/raw/ytdlp.bin` has SHA-256 `e8665ed64d6b9172773e812f891fb707a0cb1ee8d9ef4fc1acb00cabee4c5256`, matching the release's `SHA2-256SUMS`. The upstream release identifies the zipimport executable's code as ISC and MIT; [yt-dlp source and license files](https://github.com/yt-dlp/yt-dlp/tree/2026.11.23) remain upstream. The Android wrapper stays at 0.18.1. The APK does not perform runtime updates. This addition does not clear the wider bundled-runtime notice, source, and security inventory needed before public distribution.


## M5 Jackson hardening candidate

The app declares the [Jackson 2.21.7 BOM](https://github.com/FasterXML/jackson-bom/tree/jackson-bom-2.21.7), which aligns Core and Databind to 2.21.7 and Annotations to 2.21 (Apache-2.0). See [Core](https://github.com/FasterXML/jackson-core/tree/jackson-core-2.21.7), [Databind](https://github.com/FasterXML/jackson-databind/tree/jackson-databind-2.21.7), and [Annotations](https://github.com/FasterXML/jackson-annotations/tree/jackson-annotations-2.21). The older version above is historical M1 evidence. This change addresses the affected dependency in [CVE-2020-36518](https://github.com/advisories/GHSA-57j2-w4cx-62h2) and adds explicit metadata parser limits. Resolved debug/release graphs and CI are required evidence; this declaration does not establish full distribution clearance. Native runtime, notices and corresponding-source gaps remain open in Issue #10.


## M5 Commons dependency hardening candidate

The wrapper's bundled-runtime extraction uses Commons Compress and Commons IO. The app constrains [Commons Compress 1.28.0](https://github.com/apache/commons-compress/tree/rel/commons-compress-1.28.0) and [Commons IO 2.22.0](https://github.com/apache/commons-io/tree/rel/commons-io-2.22.0) (Apache-2.0), replacing the historical 1.12 and 2.5 resolutions. Compress adds Commons Codec 1.19.0 and Commons Lang 3.18.0 as declared dependencies (Apache-2.0); check actual debug and release resolution. See Apache's [Compress security reports](https://commons.apache.org/proper/commons-compress/security.html) and [IO security reports](https://commons.apache.org/proper/commons-io/security.html). The affected archive/XML/path-processing versions are replaced, not evidence of demonstrated exploitability through this app. The wrapper's existing file and stream ZIP APIs are exercised by synthetic regression tests; Android native symlink extraction and actual first initialization remain recipient-device acceptance checks. No additional archive format or download feature is exposed. Applicable LICENSE/NOTICE texts and final resolved dependencies must accompany any distributed package. This candidate is not a distribution clearance.

## M5D.4 replacement runtime candidate (not release clearance)

Earlier M1/M2 wrapper and Commons sections are historical. The candidate replaces the wrapper and bundled zipimport executable with [Chaquopy 17.2.0](https://github.com/chaquo/chaquopy/tree/17.2.0), MIT, [CPython 3.13.16](https://github.com/python/cpython/tree/v3.13.16) (Chaquopy target 3.13.16-0), and [yt-dlp 2026.11.23 PyPI wheel](https://pypi.org/project/yt-dlp/2026.11.23/). The applicable final resolved component inventory, exact license/NOTICE texts, source/build materials, CA trust and security assessment remain required. See Issue #10 and the separately retained feasibility PR #13. No public or invited APK distribution authorized.

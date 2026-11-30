# EKZ-M5-RUNTIME-POC-001 — isolated experiment, never a release

This standalone Gradle project is not included by Ekztract's root settings and has a distinct application ID. No network permission in the base manifest, exported service, APK uploads or changes to the production application. Debug provider tests use explicit local authorized fixtures. Do not merge this experiment into main or distribute its APK. Use source-only public evidence until the separate compliance gate is cleared.

Candidate: Chaquopy 17.2.0, Python 3.13 (tag maps to 3.13.16-0), yt-dlp PyPI 2026.11.23. The PyPI wheel is a different packaging artifact from the existing zipimport executable. No optional dependencies/QuickJS/FFmpeg are included intentionally; provider compatibility is not established. The worker uses the real Python API for an offline version/metadata probe and bounded blocking synthetic work, with a non-exported secondary process, fixed integer command protocol and capped reply. Termination is process death, not a claim of cooperative Python cancellation. Same UID is process isolation, not a security sandbox. The test client deletes its own fixture after confirmed death and binds a successor. Android process death, restart, progress ordering and cleanup remain unverified until the instrumentation test executes. This is not a production adapter, download engine or comprehensive watchdog.

Public source leads:
- https://github.com/chaquo/chaquopy/tree/17.2.0 (MIT; exact tag)
- https://github.com/chaquo/chaquopy/tree/17.2.0/target (Python build, patches and packaging scripts)
- https://github.com/chaquo/chaquopy/blob/17.2.0/product/buildSrc/src/main/java/com/chaquo/python/internal/Common.java (version mapping)
- https://github.com/chaquo/chaquopy/blob/17.2.0/target/python/build.sh (for 3.13 delegates to CPython Android build, applies mimalloc patch)
- https://github.com/python/cpython/tree/v3.13.16 (CPython and Android build materials)
- https://pypi.org/project/yt-dlp/2026.11.23/ and https://github.com/yt-dlp/yt-dlp/tree/2026.11.23

Actual packaged target/native support library versions, CA trust evidence, source correspondence and applicable notice obligations require inspection of exact artifacts; do not infer full license clearance from MIT or a version declaration. CI logs record static build and alignment results, not device execution. A negative alignment check is a blocker. No binary artifact publication.

Local gate 2 (only after gate 1 review, on owner's existing ARM64 Android device, no recipient install):
```sh
./gradlew -p runtime-poc :probe:connectedDebugAndroidTest
```
The probe and test app have separate IDs from Ekztract. Do not uninstall/clear the existing Ekztract application. The instrumentation test exercises only synthetic data. Actual existing provider support and production integration require separate acceptance. 

## M5D.3 local provider feasibility

Debug-only INTERNET permission and private worker command. The offline test still runs unchanged; the provider test skips without explicit local arguments. Use one authorized, public, small, canonical HTTPS video URL per invocation; no accounts, cookies, private content or sensitive links. Do not put URLs in GitHub, CI or reports. Prefer owner-controlled test content. Run on the existing ARM64 Galaxy A16 only, with no overlapping probe session. For example, with shell variable URL set locally:

```sh
./gradlew -p runtime-poc :probe:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=io.github.syrisekzd.ekztract.runtimeprobe.WorkerTest#authorizedProviderVideo \
  -Pandroid.testInstrumentationRunnerArguments.provider=facebook \
  "-Pandroid.testInstrumentationRunnerArguments.providerUrl=$URL"
```

Repeat for instagram, tiktok, x. Do not enable verbose Gradle/ADB logs for URLs. The probe deliberately uses HTTPS-only same-provider redirect preflight (stricter subset of production input), fixed options matching the existing one-video engine, no JS runtime/FFmpeg/cookies/updaters or proxy, private cache folder and worker watchdog (120s, 100 MB, 64 MB reserve). DNS preflight does not constrain subsequent extractor DNS/requests. Report failures as limitations, not proof a provider requires login. Android validates the output's video track and duration, cleans only its own test files after terminal/death evidence. Logcat tag EkztractRuntimeProbe reports provider label, bytes, OpenSSL version and CA count, not URL. No publication to Gallery or real transfer-cancel coverage claimed. The synthetic cancel test is separate. No network tests run in CI and no APKs uploaded. This is a feasibility harness, not production authorization or release clearance.

## M5D.3-R2 format regression

R1 diagnosed audio-only MP3 selection (vcodec=none, acodec=mp3). The pinned yt-dlp selector can fall back to single-track formats when incomplete_formats is true. The corrected transfer selector explicitly requires both codecs and prefers MP4. The metadata phase records only a combined-format count and rejects zero known combined formats before downloading; post-transfer codec and Android video-track checks remain. The offline regression runs against actual pinned yt-dlp format-selection code, not providers. For the same authorized TikTok fixture, report whether combined formats are offered and whether the corrected transfer passes or returns NoCombinedVideoFormat. If unsupported, do not bypass the check. The earlier three platform passes are historical; because selection is shared, repeat their small smoke fixtures after TikTok is resolved before production acceptance. No runtime dependency changes, no production integration or redistribution.

## M5D.3-R3 unknown codec correction

R2 was rejected after local tests: all four fixtures had zero explicitly known combined formats. Facebook reported eight explicitly video-only formats, one audio-only, two MP4s with unspecified codecs. Missing metadata is not absence. R3 uses yt-dlp's unknown-inclusive !=?none filters, counts potentially combined formats separately from known combined, and rejects explicit absence both before and after transfer. Android must detect BOTH actual video and audio tracks plus positive duration before acceptance, regardless of reported codec metadata. The offline regression reproduces the R2 selector failure on a synthetic Facebook-like mix, covers missing/partial codec fields and preserves audio-only rejection. Retest same three earlier passing fixtures and the original TikTok fixture; if original TikTok has no eligible format, one alternative owner-authorized canonical TikTok video is allowed. No automatic retry, merging of tracks, extra dependencies, or production changes. Do not treat unsupported fixture as platform-wide failure or acceptance.

# EKZ-M5-RUNTIME-POC-001 — isolated experiment, never a release

This standalone Gradle project is not included by Ekztract's root settings and has a distinct application ID. No network permission, exported service, real media, APK uploads or changes to the production application. Do not merge this experiment into main or distribute its APK. Use source-only public evidence until the separate compliance gate is cleared.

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

# M5 integrated artifact release evidence

**Status: NO-GO for distribution.** This page covers the accepted, locally tested **debug** APK. Historical M1–M4 runtime findings and the former PR #12 assessment are preserved in [history](history/). S08's independent security disposition and S00's release decision are pending. This page does not describe a signed release APK.

## Identity and reused receipts

| Boundary | Receipt |
| --- | --- |
| Accepted main | `8b49ca8800c6d80dde891a28b07895570d36638e`, tree `5ed16af3a6bef2970291d4bd213f45828b9c9063`, matching accepted PR #14 candidate `d21f2246a4b7001d52f5e9c6a6954e5138547e9b` |
| S06 local debug APK | SHA-256 `a7f2a96de4765e2be209514dc84386a4e8e7604be28d7d3f6c08c6fa490e17e5`; [S06 local inventory disposition](https://github.com/Syris-EkzD/Ekztract/issues/10#issuecomment-7273894601); temporary manifest `/tmp/ekztract-m5-final-inventory-evidence/manifest.json` (SHA-256 `2dfcaf4366a549a9072f0f26c816e19f30ec3d573d0d4dec40fcb470efa86dfd`) |
| Postmerge CI | [Run 46385488428](https://github.com/Syris-EkzD/Ekztract/actions/runs/46385488428) completed successfully on accepted main; its separate CI APK SHA-256 was `14e40178403581393bd2d04ae76716e0c85b2809d47e69a263cd2f1c98924202`. Do not treat it as the local debug APK |
| Device QA | [S00 disposition](https://github.com/Syris-EkzD/Ekztract/issues/10#issuecomment-7273436524): bounded Facebook, Instagram and X completion and cancellation evidence; ordinary integrated TikTok, recipient clean install and other noted cases remain unverified |

The S06 read-only inventory is reused here; no APK rebuild or device QA repeat was needed for documentation.

## Actual packaged components

The local APK contains five DEX files and one ARM64 ABI. It has **68 ELFs**: ten top-level shared libraries, 12 bootstrap extensions and 46 standard-library extensions. The top-level libraries are `libandroidx.graphics.path.so`, `libchaquopy_java.so`, `libcrypto_{chaquopy,python}.so`, `libpython3{,.13}.so`, `libsqlite3_{chaquopy,python}.so` and `libssl_{chaquopy,python}.so`. S06 matched eight of the Python/OpenSSL/SQLite libraries and 11 bootstrap extensions byte-for-byte to Chaquopy target `3.13.16-0` ARM64 archive (SHA-256 `fae8cfd4d3910b6f978b22279fe820c0c6ba49d0ea20f7b106aa6130f1c8f355`). The packaged `java/chaquopy.so` matched the Chaquopy 17.2.0 artifact exactly; stripped `libchaquopy_java.so` matched the cached artifact by ELF build ID.

The Python archives contain CPython 3.13.16 standard library, Chaquopy 17.2.0 bootstrap, yt-dlp 2026.11.23 wheel, pyelftools 0.26 and `pkg_resources` with seven observed vendor groups derived from setuptools 68.2.2. The accepted debug/release JVM graphs include Jackson Core/Databind 2.21.7 and Annotations 2.21; APK metadata also identifies AndroidX/Compose, Kotlin and coroutines. The Compose BOM, Gradle wrapper and test dependencies are build inputs, not APK payloads.

The packaged OpenSSL library identifies itself as **3.5.9**. [CPython v3.13.16's Android build script](https://github.com/python/cpython/blob/v3.13.16/Android/android.py) pins BeeWare bzip2 1.0.8-3, libffi 3.4.4-3, OpenSSL 3.5.9-0, SQLite 3.53.4-0 and xz 5.4.6-1. [Chaquopy's Python build](https://github.com/chaquo/chaquopy/blob/17.2.0/target/python/build.sh) applies a mimalloc patch and invokes that Android path for 3.13. This is versioned source/build correlation plus published-target binary matching, not a reproduced build.

The embedded `assets/chaquopy/cacert.pem` is 235,863 bytes, SHA-256 `2ef52ad56b4803e264045c915e55c236cbfa045b84b81efefc218a19eb44bd2b`, with **118 certificates**. It matches both Chaquopy 17.2.0's plugin resource byte-for-byte and [certifi 2026.10.23's tagged file](https://github.com/certifi/python-certifi/blob/2026.10.23/certifi/cacert.pem) by Git blob ID `7b1cc2d81b6a3ae341aeb34225a0bb03842c53c6`. This identifies the CA data; TLS security disposition remains with S08.

The old youtubedl-android wrapper, Commons IO/Compress/Codec/Lang classes, raw `ytdlp.bin`, Mutagen, PyCryptodomex, QuickJS executable and FFmpeg/FFprobe/aria2c executables were absent from the S06 APK inspection. yt-dlp still has Python adapter modules with ffmpeg/quickjs names. No `setuptools/package_index.py` was packaged, so the two PackageIndex CVEs identified by S00 do not apply to that omitted implementation; this is no blanket verdict on vendored code.

## Notices, source and remaining gates

The [current notice index](../THIRD_PARTY_NOTICES.md) and [versioned text collection](../licenses/upstream/README.md) cover known applicable GPL/Apache/MIT/PSF/Unlicense/public-domain/MPL and parser-specific material. The [source delivery plan](M5-SOURCE-DELIVERY.md) identifies exact refs, producing scripts and patches, intended bundle contents, and release-time verification. These documents do not themselves form a complete corresponding-source archive.

Material compliance work still open: assemble and hash all preferred-source archives and Maven sources; check for any omitted notice/copyright material; validate the complete bundle against the **signed** APK and provide equivalent recipient access. Chaquopy's tagged source supplies the vendored jaraco snapshot; see [source delivery](M5-SOURCE-DELIVERY.md). S08 must dispose of post-3.13.16 CPython and OpenSSL security findings before S00 decides release readiness. Signing, recipient clean install, distribution and merge remain separate gates.

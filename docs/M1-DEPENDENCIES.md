# M1 extractor and native compatibility evidence

Checked locally on 2026-11-28 for the owner's **4 KB-page arm64 device test**. This is not release clearance.

## Decision

Pin `io.github.junkfood02.youtubedl-android:library:0.18.1` for one single-file video download. [0.18.1](https://github.com/yausername/youtubedl-android/releases/tag/0.18.1) and 0.18.0 are prereleases; the earlier 0.17.4 is also marked prerelease. The tested device initialized the bundled Python/yt-dlp runtime and downloaded the authorized Facebook fixture. A runtime warning identified yt-dlp `2025.11.12`. The app never calls the updater. No provider-wide compatibility is inferred.

FFmpeg is **assessed but not included** in the M1 APK. The tested `best[ext=mp4]/best` single-file path worked without it. FFmpeg 0.18.1 adds an unresolved 16 KB page crash risk and a large native license inventory for functionality M1 did not need. Adding FFmpeg for separate audio/video merge or transcoding needs a compatible upstream artifact, full license/source review, and an owner decision if patching or replacement becomes necessary. The [upstream defect](https://github.com/yausername/youtubedl-android/issues/365) remains open at this check.

## Artifact inspection

Published Maven Central AAR SHA-256 values:

| Artifact | SHA-256 |
|---|---|
| `library:0.18.1` | `579b5fb480892b1abc2b218c2089699d52759cc8d7ba256bf876453f0365faef` |
| `ffmpeg:0.18.1` | `0a87ffa6cf912b0fe76c1a99b9107f543ee2f247935fae2c71f0822eb7bc5f49` |
| `library:0.18.0` | `ff99bed3eca6b1378c34d01cab160b7c267a77d77d44ab2c93092051e14308da` |
| `ffmpeg:0.18.0` | `0a87ffa6cf912b0fe76c1a99b9107f543ee2f247935fae2c71f0822eb7bc5f49` |

Both AAR families contain `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64` top-level binaries. We extracted each `.zip.so` and checked every nested ELF `PT_LOAD` `p_align` with `readelf -lW`:

| Artifact / ABI | Nested ELF result | Top-level ELF result |
|---|---|---|
| `library:0.18.1` arm64-v8a | 126/126 at 16 KB | 3/3 at 16 KB |
| `library:0.18.1` x86_64 | 126/126 at 16 KB | 3/3 at 16 KB |
| `library:0.18.1` armeabi-v7a, x86 | 126/126 per ABI at 4 KB | 3/3 per ABI at 4 KB |
| `ffmpeg:0.18.1` arm64-v8a, x86_64 | 80/85 per ABI at 16 KB; five WebP libraries at 4 KB | 3/3 per ABI at 16 KB |
| `ffmpeg:0.18.1` armeabi-v7a, x86 | 85/85 per ABI at 4 KB | 3/3 per ABI at 4 KB |

The five defective 64-bit FFmpeg files within `libffmpeg.zip.so` are `libsharpyuv.so`, `libwebp.so`, `libwebpdecoder.so`, `libwebpdemux.so`, and `libwebpmux.so`. `ffmpeg:0.18.0` has the identical published AAR hash. The M1 app packages only `arm64-v8a`. This does not establish 16 KB runtime acceptance, which requires a 16 KB device or emulator.

## Licensing and distribution boundary

The published `library` and `common` POMs declare GPL-3.0; the owner approved `GPL-3.0-or-later` for Ekztract. The resolved runtime also adds AndroidX AppCompat/Core, Jackson 2.11.1, and Commons IO 2.5 (Apache-2.0). The library bundles Python, yt-dlp, QuickJS, OpenSSL, and Python packages in native ZIP payloads; the AAR and nested ZIP contain **no license or notice files**. A complete component/version/license/source inventory has not been established from the binary. Public APK distribution is therefore **not cleared**. Before distribution, provide complete notices and corresponding source for GPL-covered components, review all bundled native/Python license obligations and security status, and verify the exact release APK. The M1 APK is local test evidence only.

## Security and execution limits

The app validates a single HTTP(S) URL, checks the initial host's DNS results and each observed HTTP redirect, and rejects known private/local addresses. yt-dlp can make additional extractor requests and DNS can change between preflight and execution; this is **not** a complete SSRF guarantee for arbitrary untrusted links. The test UI is for owner-authorized links. R1 checks one resolved video with bounded flat metadata before media download and rejects playlist entries again at the yt-dlp download boundary. A provider could change results between those checks, so this is not a general extractor guarantee. `--max-filesize 100M` and a post-download 100 MB check bound accepted output, but unknown-length streams may consume more disk before yt-dlp stops. Failed/canceled work is removed when deletion succeeds; the UI reports deletion failure. Successful output remains a temporary app-private cache file, cleaned on an in-process next download or platform eviction; process death may leave old cache files. Production background work, share intake, and gallery publication belong to M2.

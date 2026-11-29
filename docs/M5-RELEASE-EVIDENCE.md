# M5 ARM64 runtime release evidence and outstanding materials

Status: **NO-GO for distribution**. Reuse S01/S02/S05 evidence recorded in [Issue #10](https://github.com/Syris-EkzD/Ekztract/issues/10). This is a release-preparation inventory, not a complete corresponding-source package or legal clearance. Historical M4 binary observations are not observations of a future release APK.

| Component | Version / evidence | License/source lead | Remaining requirement |
| --- | --- | --- | --- |
| Ekztract | GPL-3.0-or-later, exact release revision pending | Repository LICENSE and build files | Provide exact release source and relevant scripts |
| Wrapper library/common | 0.18.1, tag commit d725d5c9a18c3a99a13ee0308bf78275dc310760 | [GPL-3.0 source](https://github.com/yausername/youtubedl-android/tree/0.18.1) | Matching covered build/install materials, including runtime integration |
| Mutagen | 1.47.0, S02 archive and hash-matched upstream evidence | [GPL-2.0-or-later source](https://pypi.org/project/mutagen/1.47.0/) | Confirm actual shipped files and include applicable source/install materials |
| yt-dlp | 2026.11.23 replacement, SHA-256 e8665ed64d6b9172773e812f891fb707a0cb1ee8d9ef4fc1acb00cabee4c5256 | [Pinned source/licensing](https://github.com/yt-dlp/yt-dlp/tree/2026.11.23) | Include applicable ISC/MIT notices and bundled component materials |
| CPython | 3.12.11, hash-matched upstream analysis | [PSF and bundled licenses](https://docs.python.org/3.12/license.html), [source release](https://www.python.org/downloads/release/python-31211/) | Identify modifications, applicable licenses and patch/security status |
| QuickJS | 2025-04-26, hash-matched upstream analysis | [MIT source/license](https://bellard.org/quickjs/) | Matching source/patches where required, notices and security assessment |
| OpenSSL | 3.5 ABI suggested, exact patch unknown | [Apache-2.0 source/license](https://github.com/openssl/openssl) | Exact patch/version or equivalent defensible evidence; applicable notices |
| PyCryptodomex | 3.23.0, S02 archive | [Versioned source](https://pypi.org/project/pycryptodomex/3.23.0/) | Applicable BSD/public-domain and other notices; compiled extension evidence |
| CA trust | 146 certificates; SHA-256 f290e6acaf904a4121424ca3ebdd70652780707e28e8af999221786b86bb1975 (S02) | Origin unknown | Establish matching CA source and trust behavior/freshness |
| Native support libraries / launcher | Partial S02 inventory | Unresolved | Complete component-specific source/license/security disposition |
| JVM libraries | CI dependency graph and THIRD_PARTY_NOTICES.md | Applicable Apache-2.0 and other licenses | Resolve exact final release graph; collect actual applicable LICENSE/NOTICE texts |

FFmpeg, FFprobe, aria2c and the obsolete original yt-dlp resource are absent from the inspected M4 APK. Do not expand scope to them or excluded ABIs. Verify absence in the final artifact.

## Remaining upstream questions

[Upstream #363](https://github.com/yausername/youtubedl-android/issues/363) already documents missing producing-build information. Its single contributor response does not resolve 0.18.1; PR #361 is not a verified replacement. The tagged build guide describes older Python and Mutagen versions. The ARM64 wrapper/native launcher source and relevant modifications/build/install scripts, plus actual runtime license/NOTICE materials and version/patch/CA bundle records, remain material gaps. Ask only for materials needed for the actual packaged ARM64 components, not historical CI logs or byte-for-byte reproducibility. No upstream correspondence sent by this work.

Under [GPLv3 sections 1 and 6](https://www.gnu.org/licenses/gpl-3.0.en.html), determine the complete applicable corresponding source and delivery method before conveying object code; permissively licensed components retain their own terms and may also fall within applicable corresponding-source scope. A link to a repository containing prebuilt binaries is not sufficient on its own. No downstream redistribution restriction. Collect exact source, applicable modifications, build/install scripts, full applicable license/copyright/NOTICE texts and matching component manifest before release.

## Security and final acceptance

CVE-2020-36518 is addressed by the reviewed Jackson candidate at parser/dependency boundaries; Commons upgrades are candidate changes pending CI and clean runtime initialization. Neither changes the embedded runtime. Material unresolved concerns: native Python/QuickJS patch applicability, OpenSSL/CA trust identity, support libraries, residual extractor network and subprocess buffering behavior. Document bounded residual risks and obtain owner acceptance; no waiver of applicable licensing obligations. Final build/recipient smoke includes initial runtime extraction, authorized single-video download, Gallery open, cancellation/cleanup, exact APK identity and signature. No new UI, backend, runtime architecture or additional providers. No signing or distribution authorized. Public debug APK artifact containment is separate from license clearance; deleting artifacts cannot recall downloaded copies.

## M5D.4 replacement candidate

Owner-approved replacement from protected main; M1–M2 wrapper inventory above is historical, not a description of this candidate. Source-only feasibility PR #13 established representative audio/video track detection across all four platforms and worker process cancellation/recovery with synthetic fixtures. This candidate removes the wrapper, its archive dependencies and the raw extractor binary; uses Chaquopy 17.2.0, target Python 3.13.16-0, pinned yt-dlp 2026.11.23 wheel, and preserves the bounded Jackson validator. Exact target/native dependencies, applicable source/build inputs, license materials, CA trust, security advisories and release APK still require verification. The existing legacy runtime cache is not executed or automatically deleted. The private worker shares the app UID, not a security sandbox; URL preflight does not control all extractor requests. Cancellation requires confirmed worker death before deleting its directory; interrupted or unconfirmed cleanup is fenced by a cross-process writer lock during subsequent recovery. Device acceptance must include actual transfer cancellation and successor, app share flow, gallery playback, denied unsupported fixture and exact candidate APK. Offline worker tests do not prove live cancellation or process-death recovery. No release, merge or signing clearance.

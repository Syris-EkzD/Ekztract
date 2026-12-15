# Ekztract engineering instructions

## Authority and workflow

Follow the owner-approved scope and repository rules. Use the [WhiteTree development workflow](https://github.com/Syris-EkzD/WhiteTree-Archives/blob/main/workflow/development.md) and relevant [Armory skills](https://github.com/Syris-EkzD/WhiteTree-Armory). Read the actual source before relying on it. Apply the adopted [WhiteTree engineering standards](https://github.com/Syris-EkzD/WhiteTree-Archives/blob/main/standards/engineering.md) and [quality assurance standards](https://github.com/Syris-EkzD/WhiteTree-Archives/blob/main/standards/quality-assurance.md) within their applicable scope.

Use feature branches and reviewable PRs after the explicitly authorized initial bootstrap. Respect protected main, required checks, and merge approval. Use Conventional Commits with headers at most 50 characters. Never invent approvals or bypass checks. Verify live refs and instructions before modifying an existing remote. Do not expose secrets, private URLs or signing credentials.

## Scope and architecture

Single-module native Kotlin Android application with Compose, Material 3, Gradle Kotlin DSL and coroutines. No backend, account, telemetry, database, DI framework or multi-module architecture without owner approval. Use existing Android platform APIs before adding dependencies. Treat proposed SDK and library versions as candidates until verified. Preserve the local-first boundary.

Validate untrusted share intents and input URLs. Accept only a single supported HTTPS media URL on the default port or port 443; reject malformed, local/private network targets and unsupported inputs, including unsafe redirects and HTTP downgrades. Preserve HTTPS-only extractor request enforcement and document residual DNS and worker-isolation limitations. Never expose arbitrary command-line options or interpolate input into shell commands. Use argument APIs. Keep temporary files app-private; publish only completed, playable media via MediaStore. Bound resource use and support cancellation, honest error states and partial-file cleanup. Do not add DRM bypass, credential extraction, private-content access or automated extractor updates in MVP.

## Verification

Run focused unit tests, lint and debug builds. Report exact revision, commands, outcomes and limitations. Build success is not device acceptance; mocked downloads are not live platform support. Test on the owner's Android device with authorized content. Do not claim tests or checks passed unless evidence exists. Use the [lean-engineering](https://github.com/Syris-EkzD/WhiteTree-Armory/blob/main/skills/lean-engineering/SKILL.md) and [issue-implementation](https://github.com/Syris-EkzD/WhiteTree-Armory/blob/main/skills/issue-implementation/SKILL.md) guides when appropriate.

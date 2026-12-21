# NightListen development status

Last updated: 2026-12-21

This file records verified repository changes separately from work that remains planned or unverified.

## Repository safety

- Development repository: `eliaselo/NightListen`
- Active development branch: `nightlisten-rebrand`
- Repository default branch: `pipe`
- Rule: keep NightListen work on `nightlisten-rebrand`; do not rewrite or merge into `pipe` without explicit review and approval.

## Completed source/configuration changes

The following changes are present in the development branch history:

- Android application ID changed to `com.elajazz.nightlisten`.
- User-visible application label and selected build labels changed to NightListen.
- Gradle root project name changed to NightListen.
- NightListen README added; the inherited WizeStream README retained under `docs/` for reference.
- Launcher adaptive foreground and monochrome vector artwork changed to a NightListen crescent-and-waveform mark.
- Launcher background colors changed to the NightListen midnight palette.
- In-app update repository endpoint points to the NightListen GitHub releases API.
- Expected APK release asset name in the updater changed to the NightListen naming convention.
- Updater tests updated for the NightListen endpoint and asset naming.
- CI workflow updated with the development branch trigger and debug package/label assertions.
- Fastlane English store title and full description rebranded.

## Important inherited behavior found in source

The source contains a Media3-based player service and a sleep-timer controller. The sleep-timer implementation includes duration, end-of-current-item, end-of-queue, and fade-out paths. These are source-level findings only; they do not prove that all paths work in a NightListen APK or on a physical Samsung device.

The codebase also includes many inherited subsystems (extractors, downloads, local media, playlists, history, sync, plugins and Android Auto integration). Each user-facing subsystem must be checked before it is represented as a verified NightListen feature.

## Not yet verified

As of this update, no GitHub Actions run is visible for `nightlisten-rebrand`. Therefore the following must not be reported as successful:

- Clean debug APK build
- Lint and JVM test suite on the NightListen branch
- Android instrumented tests
- APK installation on a physical device
- Background playback and lock-screen controls on Samsung Galaxy A07
- Overnight sleep-timer behavior and battery impact
- Release signing, reproducibility, and distribution

## Known follow-up work

1. Trigger and inspect CI for the active branch; diagnose any build, test, or workflow failures.
2. Review all user-visible inherited WizeStream references and replace only those that should become NightListen branding.
3. Replace remaining inherited launcher raster assets and TV banner assets with original NightListen artwork.
4. Review release workflow identity checks, asset names, signing configuration, and distribution destination before enabling releases. Do not reuse upstream signing keys or secrets.
5. Review privacy disclosures and manifest permissions against actual NightListen functionality.
6. Establish a physical-device test checklist for installation, playback, background playback, notifications, timer, audio focus, and battery use.
7. Implement and test new music-learning features such as A–B repeat and pitch/key adjustment as separate, scoped engineering tasks.

## Completion criteria

NightListen is not release-ready until:

- The debug build and required automated checks pass on the active branch.
- Package identity and app branding are consistent.
- High-priority user-visible features have been exercised on a real Android device.
- Security, privacy, permissions, licensing, and release signing have been reviewed.
- Known critical defects are fixed or explicitly documented.
- The APK artifact is available, its checksum and signing identity are verified, and installation is confirmed.

Do not use "complete", "tested", or "ready" for a feature unless the evidence is recorded here.

- 2026-12-21: Updated dependency repository routing so all `com.github.*` coordinates resolve exclusively from JitPack. This prevents GitHub-hosted Maven coordinates from being queried against Maven Central; the next CI run must verify the change.

# Codex engineering handoff — NightListen

**Repository:** https://github.com/eliaselo/NightListen
**Working branch:** `nightlisten-rebrand`
**Default branch:** `pipe` — do not modify it.
**Handoff base commit:** `f66736e04670b257f77538ebf56db061401f72cb`
**Target device:** Samsung Galaxy A07 (Android)
**Objective:** finish a reliable, installable NightListen Android debug APK, with build/test evidence. Do not publish a release.

## Read first
1. `AGENTS.md`
2. `docs/DEVELOPMENT_STATUS.md`
3. `docs/ARCHITECTURE.md`
4. `BUILDING.md`
5. `UPSTREAM.md`

## Current state
- NightListen is a downstream rebrand/fork of WizeStream. The Android source namespace remains `org.schabi.newpipe` intentionally to reduce migration risk.
- Debug application ID is intended to be `com.elajazz.nightlisten.debug`; visible app label is NightListen Debug.
- NightListen launcher vectors and Midnight Luxury theme configuration have been added.
- The update repository points to the NightListen GitHub releases API.
- A dedicated debug build workflow and branch-aware CI exist.
- The release workflow is still upstream-oriented and must not be used or enabled for publishing.
- No verified APK is currently available. The most recent CI runs on 2026-12-21 failed during Java compilation; do not treat them as successful.

## Immediate, confirmed compile failures
Latest runs:
- NightListen Debug Build: https://github.com/eliaselo/NightListen/actions/runs/50776786539
- CI: https://github.com/eliaselo/NightListen/actions/runs/50776786601

Both failed at `:app:compileDebugJavaWithJavac` with unresolved Android drawable references:
1. `app/src/main/java/us/shandian/giga/ui/adapter/MissionAdapter.java:797`
2. `app/src/main/java/org/schabi/newpipe/RouterActivity.java:1072`

Both still call:
```java
R.drawable.ic_wizestream_triangle_white
```
The earlier broad replacement missed these two call sites. Find the correct existing NightListen notification drawable and update both references, or restore a properly licensed compatible drawable under a NightListen-appropriate name. Do not simply add a broken or empty resource. Then search the entire repository for all references to removed WizeStream drawable resources and verify each resource reference resolves.

The same runs also show two Gradle cache entries restored/saved as zero because the Gradle setup action uses read-only caching on non-default branches. This is a performance issue, not the current compiler failure. Consider a safe branch cache strategy only after fixing compilation; do not move work onto `pipe` just to populate cache.

## Execution plan
1. Check out `nightlisten-rebrand` and confirm the base/current HEAD before edits.
2. Reproduce the current compile errors with the project Gradle wrapper.
3. Fix the two unresolved drawable references above and scan all source/resource/XML/manifest references for removed branding resources.
4. Run `./gradlew assembleDebug`.
5. Run `./gradlew lintDebug testDebugUnitTest` and fix failures without deleting tests or suppressing meaningful warnings.
6. Review package ID, app label, launcher icon across densities, theme default, notification icons, update endpoint, and backup/restore identity.
7. Check for user-facing WizeStream strings and URLs. Preserve attribution and technical identifiers where changing them would break compatibility.
8. Ensure the APK build workflow uploads a debug APK and SHA-256 checksum. Verify the APK's package ID and label from the actual APK.
9. Review the resulting diff for unrelated changes and commit only to `nightlisten-rebrand`.
10. Provide a concise report with commit SHA, exact build/test results, artifact link, checksum, and remaining limitations.

## Product scope — do not silently drop
Preserve and verify the inherited core capabilities: supported streaming sources, audio-only Listen mode, background playback/lock-screen controls, downloads, playlists/history/favourites, playback speed, pitch adjustment, sleep timer, Android Auto and player notifications where supported by the upstream implementation.

The intended listening/learning roadmap also includes A–B repeat and loop practice. Before claiming these are complete, trace the implementation and add tests. Do not assume an upstream setting label means the feature is fully wired.

## Important constraints
- Do not use upstream WizeStream signing secrets or release workflow.
- Do not create a public release or publish to an app store.
- Do not claim Samsung A07 compatibility has been physically verified unless the APK is installed and tested on that device.
- Do not mark the project complete while build, lint, or unit tests are failing.
- Prefer a debug APK first. Release signing and distribution can be handled separately after owner approval.

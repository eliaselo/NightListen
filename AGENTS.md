# Agent instructions for NightListen

## Repository safety
- Work only on `nightlisten-rebrand` unless the owner explicitly directs otherwise.
- Never commit to, force-push, reset, or merge into the default `pipe` branch.
- Do not modify the upstream `wizdom13/WizeStream` repository.
- Keep changes small, reviewable, and committed with clear messages.
- Preserve GPL and third-party attribution. Do not copy assets or code from unrelated prototypes without checking licences.

## Definition of done
Do not report the project as finished until all of these are verified:
1. `./gradlew assembleDebug` succeeds from a clean checkout.
2. `./gradlew lintDebug testDebugUnitTest` succeeds, or every remaining failure is explicitly documented with evidence.
3. The produced APK package/application identity is `com.elajazz.nightlisten.debug` for debug builds and its visible label is NightListen Debug.
4. The APK is attached as a downloadable build artifact and a SHA-256 checksum is recorded.
5. The release workflow is not used to publish or sign with upstream WizeStream credentials.
6. The app is installed and smoke-tested on a physical Samsung Galaxy A07 before claiming device verification. If no device is available, say so clearly.

## Engineering rules
- Inspect the full compiler output before changing code. Fix root causes rather than suppressing errors.
- Search the entire repository for obsolete resource references after branding changes. Android resources are compile-time symbols; every reference must resolve.
- Do not remove working playback, downloads, media session, sleep timer, or settings features merely to get a build green.
- Keep the inherited namespace `org.schabi.newpipe` until a complete package/manifest/resource migration is proven safe.
- Never add fake controls or claim A–B repeat, pitch shift, background playback, or other capabilities without tracing and testing the implementation.
- Use the existing Gradle wrapper and project-pinned toolchain. Avoid unrelated dependency upgrades.
- Do not expose secrets, signing material, tokens, or private credentials in logs or commits.

## Required final report
Report exact commit SHA, commands run, build/test outcomes, artifact URL and checksum, known limitations, and whether physical-device testing was completed. Distinguish implemented, built, tested, and released.

# NightListen — engineering handover and migration plan

## Project direction

NightListen is being developed as an independent Android media application on a maintained fork of the existing WizeStream/NewPipe-derived codebase. The existing upstream-derived implementation and GPL-3.0-or-later notices must be preserved.

## Product architecture

- Keep the existing Android application and Media3 playback stack as the baseline.
- Retain background playback, media-session integration, local media access, playlists and supported downloads.
- Keep streaming providers modular. Provider behavior must comply with each service's terms, technical access controls and applicable law. Do not implement protected-stream extraction or bypasses for services that prohibit them.
- Treat local audio playback as a first-class, independently testable capability.
- Preserve existing user data and migration compatibility when changing application identity or package ID.

## Migration stages

1. **Identity audit:** locate application ID, namespace, package references, app labels, launcher assets, notification labels, build constants, signing and release metadata.
2. **Brand migration:** update visible WizeStream branding and create NightListen launcher assets. Keep upstream attribution and license notices.
3. **Build baseline:** run Gradle configuration, unit tests, lint and debug APK build. Record exact failures and environment requirements.
4. **Playback audit:** test local audio, queue, MediaSession, notification controls, Bluetooth/headset controls, audio focus, interruption recovery, background lifecycle and Android version compatibility.
5. **Provider audit:** document each service's supported behavior and remove or disable integrations that are not compliant or cannot be maintained.
6. **Release engineering:** define package ID, versioning, signing, release ABI, reproducible build and update/migration policy before publishing.

## Guardrails

- Do not overwrite the original `pipe` branch during development.
- The package ID is now `com.nightlisten.player`. Do not attempt an in-place update or data migration from the former WizeStream package `org.wisso.newpipematerial`.
- Do not claim a successful build or test until CI or a local Android toolchain has produced verifiable results.
- Do not publish a release or merge the working branch without explicit approval. The NightListen release workflow requires a NightListen signing keystore and credentials stored as repository secrets.
- Keep secrets, signing keys and credentials out of Git.

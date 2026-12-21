# Building NightListen

This guide describes how to build the NightListen downstream Android fork. The repository currently retains parts of the upstream WizeStream/NewPipe build system; keep upstream copyright notices and licensing headers intact.

## Toolchain

The current Gradle configuration specifies:

- JDK 21
- Android SDK platform 37.0
- Android Build Tools 36.1.0
- Android NDK 28.2.13676358
- Android Gradle Plugin 9.2.1 (declared in the root settings plugin block)

Install the Android SDK components if they are not already available:

```bash
sdkmanager "platforms;android-37.0" "build-tools;36.1.0" "ndk;28.2.13676358"
```

Accept the Android SDK licences before building. The Gradle wrapper is the repository's build entry point.

## Get the NightListen source

```bash
git clone https://github.com/eliaselo/NightListen.git
cd NightListen
git switch nightlisten-rebrand
```

The `pipe` branch is the repository's default branch and is not the NightListen development branch. Do not commit NightListen work directly to `pipe`.

## Build a debug APK

```bash
scripts/build.sh debug
```

This runs a clean debug build, Android lint, and JVM unit tests. The debug application ID is `com.elajazz.nightlisten.debug`; its launcher label is `NightListen Debug`.

The expected APK output is under:

```
app/build/outputs/apk/debug/
```

Do not distribute a debug APK as a production release. Debug builds use a development signing key and have a distinct application ID.

## Other checks

Run the repository's style checks:

```bash
scripts/build.sh checkstyle
```

Run connected Android tests on a configured device or emulator:

```bash
scripts/build.sh connected
```

Run the release reproducibility pipeline only after the release workflow, versioning, signing configuration, and release identity checks have been reviewed for NightListen:

```bash
scripts/build.sh release
```

A successful local command is not a substitute for checking the generated APK's package name, version, signature, ABI contents, and installation/playback behavior on a real device.

## Signing and release safety

The inherited Gradle build still recognises legacy WizeStream/NewPipe Material environment-variable names for compatibility. This is temporary technical debt, not a request to reuse another project's signing key.

Never copy upstream signing credentials or secrets. NightListen must use a key controlled by its owner. Do not publish a release until the release workflow has been adapted and reviewed for the NightListen repository, release asset naming, signing, and distribution destination.

## Troubleshooting

- Confirm `java -version` reports JDK 21.
- Confirm the SDK platform, Build Tools, and NDK versions above are installed.
- Check that Android SDK licences have been accepted.
- Use the Gradle wrapper supplied in this repository rather than a separately installed Gradle version.
- Keep generated build outputs out of Git; the repository's ignore rules should exclude them.
- If a build fails, preserve the complete Gradle error and failing task so the cause can be diagnosed rather than masking it with unrelated changes.

## Project-specific references

- [Architecture overview](docs/ARCHITECTURE.md)
- [Development status and verification record](docs/DEVELOPMENT_STATUS.md)
- [Upstream and licensing notes](UPSTREAM.md)

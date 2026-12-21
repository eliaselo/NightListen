# NightListen architecture overview

## Purpose and scope

NightListen is a native Android application derived from WizeStream/NewPipe. The initial engineering priority is to preserve and verify the inherited media, service, and data foundations while establishing a separate NightListen application identity. This document is a source-tree map, not a claim that every inherited feature has passed NightListen-specific testing.

## Build and application identity

- Android application ID: `com.elajazz.nightlisten`
- Source namespace: `org.schabi.newpipe` (retained for compatibility during the initial fork)
- Main Android module: `:app`
- Build configuration: root Gradle files, `buildSrc/`, `gradle/`, and `app/build.gradle.kts`
- Shared build entry point: `scripts/build.sh`

Keep package identity, version metadata, updater endpoints, CI assertions, and release asset names consistent. Do not change the source namespace as part of routine branding edits.

## Main source areas

Production code is primarily under `app/src/main/java/org/schabi/newpipe/`.

| Area | Responsibility |
|---|---|
| `player/` | Playback orchestration, player service, media session, notifications, queue and playback UI |
| `player/helper/` | Playback helpers, including sleep-timer primitives |
| `local/` | Local library features such as history, playlists, subscriptions and local media |
| `extractor/` | Service and media extraction implementations |
| `download/` and `us/shandian/giga/` | Download workflows and download service |
| `settings/` | User preferences and settings screens |
| `database/` | Room database entities, DAOs, migrations and persistence |
| `sync/` | Device and profile synchronisation |
| `plugin/` | Plugin APIs, loading and compatibility infrastructure |
| `fragments/` and `views/` | Main screens and reusable UI components |
| `network/` | Network configuration and request-related code |
| `themes/` | Theme and appearance infrastructure |
| `update/` | Release metadata and in-app update checking |

The codebase is large and has inherited package names. Organise future NightListen-specific additions by clear responsibility, but avoid broad package moves until dependency boundaries and migration costs have been mapped.

## Playback and background service

The Android manifest declares `.player.PlayerService` as a Media3 `MediaLibraryService` with the media-playback foreground-service type. The service integrates an ExoPlayer instance, media session, media browser, and notification-facing playback controls.

Important files include:

- `player/PlayerService.java`
- `player/Player.java`
- `player/mediabrowser/`
- `player/mediasession/`
- `player/notification/`

Changes to playback lifecycle, service startup, media-session commands, notification actions, or Android foreground-service behavior require regression tests. Do not treat a manifest declaration as proof that screen-locked playback works on a target device.

## Sleep timer

The current source includes:

- `player/helper/SleepTimer.java` — timer state and timing behavior
- `player/SleepTimerPlaybackController.kt` — player-facing timer control, queue targets, periodic updates and fade-out volume behavior

The controller supports duration-based stopping, stopping at the end of the current queue item, stopping at the end of the queue, and optional fade-out behavior in source. These paths still need end-to-end testing in the NightListen build, including queue replacement, shuffle, loading queues, pause/resume, process recreation, and device-specific background restrictions.

## Tests and verification

- JVM tests: `app/src/test/`
- Android instrumented tests: `app/src/androidTest/`
- Gradle build and lint: `scripts/build.sh debug`
- Connected tests: `scripts/build.sh connected`
- CI definitions: `.github/workflows/`

For a change, add or update the closest relevant tests. A code review should trace the full behavior path, not just the class being edited.

## Rules for new NightListen features

1. Keep feature-specific logic separate from UI rendering where practical.
2. Reuse established player and media-session abstractions instead of adding parallel playback engines.
3. Keep long-running work off the main thread.
4. Make lifecycle ownership explicit and cancel callbacks, jobs, and listeners when their owner is destroyed.
5. Keep persistence changes behind database migrations and schema checks.
6. Add tests for boundary cases, queue changes, interruptions, and process recreation.
7. Document user-visible behavior and limitations.
8. Do not mark a feature complete until it builds and its relevant behavior has been tested.

## Current architectural limitation

The codebase is still an inherited monolithic Android module with a broad source namespace. The first goal is not to split it into multiple Gradle modules. First map dependencies, stabilize the fork, establish a repeatable build, and introduce new NightListen-specific components behind well-defined boundaries. A module split or namespace migration should be justified by measurable maintenance benefits and delivered as an isolated migration.

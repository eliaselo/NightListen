# NightListen

**NightListen** is an independent Android media player built on a NewPipe-derived codebase. It combines streaming playback, a local music library, and focused listening tools in a privacy-conscious application.

The visual direction is **Midnight Luxury**: deep midnight surfaces, restrained gold accents, and a clean player interface.

## Listening and playback

- Stream video and audio from supported providers, subject to provider availability and terms.
- Play audio in the background with Android media-session, notification, lock-screen, and headset controls.
- Use audio-only Listen mode and popup or picture-in-picture playback where supported.
- Adjust playback speed and pitch, including semitone-based pitch changes.
- Set A–B repeat ranges for focused practice and repeated listening.
- Use a sleep timer by duration, at the end of the current item, or at the end of the queue, with optional fade-out.
- Browse and play local music from the device.

## Library and organisation

- Create and manage local playlists and playback queues.
- Save favourites and bookmarks.
- Browse subscriptions, feeds, history, and supported remote playlists.
- Use local profiles to keep selected library and playback data separate.
- Download supported media and captions where provider rules and technical availability permit.

## Privacy and compatibility

- No NightListen platform account is required for the core local library and playback experience.
- The application requests media, notification, and other Android permissions only for the corresponding features.
- Provider access restrictions and terms are respected. NightListen does not promise access to protected or subscription-only streams.
- Minimum Android version: Android 6.0 (API 23). The independent package ID is `com.nightlisten.player`; NightListen installs separately from the former WizeStream app and does not automatically migrate its private data. Device-specific playback and battery behaviour still requires testing.

## Build from source

The project uses Gradle, JDK 21, Android SDK platform 37.0, Android Build Tools 36.1.0, and NDK 28.2.13676358.

```bash
./gradlew assembleDebug
```

The debug APK is generated under `app/build/outputs/apk/debug/`. See [BUILDING.md](BUILDING.md) for the complete build and test instructions.

## Project status

NightListen is under active development. A feature being present in source code does not mean it has been verified on every Android version or device. Release builds must pass automated checks and be signed with the NightListen release key. The first physical-device qualification target is the Samsung Galaxy A07.

## Upstream and license

NightListen preserves the applicable upstream notices and is distributed under **GPL-3.0-or-later**. It incorporates NewPipe-derived code and changes inherited from the WizeStream fork. NightListen is independent and is not affiliated with or endorsed by NewPipe, TeamNewPipe, NewPipe e.V., or WizeStream.

See [UPSTREAM.md](UPSTREAM.md), [LICENSE](LICENSE), and [PRIVACY.md](PRIVACY.md).

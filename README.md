# NightListen

A small Android app that plays the sound of a YouTube video and keeps playing when the phone is
locked. Paste a link, or press Share in YouTube and choose NightListen.

- `PlaybackService.kt`: background playing and lock-screen controls
- `AudioFinder.kt`, `YouTubeData.kt`: getting the sound from YouTube
- `PlayerScreen.kt`, `Theme.kt`: the screen, its colours and fonts

When YouTube changes and videos stop playing, first update `NewPipeExtractor` in
`app/build.gradle.kts` to its [newest version](https://github.com/TeamNewPipe/NewPipeExtractor/releases).

## Build

`./gradlew assembleDebug` with JDK 21 and the Android SDK.

## Licence and credits

GPL-3.0, see [LICENSE](LICENSE). The way sound is requested from YouTube is based on
[WizeStream](https://github.com/wizdom13/WizeStream) and [NewPipe](https://github.com/TeamNewPipe/NewPipe).
YouTube links are read by [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), and
playback uses [AndroidX Media3](https://github.com/androidx/media). NightListen is not connected
with any of these projects or with YouTube.

The fonts are DM Sans and Instrument Serif (SIL Open Font License), and most icons come from
[Lucide](https://lucide.dev) (ISC). Their licences are in [licences](licences).

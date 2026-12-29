# NightListen

A small Android app with three tabs. Everything keeps playing when the phone is locked.

- **Music** plays the songs on the phone, and songs added from Google Drive or a memory card. A to B
  repeat with saved sections, speed for each song, equalizer, queue, playlists,
  favourites, sleep timer. Folders, artists and albums open on their own page, and folders can be hidden. The row of
  buttons, the size of the pictures and the order of every list can be changed. Long recordings carry on where they stopped.
- **Video** searches YouTube and plays videos and links, without an account. With the phone locked
  only the sound is loaded.
- **Books** reads PDF and EPUB books aloud in English with the phone's own voice or ten natural ones, and remembers
  the place. An Amharic voice is built in but switched off with `AMHARIC_VOICE` in `Speaker.kt`. Scanned pages
  and books locked by a shop cannot be read.

## The code

- `PlaybackService.kt`: background playing, lock-screen controls, A to B, sleep timer
- `Sound.kt`, `cpp/`: speed and pitch (Rubber Band), equalizer and limiter. The pitch buttons are
  switched off with `PITCH_CHANGER` in `Playback.kt`.
- `Lamp.kt`: The Lamp. While the phone lies still the sound slowly walks away and stops; moving the
  phone brings it back, and Home offers to carry on from where the listener fell asleep
- `Library.kt`, `Store.kt`: finding songs, and what the app remembers
- `Groups.kt`: folders, artists and albums, their order, and searching in them
- `Arrange.kt`: putting albums, playlists, songs and buttons in order with a finger
- `VideoFinder.kt`, `YouTubeData.kt`: getting picture and sound from YouTube
- `VideoSearch.kt`: YouTube search and its suggestions
- `BookText.kt`, `BookShelf.kt`: getting the text out of books, cut into short pieces
- `Speaker.kt`, `NaturalVoices.kt`, `AmharicVoice.kt`: turning a piece into a sound file, which plays like a song
- `Remote.kt`: everything the screen can ask the player
- `NightScreen.kt`, `MusicPage.kt`, `VideoPage.kt`, `BooksPage.kt`, `Sheets.kt`, `Parts.kt`, `Theme.kt`: the screen

When YouTube changes and videos stop playing, first update `NewPipeExtractor` in
`app/build.gradle.kts` to its [newest version](https://github.com/TeamNewPipe/NewPipeExtractor/releases).

## Build

`./gradlew assembleDebug` with JDK 21, the Android SDK, its NDK 28.2.13676358 and CMake 3.31.6. This makes
an app for 64-bit phones. Add `-Pabi=armeabi-v7a` for old 32-bit ones or `-Pabi=x86_64` for emulators.
Unused code of the libraries is left out; `app/keep.pro` says what must stay.

## Licence and credits

GPL-3.0, see [LICENSE](LICENSE). The way sound is requested from YouTube is based on
[WizeStream](https://github.com/wizdom13/WizeStream) and [NewPipe](https://github.com/TeamNewPipe/NewPipe).
YouTube links are read by [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), and
playback uses [AndroidX Media3](https://github.com/androidx/media). Pitch and speed are changed by
[Rubber Band Library](https://breakfastquay.com/rubberband/) 4.0.0 by Particular Programs Ltd (GPL,
unchanged, in `app/src/main/cpp/rubberband`). The Amharic voice is
[eSpeak NG](https://github.com/espeak-ng/espeak-ng) (GPL-3.0 or later, unchanged, in
`app/src/main/cpp/espeak-ng`). Books are opened with
[PdfBox-Android](https://github.com/TomRoush/PdfBox-Android) (Apache 2.0) and
[jsoup](https://jsoup.org) (MIT). The natural voices for books are
[Supertonic 3](https://github.com/supertone-inc/supertonic) by Supertone, a computer voice under the
[OpenRAIL-M licence](https://huggingface.co/supertone-oss-archive/supertonic-3/blob/main/LICENSE), which
limits what they may be used for. They are not in this repository or in the app: the app downloads them when
asked. [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache 2.0) runs them with
[ONNX Runtime](https://github.com/microsoft/onnxruntime) (MIT), and
[Commons Compress](https://commons.apache.org/compress/) (Apache 2.0) unpacks them. NightListen is not connected with any of these
projects or with YouTube.

The font is DM Sans (SIL Open Font License), and most icons come from
[Lucide](https://lucide.dev) (ISC). Their licences, and those of sherpa-onnx and
ONNX Runtime, are in [licences](licences).

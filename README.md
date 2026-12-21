# NightListen

**NightListen** is an independent Android application derived from [WizeStream](https://github.com/wizdom13/WizeStream), itself based on NewPipe. It is being developed as a listening-first experience, with particular attention to background playback, reliable sleep-timer behavior, and a calm, low-distraction interface.

This repository is a downstream fork. The original WizeStream repository is not modified by NightListen development.

## Project identity

- **Application:** NightListen
- **Android application ID:** `com.elajazz.nightlisten`
- **Source namespace:** `org.schabi.newpipe` (retained initially to reduce migration risk)
- **Design direction:** Midnight Luxury — deep navy, charcoal, and warm gold
- **License:** GNU General Public License v3.0 or later

## Current development focus

The first development phase prioritizes preserving and validating the inherited Android playback foundation while establishing NightListen's independent identity.

- Native Android media playback and background playback service
- Notification and lock-screen media controls
- Sleep timer, including stop-at-end options and fade-out behavior where supported
- Clear app identity, launcher icon, and listening-focused interface
- Device testing, especially background playback and overnight timer reliability

Planned specialist features such as A–B repeat, pitch/key controls, and listening bookmarks will be evaluated after the baseline application builds and its existing playback behavior is verified. They are not yet claimed as implemented NightListen features.

## Build requirements

The inherited build currently requires:

- Git
- JDK 21
- Android SDK platform 37.0
- Android Build Tools 36.1.0
- Android NDK 28.2.13676358

Build a debug APK and run the project's JVM checks:

```bash
scripts/build.sh debug
```

For full build and signing instructions, see [BUILDING.md](BUILDING.md).

## Engineering documentation

- [Architecture overview](docs/ARCHITECTURE.md) — source areas, playback service, sleep timer, and design rules.
- [Development status](docs/DEVELOPMENT_STATUS.md) — completed repository changes, outstanding work, and release criteria.
- [Documentation index](docs/README.md) — inherited guides and NightListen engineering notes.
- [Upstream and licensing notes](UPSTREAM.md) — provenance, attribution, and import policy.

## Upstream and attribution

NightListen is derived from [WizeStream](https://github.com/wizdom13/WizeStream), which is based on [NewPipe](https://github.com/TeamNewPipe/NewPipe). Existing copyright notices, third-party licences, and attribution must remain with the corresponding source files. NightListen is not affiliated with or endorsed by the WizeStream or NewPipe projects.

The inherited README is preserved at [docs/UPSTREAM_WIZESTREAM_README.md](docs/UPSTREAM_WIZESTREAM_README.md) for technical reference. It describes WizeStream and should not be treated as a current NightListen feature statement.

## License

NightListen is distributed under the GNU General Public License, version 3 or (at your option) any later version. See [LICENSE](LICENSE) and the retained third-party notices for the complete terms.

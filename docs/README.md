# NightListen documentation

This directory contains NightListen engineering notes and documentation inherited from the WizeStream codebase.

**Important:** Most existing feature guides describe inherited WizeStream behavior. They are retained for technical reference and do not, by themselves, certify that the feature has been tested or released in NightListen. Check the [NightListen development status](DEVELOPMENT_STATUS.md) before treating any inherited feature as verified.

## NightListen engineering

- [Architecture overview](ARCHITECTURE.md)
- [Development status and verification record](DEVELOPMENT_STATUS.md)
- [Upstream provenance and licensing](../UPSTREAM.md)
- [Build instructions](../BUILDING.md)

## Inherited application guides

These guides describe functionality and configuration inherited from WizeStream. Review and adapt them before publishing NightListen-specific user documentation.

- [Frequently asked questions](faq.md)
- [Android Auto](android-auto.md)
- [Notification playback and seeking](notification-playback.md)
- [Device synchronization](device-synchronization.md)
- [Require VPN for internet](require-vpn-policy.md)
- [What’s New fetch limits and cached items](feed-fetch-policy.md)
- [Learning Mode](learning-mode.md)
- [Nightly builds](nightly-builds.md)
- [Service plugins: installation, compatibility and native API 2.0](plugins.md)
- [Completed HLS video downloads](hls-downloads.md)
- [Downloaded media likes and local recommendations](downloaded-likes.md)
- [Per-channel playback mute](channel-playback-mute.md)
- [Launcher icons and TV banners](launcher-icons.md)

## Imports and playback integrations

- [LibreTube backup import](imports/libretube.md)
- [Text playlist import](imports/text-playlists.md)
- [Home audio handoff with yt-fifo and Snapcast](yt-fifo.md)
- [TubeBeam integration](tubebeam.md)
- [Trusted Invidious Companion media servers](invidious-media-servers.md)

## Themes

- [Theme creator guide](themes/README.md)
- [Theme pack JSON schema](themes/theme-pack.schema.json)
- [Embedded artwork helper](themes/embed_asset.py)

## Development and performance references

- [Android 10 detail rendering](android10-detail-rendering.md)
- [Progressive subscription refresh](progressive-subscription-refresh.md)
- [Optimization audit](performance/optimization-audit.md)
- [Version 1.40.1 ARM APK measurements](performance/v1.40.1-arm-apk.json)

## Historical upstream material

- [Original WizeStream README](UPSTREAM_WIZESTREAM_README.md)
- [Detailed inherited changelog](changelogs.md)

The upstream WizeStream website and its public documentation are not NightListen support channels. NightListen-specific support and release information should be published from the NightListen repository.

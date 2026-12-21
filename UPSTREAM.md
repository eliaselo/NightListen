# Upstream tracking

NightListen has an independent public identity and release cycle. It is a forked application, not an official NewPipe or WizeStream release. NewPipe version numbers are upstream development metadata, not NightListen version numbers.

## Application lineage

- Current repository: NightListen
- Immediate codebase lineage: WizeStream, an independent NewPipe-derived Android client
- Original upstream project: NewPipe
- Original upstream repository: https://github.com/TeamNewPipe/NewPipe
- Tracked NewPipe baseline: tag `v0.28.8`

NightListen preserves the upstream GPL-3.0-or-later license, copyright notices, and third-party license information.

## Extractor source

The extractor source is integrated directly in the `app` module. It is derived from NewPipeExtractor and incorporates PipePipeExtractor and WizeStream-specific changes. It is not the unmodified official NewPipeExtractor and is not consumed as an external PipePipeExtractor or WizeStreamExtractor dependency.

The BitChute and Rumble service implementations are derived from BravePipeExtractor commit `6e3e3f9769bf35963f79fdac2df8e85aa292de6e` and adapted to the integrated extractor API.

## Maintenance rules

- Record exact upstream tags, commits, and pull requests when importing changes.
- Keep application, player, and extractor compatibility changes tested together.
- Do not remove upstream copyright or license notices.
- Report defects caused by NightListen-specific changes in this repository; report upstream defects to the relevant upstream project only when reproducible there and consistent with its reporting rules.

# Upstream, provenance, and licensing

NightListen is an independent downstream fork. Its current codebase is derived from [WizeStream](https://github.com/wizdom13/WizeStream), which in turn incorporates code and work from [NewPipe](https://github.com/TeamNewPipe/NewPipe) and other upstream projects.

NightListen development takes place in the `eliaselo/NightListen` repository on the `nightlisten-rebrand` branch. The repository's default `pipe` branch is kept separate from this development work.

## Provenance

- **NightListen repository:** <https://github.com/eliaselo/NightListen>
- **Immediate upstream project:** <https://github.com/wizdom13/WizeStream>
- **NewPipe project:** <https://github.com/TeamNewPipe/NewPipe>
- **Inherited application source namespace:** `org.schabi.newpipe`
- **NightListen Android application ID:** `com.elajazz.nightlisten`

The source namespace is intentionally retained at this stage to reduce migration risk across the large inherited codebase. It is not the install identity shown to Android. A namespace migration, if ever undertaken, must be treated as a separate, high-risk refactor with full build and test coverage.

The repository also contains extractor implementations and dependencies originating from additional projects. Their original notices and licence terms must be preserved. Consult the relevant source-file headers, licence files, and dependency metadata before modifying or redistributing those components.

## Upstream changes

Do not merge or copy upstream changes blindly. Before importing an upstream commit or release:

1. Identify the exact upstream repository and commit or tag.
2. Review the changed files and any licensing or dependency changes.
3. Check for conflicts with NightListen-specific application identity, updater behavior, assets, CI, and release configuration.
4. Import the change on a dedicated working branch or reviewed commit.
5. Run the relevant unit, lint, build, and device tests.
6. Record the imported upstream revision and any NightListen adaptations here.

NightListen-specific fixes should remain in the NightListen repository. Report defects upstream only when they are reproducible in the relevant upstream project and meet that project's contribution rules.

## Licensing and attribution

The repository is licensed under GPL-3.0-or-later as stated in [LICENSE](LICENSE). Preserve existing copyright and SPDX headers unless a verified legal review determines a correction is required. Do not remove third-party notices, replace upstream attribution with NightListen ownership, or imply affiliation or endorsement by WizeStream, NewPipe, or other upstream projects.

NightListen branding and original assets must be kept distinct from upstream branding. Any new asset should have a clear source and licence record.

## Maintenance record

Record future upstream imports here with:

- Upstream project and repository
- Exact tag or commit SHA
- Import date
- Main files or subsystems affected
- Local adaptations
- Tests performed and results

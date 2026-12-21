# NightListen Privacy Policy

Last updated: December 21, 2026

NightListen is an independently maintained, open-source Android streaming application. It does not require a NightListen account and does not include advertising, analytics, or tracking SDKs.

## Network requests

NightListen connects directly to the media services you choose to use. Those services and your network provider can receive ordinary connection information such as your IP address, request details, and cookies required for the selected service. Their own privacy policies apply to that activity.

When update checks are enabled or manually requested, NightListen contacts the GitHub Releases API for `eliaselo/NightListen`. The app does not add a NightListen account identifier or advertising identifier to those requests.

AiSList content filtering is optional and disabled by default. When enabled or manually refreshed,
NightListen downloads the public high-confidence blocklist and medium-confidence warnlist directly
from the `Override92/AiSList` project on GitHub and caches them in app-private storage. The update
request does not include the video or channel being viewed, a NightListen account identifier, or an
advertising identifier. Matching against the downloaded channel handles and IDs happens entirely
on-device.

DeArrow is optional and disabled by default. When enabled for YouTube, NightListen sends the video's
public YouTube identifier to the community-operated DeArrow endpoints at `sponsor.ajay.app` and
`dearrow-thumb.ajay.app` to request accepted replacement titles and thumbnail frames. DeArrow
requests do not include a NightListen account identifier or advertising identifier. The service and
your network provider receive ordinary connection information such as your IP address.

SponsorBlock playback uses the configured community service to look up public video identifiers.
Contributions require separate opt-in. Explicit submissions and votes send the public contribution
or vote and a private, persistent contribution identifier to the service. Contributions may become
public; do not include the private identifier in reports. The identifier is excluded from
NightListen portable backups and, in builds containing the updated Android backup rules, from
Android cloud backup and device transfer.

## Translation

On Android 12 and newer, NightListen can translate a comment when you explicitly select
**Translate**. Optional continuous translation of supported danmaku, live chat and caption text
can also use Android's on-device translation framework when the requested language pair is
already present and ready. NightListen does not request a translation model download or provide a
remote fallback for that on-device backend.

Language detection is handled by Android's text-classification service. Depending on the device,
that service can be provided by Android or the device manufacturer and can run in a separate local
process. On-device translated display text is held in bounded memory, not substituted for the
stored original content. Separately, YouTube's provider-supplied translated captions are requested
from YouTube's caption endpoints using the selected target language.

## Optional executable plugins

Optional service plugins execute in NightListen's process with its permissions. Package signatures
and pinned publisher keys verify integrity and publisher identity, not code safety. Plugins can
make their own network requests and access app data; profile-specific preferences are not a
sandbox. Install only publishers you trust. Repository resolution, installation and approved
update checks contact the selected sources. See [plugin documentation](docs/plugins.md).

## Device synchronization

Device synchronization is optional and does not require a NightListen cloud account. After you pair
two devices with a one-time code, NightListen can exchange supported records directly through an
encrypted peer-to-peer connection between those trusted device identities. The code can be scanned
as a QR code or, in builds containing the manual pairing controls, copied and entered on the other
device. Both paths use the same signed invitation, expiry and single-use checks. See the
[synchronization guide](docs/device-synchronization.md) for build availability and setup.

Synchronized records can include subscriptions, feed groups, playlists, watch history, playback
progress, home tabs, content-filter selections, channel playback profiles, allowlisted settings, and
completed-download metadata. Search history is excluded by default and is exchanged only when the
option is enabled on both devices.

Downloaded video and audio files are not transferred. Completed-download metadata can include the
original content URL, media type, filename, MIME type, file size, and completion time so another
device can identify the item and offer to download it again from the original media service.

Trusted-device identities and synchronization state are stored locally. Automatic synchronization
periodically attempts to reach paired devices when the device has sufficient battery and is
connected through Wi-Fi or Ethernet. Clearing trusted devices removes their authorization and
requires them to pair again.

## TV casting

TV casting is initiated by the user. On Android 8 and newer, NightListen can discover FCast and
Chromecast-compatible receivers on the local network. After you choose a receiver, NightListen sends
that receiver the selected media URL and content type, together with the NightListen version and the
Android device manufacturer and model used to identify the sender. The receiver then requests the
media directly from its original service, so that service and the receiver's network provider can
receive the receiver's ordinary connection information. NightListen does not use Google Play
Services for discovery or casting.

## Crash and error reports

NightListen does not upload crash reports automatically. The error screen lets you copy a report or explicitly choose to send it through an email application or GitHub. Before sending, you can review and edit your comment. A report can include the requested URL, service, app language, content country and language, package and app version, Android version, timestamp, exception details, and your comment.

Email providers and GitHub process information according to their own privacy policies. GitHub issue reports can be public, so do not include passwords, authentication cookies, private links, or other sensitive information.

## Data stored on your device

Subscriptions, playlists, history, settings, cookies, content-blocking rules, downloads, and backups
are stored locally on your device or in a location you select. Portable NightListen exports run when
you request them or enable scheduled backups to a selected directory. These archives can contain
personal library information and settings; they are ZIP archives, not an encrypted vault. The app
stores proxy passwords, Vimeo API tokens and Device Sync identity in device-local encrypted
storage outside normal Android backups.

Android's own backup and device-transfer mechanisms are separate from NightListen portable exports.
They are enabled by the app manifest and may include eligible app-private data, depending on your
Android settings, provider and device. Existing exclusions protect selected local stores; plugin
packages and profile-specific plugin preferences are not universally excluded by the current
platform rules. Review Android backup settings and do not assume an app-private file is ineligible
for platform backup. See [backup privacy audit](docs/security/backup-privacy-audit.md).

Supported downloaded media can contain the public title, uploader, genre, upload date, and original
source URL as embedded file metadata. Removing the app or clearing its storage removes app-private
data, subject to Android and your backup provider's behavior.

## Permissions

NightListen requests Android permissions only for features you use, such as notifications,
background playback, overlay playback, network and local-receiver discovery, camera access for
scanning a device-pairing QR code, and legacy file access on supported older Android versions.
Android settings can be used to revoke optional permissions.

## Changes and contact

Policy changes are published in this repository. For privacy questions, use the NightListen repository's issue form without including sensitive personal information.

NightListen incorporates NewPipe-derived code and changes inherited from the WizeStream fork. It is independent and is not affiliated with, sponsored by, or endorsed by NewPipe, TeamNewPipe, NewPipe e.V., or WizeStream. Upstream projects maintain their own privacy policies.

<p align="center">
  <img src="docs/images/breeze.png" width="84" alt="">
</p>

<h1 align="center">Breeze</h1>

<p align="center">An open-source music player for Android with personalized mixes, synced lyrics and Live Rooms.</p>

<p align="center">
  <a href="https://github.com/hunterdp11/Breeze_2.0/releases/latest/download/Breeze-arm64-v8a.apk"><img src="https://img.shields.io/badge/Download_APK-ARM64-C72640?style=flat&amp;logo=android&amp;logoColor=white&amp;labelColor=20212B" alt="Download the latest Breeze APK for Android (ARM64)"></a>
  <a href="https://github.com/hunterdp11/Breeze_2.0/releases"><img src="https://img.shields.io/github/downloads/hunterdp11/Breeze_2.0/Breeze-arm64-v8a.apk?displayAssetName=false&amp;style=flat&amp;label=APK%20downloads&amp;labelColor=20212B&amp;color=C72640" alt="APK downloads across all Breeze releases"></a>
</p>

<p align="center">
  <a href="https://github.com/hunterdp11/Breeze_2.0/releases">Releases</a> ·
  <a href="docs/LISTENING.md">User guide</a> ·
  <a href="docs/BUILDING.md">Build from source</a> ·
  <a href="PRIVACY.md">Privacy</a> ·
  <a href="CREDITS.md">Credits</a> ·
  <a href="#buy-me-a-coffee">Support</a>
</p>

<p align="center">
  <img src="docs/images/home.png" width="24%" alt="Home with voice search, Breeze Flow and Listen Again">
  <img src="docs/images/player.png" width="24%" alt="My Only Vice by Justice in the full player">
  <img src="docs/images/artists.png" width="24%" alt="Artists with search, language filters and following">
  <img src="docs/images/library.png" width="24%" alt="Library with listening time and saved music">
</p>

## Getting started

Breeze runs on **Android 8.0 or later** on **64-bit ARM** devices. [Download the latest signed APK](https://github.com/hunterdp11/Breeze_2.0/releases/latest/download/Breeze-arm64-v8a.apk) or [build a debug copy](docs/BUILDING.md). You can listen as a guest and keep your library on your phone.

During setup, choose one of ten interface languages and a display style. **Solid** reduces graphics work on slower phones. You can turn **Glass effects** on or off later in Settings.

In **Settings → Music language**, you can pick one of 14 languages for Home and autoplay. Your playlists stay as they are. Choose **For You** to return to personalized recommendations.

## Listening with Breeze

- **[Breeze Flow](docs/LISTENING.md#breeze-flow).** Start a continuous mix from Home. Likes, repeat plays and early skips help shape what comes next.
- **Voice search.** Tap the microphone on Home and say a track or artist name. Typing works without microphone access.
- **Home and artists.** Pin favorites, pick up a track from Listen Again or follow an artist. Each artist page lets you search recordings and browse albums and singles.
- **Breeze Moments.** Tap **Save moment** in the player menu to bookmark a timestamp. Add an end point to loop a section, like a guitar solo, and revisit it from Library.
- **Playlists and mixes.** [Import a playlist](docs/LISTENING.md#import-a-playlist) from YouTube, YouTube Music, Spotify or another Breeze listener. Merge playlists or use them to discover up to 200 tracks in a new mix.
- **Playback.** Swipe the top pill in the player to change [Vibes](docs/LISTENING.md#player-controls). Reorder Up Next, follow timed lyrics, like a song from the lock screen or set a sleep timer. Save supported tracks for offline listening.
- **Listening together.** Host a Live Room to control playback and Vibes for friends, or [invite collaborators](docs/LISTENING.md#sharing-music) to edit a playlist on their own time.

## Updates and backups

In an official build, open **Settings → App updates** to check for a newer stable version. Breeze downloads the APK from GitHub and [verifies it](SECURITY.md#official-builds) before Android asks you to install it. Earlier test builds may need a manual upgrade.

Before switching phones or uninstalling Breeze, [save a local backup](docs/LISTENING.md#move-your-library-to-another-phone). The backup contains your download list. You’ll need to download the audio again.

## Development

Breeze is written in Kotlin. Jetpack Compose and Material 3 power the interface. AndroidX Media3 handles playback through ExoPlayer and connects the player to Android’s media controls. See [Credits](CREDITS.md) for NewPipeExtractor, catalog services, lyrics providers and other dependencies.

The [sample configuration](app/google-services.example.json) supports local guest development. Sign-in, cloud backup, Live Rooms and online playlist sharing need a [Firebase project](firebase/README.md).

| Guide | What it covers |
| --- | --- |
| [Changelog](CHANGELOG.md) | Changes in each release |
| [Build and test](docs/BUILDING.md) | Android SDK, a local debug build and tests |
| [Firebase](firebase/README.md) | Sign-in, access rules and emulator checks |
| [Contributing](CONTRIBUTING.md) | Code, translations and catalog corrections |
| [Security](SECURITY.md) | Private reporting and release verification |
| [Release checklist](docs/RELEASING.md) | Signing, updates and compatibility checks |

## Buy me a coffee

If Breeze is part of your daily listening, you can support my work on [PayPal](https://paypal.me/dpxarma) or scan the code with a UPI app. Thank you for keeping the project going.

<a href="docs/images/upi.png"><img src="docs/images/upi.png" width="160" alt="Scan to support Breeze with UPI"></a>

**UPI ID** `dpsarma83-1@okhdfcbank`

## License

Copyright © 2026 [hunterdp11](https://github.com/hunterdp11) and contributors. Original Breeze code is licensed under [GNU GPL version 3 only](LICENSE). Keep the copyright and license notices and provide corresponding source when distributing builds under the GPL. See [credits and branding](CREDITS.md) for third-party licenses, sign-in graphics and the artwork shown in screenshots.

# Credits and licensing

Breeze for Android is maintained by [hunterdp11](https://github.com/hunterdp11). Thank you to the maintainers of the projects below and to listeners who help identify missing credits, language mistakes and different recordings of the same song.

[Project notice](NOTICE) · [Release dependency inventory](licenses/RUNTIME.md) · [Preparing a distribution](docs/RELEASING.md#release-notices)

## Playback and discovery

| Project | Role in Breeze |
| --- | --- |
| [AndroidX Media3](https://developer.android.com/media/media3/exoplayer) | ExoPlayer decodes and plays audio. MediaSession connects playback to Android controls, Bluetooth and the lock screen. [Apache 2.0](https://github.com/androidx/media/blob/release/LICENSE) |
| [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor/tree/v0.27.1) by TeamNewPipe | Extracts stream candidates and playlist information. [GPLv3 or later](https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.27.1/LICENSE) |
| [OkHttp](https://square.github.io/okhttp/) | Network requests and the Media3 HTTP data source. [Apache 2.0](https://github.com/square/okhttp/blob/master/LICENSE.txt) |
| [Coil](https://coil-kt.github.io/coil/) | Artwork loading and caching. [Apache 2.0](https://github.com/coil-kt/coil/blob/main/LICENSE.txt) |

Breeze also uses its own Kotlin client for YouTube Music catalog requests. Search, radio, ranking and recording matching live in the [data package](app/src/main/java/com/dpx/breeze/data). Spotify playlist import uses metadata to look for matching recordings. Spotify does not supply the playback audio.

## Android and cloud services

- [Kotlin and coroutines](https://kotlinlang.org/), [AndroidX and Jetpack Compose](https://developer.android.com/jetpack/compose), Material icons and [Dagger Hilt](https://dagger.dev/hilt/) provide the interface and app infrastructure.
- [Firebase Authentication](https://firebase.google.com/docs/auth) and [Cloud Firestore](https://firebase.google.com/docs/firestore) support sign-in, backups, listening rooms and playlist collaboration. Google Identity, Credential Manager and Google Play services support account selection.
- The build uses the [Gradle wrapper](https://gradle.org/), Android Gradle Plugin and JUnit. Exact dependency versions are in the [app build file](app/build.gradle.kts).

## Libraries and notices

The [runtime inventory](licenses/RUNTIME.md) lists direct and transitive dependencies before shrinking. It follows the published metadata for each version. The following projects also have separate source or attribution information.

- [Gradle 8.14](https://github.com/gradle/gradle/tree/v8.14.0) supplies the wrapper scripts and JAR. See [Apache 2.0](licenses/Apache-2.0.txt) and the [Gradle notice](licenses/Gradle-NOTICE.txt).
- [nanojson](https://github.com/TeamNewPipe/nanojson/blob/e9d656ddb49a412a5a0a5d5ef20ca7ef09549996/src/main/java/com/grack/nanojson/JsonParser.java) carries the Apache 2.0 notice in its source. [Protocol Buffers](https://github.com/protocolbuffers/protobuf/tree/v36.2) uses [BSD terms](licenses/Protobuf.txt). The [project notice](NOTICE) describes the duplicate classes removed from the separate Firebase protolite artifact.
- [jsoup](licenses/jsoup.txt), [Checker Framework qualifiers](licenses/Checker-Qual.txt) and [Animal Sniffer annotations](licenses/Animal-Sniffer.txt) carry individual MIT notices.
- [Rhino](https://repo.maven.apache.org/maven2/org/mozilla/rhino/1.8.1/rhino-1.8.1-sources.jar) and [Rhino Engine](https://repo.maven.apache.org/maven2/org/mozilla/rhino-engine/1.8.1/rhino-engine-1.8.1-sources.jar) are distributed under [MPL 2.0](licenses/MPL-2.0.txt). These links point to the 1.8.1 source archives. OkHttp also includes compiled [Public Suffix List data](licenses/OkHttp-Public-Suffix-NOTICE.txt).
- Several Google sign-in, Play services, reCAPTCHA and Firebase Auth artifacts declare the [Android SDK terms](https://developer.android.com/studio/terms). [Play Core](https://developer.android.com/guide/playcore/license) and [Play Integrity](https://developer.android.com/google/play/integrity/overview#tos) declare separate terms. Review these separately from the Apache-licensed Firebase components.

## Music, images and lyrics

Track information and images come from the source catalogs and their image hosts, including YouTube, YouTube Music and JioSaavn. The [artist directory](app/src/main/assets/artist_directory.tsv) stores references to remote images. Lyrics lookups use [LRCLIB](https://lrclib.net/), [KuGou](https://www.kugou.com/) and [NetEase Cloud Music](https://music.163.com/). Translation requests use Google Translate.

The four [README screenshots](README.md) show the Breeze interface during use. The Home and player examples display “My Only Vice” with the catalog credit “Justice”. Album covers, artist portraits and thumbnails visible in these screenshots remain the work of their respective creators. The artist directory contains names, channel identifiers and remote image URLs. It does not bundle the portrait files.

The light and dark sign-in PNGs come from the [Google Identity asset pack](https://developers.google.com/static/identity/images/signin-assets.zip), Android + Web, PNG @4x, icon-only pill. Both files match Google's originals. Breeze draws the center mark in the sign-in control. Follow the [Google sign-in branding guidelines](https://developers.google.com/identity/branding-guidelines) when changing that control.

Music, lyrics, photos, artwork, service marks and third-party sign-in graphics belong to their respective owners. The code license grants no rights to redistribute that material. Use the app in accordance with applicable rights and service terms, including [YouTube’s terms](https://www.youtube.com/static?template=terms).

## Distribution and branding

The original Breeze code is GPL-3.0-only. Third-party components retain their own licenses. A source checkout resolves external libraries at build time. Distributing an APK also distributes compiled dependencies. Keep the notices and corresponding source available with the release. Attribution alone does not establish permission to redistribute a component or its content.

The Breeze name and emblem identify the original project. The software license grants no right to claim endorsement or present a modified build as an official release. Use distinct branding for unofficial builds and retain the original code credits.

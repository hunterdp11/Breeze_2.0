# Privacy in Breeze

This describes the Android code in this repository. A build connected to a different backend may have different practices.

## On your device

Guest mode stores your library, pins, listening history, preferences and playback state locally. Artwork and audio may also be cached. Saved tracks take up device storage. Android backup and device transfer can include app preferences, depending on your system settings.

Breeze Flow keeps a separate listening record on the device for each account and for guest mode. Each entry includes the track, artist, time, music language and whether you listened for a while or skipped early. When Breeze adds an entry, it keeps up to 240 entries and drops those older than 90 days.

A local JSON export may contain your library, history, bookmarks, settings and listening activity. Keep it private. Removing the app does not remove copies you exported elsewhere.

## Network requests

- Voice search requests microphone access when you use it. Android’s speech recognition service may send audio to its provider for processing. Breeze uses the recognized text as a search query and does not save the recording. You can deny microphone access and type instead.
- Searching, opening an artist or playing online music sends queries, track identifiers and requests for media or artwork to catalog services and their image hosts. Playlist imports may contact Spotify or YouTube. These services receive network information such as your IP address.
- Lyrics lookups can send a title, artist and duration to lyrics providers. Translation sends text and the requested language to Google. See [service credits](CREDITS.md).
- Official builds check the latest stable release through the GitHub API, automatically and when you check in Settings. The request includes the app version. GitHub and its download infrastructure receive your IP address when you check for or download an update. No GitHub account or token is used. Android asks for permission to install an APK.

## Developer links

The optional support links in the README open PayPal or provide a UPI payment address. You choose the amount and confirm payment in your payment app.

The developer profile can open your email app, browser, Telegram or a payment app. Those apps handle any message or payment you submit. The UPI shortcut copies the recipient ID to your clipboard before opening the payment app.

## Signing in and sharing

Google sign-in uses Firebase Authentication. Cloud sync can save your account ID, email, display name, playlists, favorites, history, pins, settings, play counts and recommendation exclusions in Firestore. Personal backups are scoped to your account by the [supplied rules](firebase/firestore.rules). The project operator can administer its database.

- **Share playlist** creates a public snapshot with the author, cover and track list. Guest sharing may use an anonymous Firebase identity. If upload fails, the shared text can contain the playlist itself. Anyone with the text can copy it.
- **Collaborative playlists** share names, member IDs and tracks with members. Treat unused invites as private.
- **Live rooms** share participant IDs, display names, track details, playback position and the host’s Vibe. Public rooms are visible to signed-in Google users. Private invitations include the room key. Room members can see and reshare it. A host can reset the invite to disconnect listeners and invalidate old links.

## Removing data

Signing out stops account access on the device. To remove the personal cloud backup and authentication record, use the account deletion action while signed in. This also clears local app preferences. Leave or close rooms and remove shared projects you own first. Account deletion does not guarantee removal of shared snapshots, other users’ copies, local exports or every collaborative record.

For a privacy request, contact the operator of the build you use. For this project, see the [maintainer profile](https://github.com/hunterdp11). Do not post your email, account ID, listening history, exports or invite codes in a public issue.

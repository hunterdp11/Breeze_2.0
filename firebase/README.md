# Firebase setup

A local build can use the [example configuration](../app/google-services.example.json). For working sign-in, backups or rooms, create a separate Firebase project. No production credentials are needed to run the rules tests.

## Connect a development project

1. Register an Android app with package `com.dpx.breeze`. Run `./gradlew :app:signingReport` and register the SHA-1 and SHA-256 fingerprints for your test certificate.
2. Enable Google sign-in in Firebase Authentication. Download the updated `google-services.json` to `app/`. The Google Services plugin generates `default_web_client_id` from the Web OAuth client. If the resource is missing, check that Google sign-in is enabled and download the file again. See [Firebase’s Android guide](https://firebase.google.com/docs/auth/android/google-signin).
3. Create the default Cloud Firestore database in locked mode. Enable Anonymous Auth only if guests should upload public playlist snapshots. Without a successful upload, Breeze can embed a playlist directly in the share text.
4. Review [firestore.rules](firestore.rules) and run the tests below. In a dedicated development project, open Firestore → Rules, compare the entire file, then publish the reviewed version. Never replace rules on a shared database without checking every other client and collection.
5. Build again. Test Google sign-in with two accounts on separate devices. Confirm that private backups stay separate, a host can move playback, and a removed collaborator loses access.

Keep local service files, administrator keys and emulator exports out of Git. Android clients do not need service-account credentials.

## Live Room compatibility

Deploy the updated [Firestore rules](firestore.rules) before enabling Vibe sync on your backend. Only the host can change the playback state. Older rooms without a `vibe` field use Original. No room migration is needed.

## Access model

| Collection | Access |
| --- | --- |
| `users/{uid}` and descendants | Only the authenticated account with that UID can read and write. |
| `sync_rooms/{room}` | Google accounts can query public rooms. Hosts can query their own rooms and control playback or close them. Listeners may change only their own entry. A private join requires the access key before the first read. |
| `shared_playlists/{code}` | Anyone with a code can import its public snapshot. Google and anonymous Firebase accounts can create snapshots under their own UID. Only the stored author can delete one. Listing and overwriting are denied. |
| `collabPlaylists/{id}` | Non-anonymous members can read and edit tracks. The owner manages the name, invitations, member removal and deletion. Up to 20 members and 500 tracks. |
| `collabPlaylists/{id}/invites/{token}` | Single-use invitation with a 24-hour window. Joining and consuming the token happen in one batch. |

## Upgrading an existing project

1. Back up your rules and data. If older rules allowed broad writes, review room ownership and playlist authors before relying on those fields for access control.
2. Update hosts and listeners together. The current lobby queries public rooms and rooms hosted by the signed-in user. The new rules reject older clients that request every room or write to the shared display-name list.
3. Keep existing room IDs in `sync_rooms`. New listeners have entries keyed by Firebase UID in `roomMembers`. Legacy display names are only used for display. If you previously deployed the experimental `sync_rooms_v2` collection, review its data separately before switching. This client does not read or migrate those records.
4. Replace the previous room and snapshot permissions when publishing the reviewed rules. An overlapping permissive rule can still grant access. Check both a public and a private room with separate Google accounts, then import an existing playlist code while signed out.
5. Ask hosts to open their private rooms and select **Reset invite** if a key was previously exposed or missing. This replaces the key, disconnects listeners and keeps the room ID. Anyone with the new invitation can pass it on.

Existing public playlist codes still work. A legacy snapshot with no author UID requires administrator review for deletion. Monitor quotas and plan cleanup of expired invitations and abandoned rooms.

## Local access tests

Use Python 3 and a current [Firestore emulator](https://firebase.google.com/docs/firestore/security/test-rules-emulator). From the root, launch the emulator JAR in one terminal, replacing the path with your local copy.

```sh
java -jar /path/to/cloud-firestore-emulator.jar --host 127.0.0.1 --port 8789 --project_id demo-breeze --rules firebase/firestore.rules
```

In a second terminal run `python3 firebase/check_collaboration.py` or `py -3 firebase/check_collaboration.py` on Windows. Use a fresh emulator for each run. The test uses simulated identities and connects only to localhost. It checks access to personal data, public queries, private joins, playback changes, snapshots, invitations, membership and owner-only deletion. It cannot confirm which rules a live project has deployed.

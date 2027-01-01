# Release checklist

Official APKs are built and signed locally by the maintainer. GitHub Actions builds a debug APK with sample configuration for checks only. Keep the signing key and production configuration on the release machine.

## Before a public tag

- Confirm the version name and increase the Android version code for updates. Check the application ID and ABI in [app/build.gradle.kts](../app/build.gradle.kts).
- Run the [Android checks](BUILDING.md) and [Firestore tests](../firebase/README.md). Verify deployed rules separately. Test private invites, backup restoration and account deletion with test accounts.
- Check the setup buttons with a large font and three-button navigation. Try both display styles, drag a queue item past the edge of the screen and start Breeze Flow in guest mode.
- Inspect screenshots, repository history and build artifacts for secrets and personal data. Check both author and committer addresses with `git log --all --format="%h %ae %ce"` before publishing. Enable private vulnerability reporting and check the contact route.
- Review distribution rights for artwork, catalog access and downloads. Review GPL compatibility with every bundled dependency, including Google SDKs. Preserve the required license texts and attribution in the distribution. Check the local APK separately. The public build merges license and notice resources, but a local configuration can differ.

## Developer profile

Source builds use the Breeze emblem and GitHub links by default. To customize a source build, supply two local resources under `app/src/release/res/`.

- `drawable/dev_profile.webp` supplies the portrait in Settings and the developer card.
- `values/developer_contact.xml` overrides the strings from the [profile defaults](../app/src/main/res/values/developer_contact.xml). Copy just the string entries. The portrait comes from the drawable. Include both Telegram fields for the Telegram action and all UPI and PayPal fields for the support section.

Keep these files out of Git. Anyone who downloads the APK can read the included details. Before publishing, open **Settings → About the developer** and confirm the portrait, email address, social links and payment recipients. No transaction is required.

## Signed Android build

Use JDK 17 and your own Firebase configuration. The release build expects `app/breeze-release.jks`, alias `breeze` and an ignored `app/keystore.properties` containing `storePassword` and `keyPassword`. Keep the key and password backup separate. A fork must use its own credentials.

The release certificate pin in [ReleaseSigner.kt](../app/src/main/java/com/dpx/breeze/ReleaseSigner.kt) is the Base64-encoded SHA-256 digest of the public DER signing certificate. A fork must set it to its own public certificate digest or the release build will refuse to open. Keep the same signing identity for updates. For a new signing identity, export and hash only the public certificate.

```sh
keytool -exportcert -alias breeze -keystore app/breeze-release.jks -file signing-cert.der
openssl dgst -sha256 -binary signing-cert.der | openssl base64 -A
```

On Windows, run Gradle in the local release project. Run the verification script from the matching public source checkout, passing the actual APK path. Both steps require the Android SDK and Build Tools 35.0.0.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintRelease :app:assembleRelease
.\verify-release.ps1 -Apk 'C:\path\to\Breeze-arm64-v8a.apk'
```

Check a clean install and an upgrade from the previous signed build. Try a long queue, network loss, Bluetooth controls, guest restore, a pinned import, lyrics, language changes and offline playback. Keep the R8 mapping private for crash analysis.

## Release notices

Generate notices from the same dependency graph used for the signed APK. From the public checkout, run the following for a source check.

```sh
./gradlew -I tools/release-notices.gradle :app:releaseNotices
```

For the official local build, run this in PowerShell from the public checkout. Set the path to the local release project first.

```powershell
$release = 'C:\path\to\local-release-project'
$source = (Get-Location).Path
& "$release\gradlew.bat" -p $release -I "$source\tools\release-notices.gradle" "-PbreezeNoticeRoot=$source" :app:releaseNotices
```

The task checks the resolved release libraries against the [inventory](../licenses/RUNTIME.md). If the coordinates differ, review the new versions and their upstream terms before updating the list. It collects the license texts, project notice and embedded notices from the JARs and AARs into `app/build/reports/Breeze-notices.zip` under the project being checked. Attach the archive beside the APK.

Before publishing a binary, check these items separately.

- **Google SDKs.** Review the [SDK and Play terms](../CREDITS.md#libraries-and-notices) for compatibility with distribution of the combined GPL application. If permission is unclear, hold the binary until the conflict is resolved. A notices archive does not grant a license.
- **Source.** Retain corresponding source for the distributed versions, including covered dependencies, modifications and build scripts. Check the Rhino source links and preserve the source for any changes. Do not rely solely on a link to a moving branch.
- **Catalogs and media.** Verify permissions for artwork and screenshots. Review provider terms for catalog requests, playback, offline copies, imports and lyrics. A library license does not authorize access to a service.

## Publishing

Compare the local release project with the public tree before tagging. Check the code, resources, dependencies, build settings and Firestore rules. Resolve any functional differences and document local configuration overrides. Tag the corresponding public source commit. Attach the signed ARM64 APK, checksum, certificate fingerprint, release notes and required notices. Provide corresponding source and build instructions alongside the release. Do not attach signing material or local service configuration.

### GitHub updates

1. The first public build uses `versionName = "2.0.0"` and `versionCode = 4`. For each subsequent release, increase both values. Use the same app ID and signing key as the previous install.
2. Draft a [release](https://github.com/hunterdp11/Breeze_2.0/releases/new) against that commit. Use a matching tag such as `v2.0.0`. Write short release notes with the user-facing changes first.
3. Attach one signed APK named `Breeze-arm64-v8a.apk`. Finish uploading before publishing. Select **Set as the latest release** and leave **pre-release** unchecked.
4. Once the repository is public, test the [direct APK link](https://github.com/hunterdp11/Breeze_2.0/releases/latest/download/Breeze-arm64-v8a.apk) while signed out. On a phone with an earlier updater-enabled build, check for updates in Settings, confirm installation and verify the library is intact.

Before announcing the release, try an interrupted download and retry. Confirm that denying installation permission leaves the current app usable. Check that a second update check after installation shows the current version. If the wrong APK was published, withdraw the release, correct the build and publish a higher version with a new tag.

The [release selector](../app/src/main/java/com/dpx/breeze/data/GitHubRelease.kt) reads [GitHub’s latest stable release](https://docs.github.com/en/rest/releases/releases#get-the-latest-release). It uses the asset’s version-specific download URL. No separate update manifest or GitHub token is needed. The app checks the file size and GitHub’s SHA-256 digest when provided, then checks the package name, signing identity, version name and increased version code. Android handles user consent and installation.

Private repositories cannot serve this anonymous updater. Users of builds that still check the old configuration need a one-time manual upgrade to a signed build containing the new updater. Debug builds and builds with a different application ID or signing certificate skip the update timer and hide the update row in Settings.

### Signing and forks

The [startup certificate](../app/src/main/java/com/dpx/breeze/ReleaseSigner.kt) and the [official update certificate](../app/src/main/java/com/dpx/breeze/data/OfficialUpdates.kt) serve different purposes. Changing the startup certificate lets a fork launch with its own key. Leave official updates disabled in forks. If you maintain a separate update channel, use your own repository, application ID and signing identity throughout.

Before rotating the official key, plan migration for existing installations. Breeze checks the current signer and requires the downloaded APK to use that same signer.

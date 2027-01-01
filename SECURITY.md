# Security

For a security issue, use [GitHub private vulnerability reporting](https://github.com/hunterdp11/Breeze_2.0/security/advisories/new) if available. Otherwise contact the [maintainer](https://github.com/hunterdp11) privately to arrange a confidential channel. Do not open a public issue with sensitive details.

Include the affected commit or app version, Android version, impact and a small reproduction using test accounts. Remove tokens, personal data, private playlist links, room keys and signed media URLs. Test Firestore changes only in a local emulator or a project you control.

## Official builds

Download the ARM64 APK from [Breeze releases](https://github.com/hunterdp11/Breeze_2.0/releases). The Android package is `com.dpx.breeze`. The release signing certificate has the following SHA-256 fingerprint.

```text
04C3BBA9E13E9339F8C463C2E7CF4F7BA0DC28EBF84F0C6535405824CBDC7148
```

To verify a manual download, use Android SDK Build Tools.

```sh
apksigner verify --verbose --print-certs Breeze-arm64-v8a.apk
```

Check that verification succeeds and compare the signer certificate SHA-256 digest to a trusted copy of the fingerprint. The APK file checksum changes with each build. Debug builds use a different key.

Only release builds with the official package name and current signing certificate check for Breeze updates. The public GitHub download remains accessible to anyone.

If Breeze cannot verify an update, installation stops. Retry to refresh the release information. If verification fails again, keep your installed version and report the release tag and Android version privately.

## Maintainers

Keep signing keys and recovery copies outside the repository. Never put release credentials in pull-request jobs. Inspect staged files and the Git history before publication. Rotate any exposed secret at the provider, even if the file has since been removed. Review [Firebase access](firebase/README.md) before enabling cloud features.

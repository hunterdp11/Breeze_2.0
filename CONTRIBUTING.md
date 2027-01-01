# Contributing to Breeze

For a playback issue, include the Android version, device model, Breeze version, track title and artist. Say whether it came from search, an import, a pin or a download. A track that plays through one route but fails through another is especially useful to reproduce.

For a catalog correction, include a public artist or recording link, the language and what needs changing. For translations, include the screen, string name and natural wording in context. Native speakers can help by checking the wording on a device.

## Pull requests

1. Follow the [build guide](docs/BUILDING.md) and use test data.
2. Keep the change focused. Add a regression test for matching, queue or storage changes. Use string resources for interface text.
3. Run the unit tests, lint and debug build. For UI work, check small screens, long translations, dark mode and battery saver. For playback work, check pause, resume, headset controls and offline behavior.
4. For new assets, include the original source, creator, permission or license and any edits. Use artwork you can redistribute in screenshots. For dependency changes, check transitive licenses and update the [runtime inventory](licenses/RUNTIME.md). See [release notices](docs/RELEASING.md#release-notices).
5. Run the [emulator checks](firebase/README.md) for cloud or access changes. Describe what you tested and any limits in the pull request.

Submit only work you have permission to share under the [project license](LICENSE). Retain existing credits and identify any new dependency or asset source. Keep personal details and signing files out of commits. For sensitive issues use the [security guide](SECURITY.md).

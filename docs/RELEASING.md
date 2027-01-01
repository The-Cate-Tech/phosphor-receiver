# Phosphor Receiver: Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add `## X.Y.Z (date)` to [CHANGELOG.md](../CHANGELOG.md), correct [TESTING.md](TESTING.md), commit and push.
3. `scripts/tag-release.sh`

GitHub then runs the tests, builds and signs the APK, and publishes it with checksums. The notes are the CHANGELOG entry.

## The key

Every release is signed with the key that Phosphor Link and Phosphor U use, so Android accepts updates. If it's lost, everybody has to uninstall and pair again. GitHub has it as four encrypted secrets of this repository: `PHOSPHOR_KEYSTORE_B64`, `PHOSPHOR_KEYSTORE_PASSWORD`, `PHOSPHOR_KEY_ALIAS`, `PHOSPHOR_KEY_PASSWORD`. `scripts/set-signing-key.sh` puts them there from the key file on your PC. Without them a release stops instead of going out unsigned.

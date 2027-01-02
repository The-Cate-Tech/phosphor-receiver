# Phosphor Receiver: Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Add `## X.Y.Z (date)` to [CHANGELOG.md](../CHANGELOG.md), correct [TESTING.md](TESTING.md), commit and push.
3. `scripts/tag-release.sh`

GitHub then runs the tests, builds and signs the APK, and publishes it with checksums. The notes are the CHANGELOG entry, and below it how the release was made: the commit, where it was built and which checks passed there, and the first paragraph of [TESTING.md](TESTING.md), which has to say plainly what nobody has tried yet.

## The key

Every release is signed with Phosphor Receiver's own key, so Android accepts updates. It is not the key of Phosphor Link and Phosphor U: Receiver was given one of its own when 0.1.0 went out (this page said otherwise until 0.2.0). If it's lost, everybody has to uninstall and pair again, so it is kept in two places, and its password in a password manager.

GitHub has it as four encrypted secrets of this repository: `PHOSPHOR_KEYSTORE_B64`, `PHOSPHOR_KEYSTORE_PASSWORD`, `PHOSPHOR_KEY_ALIAS`, `PHOSPHOR_KEY_PASSWORD`. `scripts/set-signing-key.sh /path/to/the-key.jks` puts them there from the key file on your PC. Without them a release stops instead of going out unsigned.

`scripts/tag-release.sh` refuses to tag when git would sign the tag with a guessed name: left to itself git signs as ACCOUNT@COMPUTER, and a tag is public for good.

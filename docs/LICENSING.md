# Phosphor Receiver: Licensing

GPL-3.0-or-later. Copyright (C) 2026 Dennis Walter Godowsky. The names and the icon are trademarks; see [TRADEMARKS.md](../TRADEMARKS.md).

| Library | Licence | What for |
|---|---|---|
| AndroidX: Activity, Lifecycle, Core | Apache-2.0 | the app's frame |
| AndroidX Window | Apache-2.0 | how a foldable is folded |
| Jetpack Compose, Material 3 | Apache-2.0 | the screens |
| Kotlin, kotlinx.coroutines, kotlinx.serialization | Apache-2.0 | language, waiting, JSON |
| ZXing core | Apache-2.0, with a NOTICE | reading the QR code |
| zxing-android-embedded | Apache-2.0 | the camera for it |
| AndroidX Biometric, Fragment | Apache-2.0 | the phone's unlock before a PC opens |
| JSch (Matthias Wiedemann's fork), with JZlib and jBCrypt inside it | BSD-3-Clause, BSD-3-Clause, ISC | the terminal's SSH connection |
| Termux's terminal-emulator and terminal-view libraries, as source in `app/src/main/java/com/termux` | Apache-2.0 | what a program's output looks like on a terminal |

Apache-2.0, BSD-3-Clause and ISC fit into GPL-3.0. Termux as a whole is GPLv3 only; its licence file names the two libraries used here as its Apache-2.0 part, and nothing else of it is in this app (`app/src/main/java/com/termux/README.md` says what was taken, from which commit, and what was changed). Their texts are in the app (Settings, Licences) and in `app/src/main/assets/licenses`; `scripts/check-licences.py` fails the build when one is missing. Used only for tests: JUnit (EPL-1.0) and Paparazzi (Apache-2.0).

`net/` and `ui/Theme.kt` build on Phosphor Link and Phosphor Remote: same author, same licence. Video decoding is Android's own. The icon's letters are outlines from Inter (OFL-1.1). The PC's screen in the pictures is Phosphor Remote's own window on a test PC.

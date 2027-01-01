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

Apache-2.0 fits into GPL-3.0. Their texts are in the app (Settings, Licences) and in `app/src/main/assets/licenses`; `scripts/check-licences.py` fails the build when one is missing. Used only for tests: JUnit (EPL-1.0) and Paparazzi (Apache-2.0).

`net/` and `ui/Theme.kt` build on Phosphor Link and Phosphor Remote: same author, same licence. Video decoding is Android's own. The icon's letters are outlines from Inter (OFL-1.1). The PC's screen in the pictures is Phosphor Remote's own window on a test PC.

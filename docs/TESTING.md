# Phosphor Receiver: Tests

Everything below was run by Claude on 2026-12-31 and 2027-01-01. **Nobody has tried 0.1.0 on a real phone yet,** and that includes the Pixel 10 Pro Fold it's made for.

## Every release

1. `./gradlew testDebugUnitTest` and `python3 scripts/check-licences.py`
2. `scripts/test-with-pc.sh`: against the real Phosphor Remote, on one computer
3. `scripts/test-on-device.sh`: the same on a phone or an emulator, with the app's real screens
4. `scripts/screenshots.sh`, and look at the pictures
5. By hand: the list under "Not tested yet"

## What was tested in 0.1.0

**Layouts:** more than 20,000 combinations of screen size, monitor shape, keyboard row and left-handed mode. Nothing leaves the screen, nothing overlaps, no mouse button gets too small. The sizes of the Pixel 10 Pro Fold, open, half open and closed, were drawn and looked at.

**Touches and typing:** moving slowly and quickly, taps with one and two fingers, dragging, scrolling against zooming, keyboards that compose and correct words, Ctrl for one key.

**Against Phosphor Remote's real code** (Java's TLS, no phone): pairing, a wrong and a used code, another key, pictures, mouse, text with an emoji, clipboard, two screens, staying connected when nothing happens.

**On Android 11** (an emulator without a graphics card, x86): a key made in the Keystore, pairing, VP8 video through Android's decoder with the right colors, a finger on the picture, quick taps on all four buttons, leaving the app and coming back.

**The release build,** shrunk and signed with a throwaway key, by its screens on the same emulator: settings, pairing by typing, clicks, the keyboard row, the menu.

## Bugs these tests found, fixed before release

- A quick tap on a scroll arrow did nothing
- Keys from keyboards that exist only in software got lost
- Held sideways, the menu couldn't be reached

## Not tested yet

- Any real phone: how it feels, how much delay there is, heat and battery
- Folding and unfolding while connected, and the half-open layout with a real hinge
- H.264, which PCs with a graphics card send
- The camera scanning the code
- A real Tailscale network, mobile data, changing from Wi-Fi to mobile
- GrapheneOS, Android 12 and newer
- On-screen keyboards, and Bluetooth keyboards
- A screen reader

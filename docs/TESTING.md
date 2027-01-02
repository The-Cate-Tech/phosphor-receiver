# Phosphor Receiver: Tests

Everything below was run by Claude, 0.1.0 on 2026-12-31 and 2027-01-01 and 0.2.0 on 2027-01-02. **Nobody has tried the app on a real phone yet,** and that includes the Pixel 10 Pro Fold it's made for. Dennis Godowsky had reached his PC's terminal from a tablet and a foldable before, with Termux, SSH keys and tmux; that is what the terminal was built after, and it is not a test of this code.

## Every release

1. `./gradlew testDebugUnitTest` and `python3 scripts/check-licences.py`
2. `scripts/test-with-pc.sh`: against the real Phosphor Remote and a real SSH server, on one computer
3. `scripts/test-on-device.sh`: the same on a phone or an emulator, with the key from the device's own Keystore
4. `scripts/screenshots.sh`, and look at the pictures
5. The release build by its own screens, on a phone or an emulator
6. By hand: the list under "Not tested yet"

## What was tested in 0.2.0

**Unit tests** (46): the ones from 0.1.0, and for the terminal: the SSH key's public line and a signature in the form SSH wants, made from what Android's Keystore gives out; which of a PC's SSH keys the app can check and which it refuses; what a damaged answer from a PC looks like and that it isn't used; the keys a phone's keyboard lacks and what Ctrl and Alt make of a letter; what programs print (colours, moving the cursor, the second screen that tmux and editors use) ends up in the right places; the command that joins tmux or falls back to a shell; no computer's own name in any file git knows.

**Against Phosphor Remote's real code and a real OpenSSH server** (Java's TLS and SSH, no phone; `scripts/test-with-pc.sh`): pairing hands over the key and brings back the PC's SSH keys; a terminal opens with it; a command typed there runs; leaving and coming back finds the same tmux session with what was in it; a PC that shows another SSH key is refused; a key the PC doesn't know is refused. The tests of the screen from 0.1.0 pass as before. That a paired phone is told when the screen isn't shared, and can still be paired then, is tested on Phosphor Remote's side.

**Against Phosphor Remote 0.1.0** (its published source, built; the same script with `PHOSPHOR_REMOTE_IS=0.1.0`): the app's network code paired with the older PC and passed the whole test of the screen: pictures, a fresh picture on request, 500 pointer moves, a click, text with an emoji, the clipboard both ways, the second screen, and six quiet seconds kept alive by pings. The older PC hands over no terminal and doesn't say its name, so the terminal's test is skipped there and the name comes from the pairing link. Not run: the app itself on a device against 0.1.0.

**On Android 11** (an emulator without a graphics card, x86; `scripts/test-on-device.sh`): both keys made in the device's Keystore; pairing; a terminal on the real SSH server with the Keystore's key, a command run in it, the app left and opened again and the same session there; then the screen as in 0.1.0: VP8 video through Android's decoder with the right colors, a finger on the picture, quick taps on all four buttons. The SSH server's log shows the device's key accepted both times.

**The release build,** shrunk and signed with a throwaway key, by its own screens on the same emulator: the longer Settings page, pairing by typing, the PC's card with Terminal and Screen, the terminal with its two rows of keys, a command typed there that made a file on the PC, Ctrl with a letter, back, then the screen with its buttons and clicks. No crash, and nothing of the SSH library was missing after shrinking.

**Layouts and pictures:** the 15 pictures in `docs/screenshots` are drawn from the app's real screens in the sizes of a Pixel 10 Pro Fold, open, half open, closed sideways and upright, five of them of the terminal. They were looked at. The emulator's test image draws nothing to a screen, so there are no pictures from it.

## Bugs these tests found, fixed before release

- The terminal painted over its own top bar in one layout
- A PC that didn't share its screen answered a paired phone with "unknown device" (fixed in Phosphor Remote 0.2.0; the app shows the new answer's sentence)
- `scripts/test-with-pc.sh` ended with an error after its tests had passed, because stopping the helpers counted as a failure
- One pairing code was used by two tests, so the second could never pair

## What was tested in 0.1.0, and still holds

**Layouts:** more than 20,000 combinations of screen size, monitor shape, keyboard row and left-handed mode. Nothing leaves the screen, nothing overlaps, no mouse button gets too small.

**Touches and typing:** moving slowly and quickly, taps with one and two fingers, dragging, scrolling against zooming, keyboards that compose and correct words, Ctrl for one key.

**Against Phosphor Remote's real code:** pairing, a wrong and a used code, another key, pictures, mouse, text with an emoji, clipboard, two screens, staying connected when nothing happens.

## Not tested yet

- **Any real phone:** how the terminal and the screen feel, how much delay there is, heat and battery
- The phone's unlock before a PC opens. The emulator has no screen lock, so the question never came; only the path without one ran
- Fingers on the terminal on a real screen: scrolling back, two fingers for the letters' size, long press, and tmux's mouse mode under a finger. On the emulator the terminal was typed into, not touched
- On-screen keyboards in the terminal (Gboard and others), and Bluetooth keyboards
- Folding and unfolding while a terminal or the screen is open, and the half-open layout with a real hinge
- A PC whose SSH server has an Ed25519 key only: the sentence that explains it has a unit test, the case itself wasn't run
- H.264, which PCs with a graphics card send, and the low-latency decoder settings, which only real phones have
- The camera scanning the code, and "Paste a link" with a real clipboard
- Opening Steam Link from a PC's menu
- A real Tailscale network, mobile data, changing from Wi-Fi to mobile, and a terminal kept open over a bad line
- GrapheneOS, Android 12 and newer
- A screen reader

## Privacy and security check

2027-01-02, before the push, by the suite's fourth and fifth rules: every tracked file, the new commit and its message, and all 15 pictures by eye, for names of people, computers' own names and addresses, home folders, private mail addresses, keys and tokens.

- Found: examples in tests that used addresses and a name outside the suite's made-up set, and a test helper's folder that read like a home folder. None of them was a real one. They were replaced.
- The pictures show a made-up PC and account (`workstation`, `alex`, 100.101.102.103).
- From now on `NoLocalNamesTest` fails the build on such a name, and `scripts/tag-release.sh` refuses to sign a tag with a name git guessed.
- The mail addresses in the repository are those of other people's libraries, in their licence notices, and examples.


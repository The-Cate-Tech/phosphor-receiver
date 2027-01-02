# Changelog

## 0.2.0 (2027-01-02)

Needs Phosphor Remote 0.2.0 on the PC for the terminal. The screen works with 0.1.0 as before.

- **A terminal on the PC,** beside the screen: over SSH with a key made in Android's Keystore when pairing, and only the PC's own SSH keys accepted. Works while the PC is locked
- With tmux on the PC the terminal keeps running there, and the app comes back to it
- Two rows of keys a phone's keyboard lacks; a finger scrolls, two fingers change the letters' size; copy and paste; real keyboards
- **Paste a link** when pairing, for a phone that can't scan its own screen
- The phone's own unlock before a PC is opened, at most every five minutes; Settings can change that
- A PC's menu explains playing through Steam Link and opens it
- Pairing tells whether the PC gave a terminal, and why not if it didn't
- A PC that doesn't share its screen now says so, and no longer "unknown device"
- Less delay on phones whose video decoders have a low-latency mode
- For builders: a test that fails on a computer's own name anywhere in the repository; `scripts/test-with-pc.sh` starts an SSH server of its own; `scripts/set-signing-key.sh` wants the key's path and says why it stops; a release's notes say how it was made and what wasn't tested

## 0.1.0 (2027-01-01)

First release, as a beta.

- See and control a PC that runs Phosphor Remote, over Tailscale
- Layouts for an open foldable, a half-open one, a phone held sideways and one held upright; the picture is never covered
- A pointer like a trackpad's, left and right click, scroll arrows, dragging, two-finger scrolling and zoom
- Typing, with a row for Ctrl, Alt, Super, Esc, arrows and function keys; real keyboards work too
- Clipboard text on request, several monitors, three picture qualities, locking the PC
- Pairing by QR code or by typing

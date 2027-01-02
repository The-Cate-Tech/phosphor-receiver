# Phosphor Receiver: Decisions

Numbered, never renumbered. "Dennis" marks what Dennis Godowsky decided, on 2026-12-31 for D1 to D10 and on 2027-01-01 for D11 on; the rest is Claude's. Decisions about the connection itself are in [Phosphor Remote's DECISIONS.md](https://github.com/The-Cate-Tech/phosphor-remote/blob/main/DECISIONS.md).

### D1. Its own app and repository (Dennis)

Not part of Phosphor Link, which talks to Phosphor Local AI. App ID `org.catetech.phosphor.receiver`. Android only, as a signed APK; RPM and the other Linux packages don't apply.

### D2. Open foldables first, the Pixel 10 Pro Fold as the target (Dennis)

Opened, its screen is nearly square. A PC's picture fills the width and leaves almost half the screen free. That half holds a trackpad and the buttons.

### D3. Nothing covers the picture (Dennis asked for the buttons beside it)

`ui/Arrange.kt` is plain arithmetic, so a test can go through more than 18,000 combinations of screen size, monitor shape and options, and fail if anything overlaps. Phones are longer than a PC's picture, so held sideways the strips left and right cost nothing. Where space is short, the picture gives way and the buttons keep their size.

### D4. Like a mouse

Left button, wheel, right button, in that order. Held sideways, the clicks are under the right thumb and the scroll arrows under the left. Left-handed people can swap them.

### D5. Touching only moves the pointer (Dennis)

It moves like on a trackpad, from where it is: exact, and no finger on top of the target. Tapping to click and a pointer that jumps to the finger are settings.

### D6. The phone draws the pointer

The PC sends its shape and place beside the picture. While a finger moves, the phone draws it where the finger put it, without waiting for the PC.

### D7. Android's own decoder and TLS

Nothing of ours in native code, and no library for video or encryption: MediaCodec, and Android's TLS with a key from the Keystore.

### D8. Leaving the app disconnects

No service runs on in the background. Coming back connects again by itself. That costs a second and is worth it: nobody forgets an open PC in their pocket.

### D9. No links that open it

Phosphor Link pairs when its link is opened. Here a web page could talk you into it, so there's only scanning and typing.

### D10. TextureView instead of SurfaceView

It may cost one picture of delay. It can be zoomed and clipped cleanly and keeps its content while the phone is folded.

## 0.2.0

### D11. A terminal in the app itself (Dennis)

Dennis reached his PC's terminal from a tablet and a foldable through Termux, SSH keys made by hand and tmux, and asked for that to be part of the app. So a paired PC has two buttons: Terminal and Screen. The terminal talks to the PC's own SSH server; Phosphor Remote only hands over what both sides need when pairing ([its D16](https://github.com/The-Cate-Tech/phosphor-remote/blob/main/DECISIONS.md)).

### D12. The key never exists outside the Keystore

An ECDSA P-256 key is made in Android's Keystore when the first PC is paired. It signs there; the app never holds the private half, and nothing can export it. That rules out Ed25519 for the phone's own key, which the Keystore doesn't offer for signing on the Android versions this app supports. Every PC gets the same public key, and each PC can take it away by itself.

### D13. The PC's SSH keys come with pairing, and nothing else is accepted

SSH usually asks at the first connection whether a key is the right one, and people say yes. Here the PC's SSH keys arrive inside the pairing, which both sides have already proved to each other, so the first connection is checked like every later one. The app can check ECDSA and RSA keys. A PC that has only an Ed25519 key gets a plain sentence and no terminal, until the SSH library can check those without a second library.

### D14. JSch for SSH, Termux's emulator for what the terminal shows

Writing either anew would be the riskier choice.

- **SSH:** JSch in Matthias Wiedemann's maintained fork (BSD), pure Java, no native code. The lists of key exchanges, ciphers and checksums it may use are set by the app and hold only current ones.
- **The emulator:** the two libraries of Termux that turn a program's output into a screen of letters, which Termux's licence file names as Apache-2.0 in a repository that is otherwise GPLv3 only. They are in the source tree as they are, with two small changes marked and a notice beside them (`app/src/main/java/com/termux/README.md`). The part of Termux that starts programs on the phone isn't used: this terminal is on the PC.
- **The view** is the app's own: drawing, fingers, the keyboard, the extra keys.

### D15. tmux, if it's there

The terminal runs one command: join the tmux session `main`, or make it. So a lost connection or a pocketed phone loses nothing, and a tablet and a phone see the same session. The name can be changed in Settings. tmux's mouse mode is switched on for that session, because it is what lets a finger scroll back; a switch in Settings leaves tmux as the person set it up. Without tmux it's the account's own shell, and a line says that it ends with the connection.

### D16. A finger is a wheel, a tap is a click

One finger up or down becomes what the program at the other end understands: wheel turns where it asked for a mouse (tmux, editors), arrow keys on an alternate screen that didn't (`less`, `man`), and the terminal's own lines otherwise. Two rows of keys hold what a phone's keyboard lacks. Ctrl and Alt stay down for one key.

### D17. Leaving the app closes what can be closed safely

As in D8, nothing of the screen stays connected out of sight. A terminal with tmux is closed too, because tmux keeps it on the PC, and opened again when the app comes back. A terminal without tmux stays connected: closing it would end whatever is running there.

### D18. The phone's own unlock before a PC opens

A terminal is more than the screen: it works while the PC is locked. So before Terminal or Screen opens, the app asks for the phone's unlock (fingerprint, face or PIN), at most once in five minutes. Settings can make it every time, or never. A phone without a screen lock isn't asked, and the setting says why it should have one.

### D19. A pasted link, but still no link that opens the app

D9 stands: no link and no other app can start a pairing. But a phone that is also the only screen in reach can't scan its own display, so "Paste a link" takes the link that `phosphor-remote pair` printed, from the clipboard, when the person presses it. The address in it must be one of Tailscale's, as always.

### D20. Steam Link is Valve's, and stays that (Dennis: an extra)

A PC's menu explains how to play through Steam Link and opens that app, or its page in the store. Receiver sends no games and knows nothing of Steam.

### D21. No computer's own name in the repository

The suite's fifth rule. `NoLocalNamesTest` walks every file git knows and fails on a tailnet name, a prompt with an account and a computer, a home folder, a Tailscale address that isn't the made-up one, or a commit signed with a computer's name. `scripts/tag-release.sh` refuses to tag when git would sign with a guessed name. The pictures use one made-up set (`workstation`, `alex`).


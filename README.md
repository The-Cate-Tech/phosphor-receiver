# Phosphor Receiver

<img src="docs/icon.svg" width="128" align="right" alt="">

**Your PC on your phone: a terminal that keeps running, and the screen with a mouse under your thumbs.** Made for open foldables, and good on any phone or tablet.

It needs [Phosphor Remote](https://github.com/The-Cate-Tech/phosphor-remote) on the PC (Rocky or RHEL 10), and Tailscale on both. Part of the [Phosphor suite](https://github.com/The-Cate-Tech/phosphor-suite) by Dennis Godowsky, a.k.a. Cate-Tech.

![On an open foldable: a terminal on the PC, with a row of keys a phone's keyboard doesn't have](docs/screenshots/11-terminal.png)

*Drawn from the app's real screens in the sizes of a Pixel 10 Pro Fold. [More pictures](docs/screenshots).*

Works on GrapheneOS and any Android 10 or newer. No Google Play services, no account, no analytics, no crash reports.

## Install

1. On the phone, open [the newest release](https://github.com/The-Cate-Tech/phosphor-receiver/releases/latest) and tap `Phosphor-Receiver.apk`.
2. Android asks once whether your browser may install apps. Allow it.

Updates install over the old version: every release is signed with the same key. To check a download on a computer: `sha256sum -c SHA256SUMS --ignore-missing`.

## Pair

1. On the PC, open Phosphor Remote and press **Set up**, or type `phosphor-remote setup` in a terminal there. It gets Tailscale, the SSH server, the firewall and tmux ready.
2. Put Tailscale on the phone, with the same account.
3. On the PC, press **Pair a device**, or type `phosphor-remote pair`.
4. Here, press **Add a PC** and scan the code. Without a camera on the code, type the address and the code, or copy the link the PC's terminal printed and press **Paste a link**.

A PC you paired with version 0.1.0 has no terminal yet. Pair it once more to get one; the app says so on its card.

## The terminal

Press **Terminal** on a PC. It works while the PC is locked, and it doesn't need the screen to be shared.

| | |
|---|---|
| The two rows under it | Esc, Tab, Ctrl, Alt, arrows, Home, End, Page up and down, `/` and `-`. Ctrl and Alt hold for the next key |
| One finger up or down | scrolls back. In tmux and in programs like `less` it scrolls them |
| Two fingers apart or together | bigger or smaller letters |
| Tap | shows the keyboard. Where a program takes mouse clicks, it's a click |
| Long press, and the two buttons at the top | copy what's on the terminal, or paste the phone's clipboard |
| A real keyboard | works as on a PC, Ctrl and Alt included |

**With tmux on the PC** the terminal is one session that stays there. Put the phone away or lose the connection: what was running keeps running, and the next time you're back where you were. Phosphor Remote's setup installs it. Without tmux the terminal is a plain shell that ends with the connection, and the app says so.

**The key** for it is made in Android's Keystore when you pair, one for this phone, and can't be copied out. Nobody types a password.

## The screen

Press **Screen** on a PC that shares its screen.

![On an open foldable: the PC's screen on top, a trackpad below, and left click, scroll arrows and right click at the bottom](docs/screenshots/1-open.png)

| | |
|---|---|
| Slide on the picture or the pad | moves the pointer, like a laptop's trackpad |
| **Left click**, **Right click** | the buttons. Hold one and slide with another finger to drag |
| **▲ ▼** | scroll, and keep scrolling while held |
| Two fingers | scroll, or zoom when they move apart. The picture follows the pointer |
| Keyboard button | types on the PC, with Ctrl, Alt, Super, Esc, arrows and F1 to F12 in a row |
| Copy and paste buttons | bring the PC's copied text here, or send the phone's there. Only when you press |
| ⋮ | picture quality, lock the PC, disconnect |

Touching the picture only moves the pointer. **Tap to click** is a choice in Settings, with the pointer's speed, buttons for left-handed people, and a pointer that jumps to your finger. The picture is never covered: the buttons are beside or below it.

**Half open,** standing like a small laptop, the picture or the terminal is above the hinge and everything else below it.

**When the PC locks,** the picture stops. It can't be unlocked from here. That's on purpose, and [Phosphor Remote says why](https://github.com/The-Cate-Tech/phosphor-remote#the-screen). The terminal keeps working.

## Games

For games, Valve's Steam Link app is better than a picture of the desktop: it brings sound and the controller. A PC's menu here has **Games with Steam Link**, which says what to press on both sides and opens that app. Phosphor Remote opens the PC's firewall for it.

## What it doesn't do

No sound yet, and no files to or from the PC. It can't start, wake or unlock a PC, and it doesn't speak RDP or VNC. The terminal can check a PC's ECDSA and RSA keys; a PC whose SSH server has only an Ed25519 key of its own isn't supported yet, and the app says so. Rocky's SSH server has all three.

## Privacy and safety

It connects to the PCs you paired, over Tailscale, and to nothing else. The screen is encrypted a second time with keys that only your devices have; the terminal is SSH, and the app accepts only the SSH keys the PC showed it when you paired. Both of the phone's keys are made inside Android's Keystore and can't be read out. The app remembers the PCs' names, addresses, key fingerprints and your account's name there, and its settings; none of that goes into backups. When you leave the app, the screen disconnects. A terminal with tmux is closed here and goes on at the PC. One without tmux stays connected, because closing it would end what's running there.

Before a PC is opened, the app asks for the phone's own unlock (fingerprint, face or PIN), at most every five minutes. Settings can make that every time, or never. [SECURITY.md](SECURITY.md) has more.

**If you lose the phone,** remove it in Phosphor Remote on the PC, or type `phosphor-remote forget` and its name there. That works at once, for the screen and the terminal.

## Build it

JDK 17 or newer and the Android SDK (platform 35):

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleDebug
```

`scripts/test-with-pc.sh` tests against the real Phosphor Remote, whose source must be beside this folder, and against a real SSH server that it starts for itself. Releases and their key: [docs/RELEASING.md](docs/RELEASING.md).

## AI assistance

The code, documents and icon were written with AI models from Anthropic: 0.1.0 with Claude Opus 5.6, 0.2.0 with Claude Fable 5.2. Dennis Godowsky asked for the app, chose its name, the buttons off the picture, a pointer like a trackpad's with tapping off at first, and the Pixel 10 Pro Fold as the first target. For 0.2.0 he asked for a terminal on the PC, built into this app, and for Steam Link as an extra; he had used both by hand before, with Termux and tmux. The other choices are Claude's and marked so in [docs/DECISIONS.md](docs/DECISIONS.md). The tests in [docs/TESTING.md](docs/TESTING.md) were run by Claude; nobody has tried the app on a real phone yet. The app itself has no AI in it.

## More

[docs/DECISIONS.md](docs/DECISIONS.md) · [docs/TESTING.md](docs/TESTING.md) · [docs/ROADMAP.md](docs/ROADMAP.md) · [docs/LICENSING.md](docs/LICENSING.md) · [docs/RELEASING.md](docs/RELEASING.md) · [SECURITY.md](SECURITY.md) · [CHANGELOG.md](CHANGELOG.md) · [CONTRIBUTING.md](CONTRIBUTING.md) · [AI-POLICY.md](AI-POLICY.md) · [TRADEMARKS.md](TRADEMARKS.md)

GPL-3.0-or-later. Copyright (C) 2026 Dennis Walter Godowsky.

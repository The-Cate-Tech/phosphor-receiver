# Phosphor Receiver

<img src="docs/icon.svg" width="128" align="right" alt="">

**Your PC's screen on your phone, with a mouse under your thumbs.** Made for open foldables, and good on any phone held sideways. The picture is never covered: the buttons are beside or below it.

It needs [Phosphor Remote](https://github.com/The-Cate-Tech/phosphor-remote) on the PC (Rocky or RHEL 10), and Tailscale on both. Part of the [Phosphor suite](https://github.com/The-Cate-Tech/phosphor-suite) by Dennis Godowsky, a.k.a. Cate-Tech.

![On an open foldable: the PC's screen on top, a trackpad below, and left click, scroll arrows and right click at the bottom](docs/screenshots/1-open.png)

*Drawn from the app's real screens in the sizes of a Pixel 10 Pro Fold. [More pictures](docs/screenshots).*

Works on GrapheneOS and any Android 10 or newer. No Google Play services, no account, no analytics, no crash reports.

## Install

1. On the phone, open [the newest release](https://github.com/The-Cate-Tech/phosphor-receiver/releases/latest) and tap `Phosphor-Receiver.apk`.
2. Android asks once whether your browser may install apps. Allow it.

Updates install over the old version: every release is signed with the same key. To check a download on a computer: `sha256sum -c SHA256SUMS --ignore-missing`.

## Pair

1. Put Tailscale on the PC and the phone, with the same account.
2. On the PC, in Phosphor Remote, switch sharing on and press **Pair a device**.
3. Here, press **Add a PC** and scan the code, or type the address and the code.

## Use

| | |
|---|---|
| Slide on the picture or the pad | moves the pointer, like a laptop's trackpad |
| **Left click**, **Right click** | the buttons. Hold one and slide with another finger to drag |
| **▲ ▼** | scroll, and keep scrolling while held |
| Two fingers | scroll, or zoom when they move apart. The picture follows the pointer |
| Keyboard button | types on the PC, with Ctrl, Alt, Super, Esc, arrows and F1 to F12 in a row |
| Copy and paste buttons | bring the PC's copied text here, or send the phone's there. Only when you press |
| ⋮ | picture quality, lock the PC, disconnect |

Touching the picture only moves the pointer. **Tap to click** is a choice in Settings, with the pointer's speed, buttons for left-handed people, and a pointer that jumps to your finger.

**Half open,** standing like a small laptop, the picture is above the hinge and everything else below it.

**When the PC locks,** the picture stops. It can't be unlocked from here. That's on purpose, and [Phosphor Remote says why](https://github.com/The-Cate-Tech/phosphor-remote#while-youre-away).

## What it doesn't do

No sound yet. It can't start, wake or unlock a PC, and it doesn't speak RDP or VNC.

## Privacy and safety

It connects to the PCs you paired, over Tailscale, and to nothing else. Everything is encrypted a second time with keys that only your devices have. The phone's key is made inside Android's Keystore and can't be read out. The app remembers the PCs' names, addresses and key fingerprints, and its settings; none of that goes into backups. When you leave the app, it disconnects. [SECURITY.md](SECURITY.md) has more.

**If you lose the phone,** remove it in Phosphor Remote on the PC. That works at once.

## Build it

JDK 17 or newer and the Android SDK (platform 35):

```bash
echo "sdk.dir=$HOME/Android/Sdk" > local.properties
./gradlew testDebugUnitTest assembleDebug
```

`scripts/test-with-pc.sh` tests against the real Phosphor Remote, whose source must be beside this folder. Releases and their key: [docs/RELEASING.md](docs/RELEASING.md).

## AI assistance

The code, documents and icon were written with Claude Opus 5.6 (Anthropic). Dennis Godowsky asked for the app, chose its name, the buttons off the picture, a pointer like a trackpad's with tapping off at first, and the Pixel 10 Pro Fold as the first target; the other choices are Claude's and marked so in [docs/DECISIONS.md](docs/DECISIONS.md). The tests in [docs/TESTING.md](docs/TESTING.md) were run by Claude. The app itself has no AI in it.

## More

[docs/DECISIONS.md](docs/DECISIONS.md) · [docs/TESTING.md](docs/TESTING.md) · [docs/ROADMAP.md](docs/ROADMAP.md) · [docs/LICENSING.md](docs/LICENSING.md) · [docs/RELEASING.md](docs/RELEASING.md) · [SECURITY.md](SECURITY.md) · [CHANGELOG.md](CHANGELOG.md) · [CONTRIBUTING.md](CONTRIBUTING.md) · [TRADEMARKS.md](TRADEMARKS.md)

GPL-3.0-or-later. Copyright (C) 2026 Dennis Walter Godowsky.

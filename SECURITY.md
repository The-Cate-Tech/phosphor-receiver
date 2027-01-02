# Security

## Reporting

Please report security problems privately: open the [Security tab](https://github.com/The-Cate-Tech/phosphor-receiver/security) and choose **Report a vulnerability**. If that button isn't there, open an issue that only asks for a private contact, and leave the details out of it.

## How it's built

- **The screen:** TLS 1.3 to the PC, with a key on each side. Any PC that shows another key than the one you paired with is refused before a word is said.
- **The terminal:** SSH to the PC's own SSH server. The app accepts only the SSH keys that the PC showed it inside the pairing, from the first connection on; there is no "trust this key?" question to say yes to. It signs in with a key and never with a password.
- Both of the phone's keys are made in Android's Keystore, in the phone's security chip where it has one, and can't be read out or copied to another device. On the PC, the terminal's key is good for a terminal only, and only from Tailscale's addresses.
- It only connects to Tailscale's addresses. Your home network is a setting, off at first.
- Pairing proves both sides to each other. The code never travels.
- No link and no other app can make it pair or connect. You scan, type, or paste a link yourself.
- Before a PC is opened, the app asks for the phone's own unlock, at most every five minutes unless you change that.
- What you type isn't learned by your keyboard, as far as the keyboard respects Android's request.
- The list of recent apps doesn't show the PC's screen or terminal (Android 13 and newer). Blocking screenshots altogether is a setting.
- Text from the PC is marked as sensitive, so Android doesn't show it when it's copied.
- Out of sight, the screen disconnects, and a terminal that tmux keeps is closed here.

## What it can't protect you from

- **Anyone who can unlock this phone can open your PC's terminal with this app,** also while the PC is locked, and do there whatever you can. Set a screen lock on the phone, and remove the phone in Phosphor Remote if you lose it.
- With "Never" chosen for the unlock question, and on a phone without a screen lock, holding the unlocked phone is enough.
- A terminal without tmux stays connected while the app is out of sight, so that nothing running there is lost.
- What the terminal shows stays in the phone's memory while it's open, and in tmux on the PC.
- The SSH library (JSch) and the terminal emulator (from Termux) are other people's code, compiled into the app. They only talk to PCs you paired.

## How this is checked

Unit tests, and tests against the real Phosphor Remote and a real SSH server: a wrong code, a used code, another PC at the same address, a wrong SSH key on the PC's side, a key the PC doesn't know. A weekly scan looks for leaked secrets (gitleaks). This app has had no outside security review.

## Supported versions

Only the newest release gets fixes.

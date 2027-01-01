# Security

## Reporting

Please report security problems privately: open the [Security tab](https://github.com/The-Cate-Tech/phosphor-receiver/security) and choose **Report a vulnerability**. If that button isn't there, open an issue that only asks for a private contact, and leave the details out of it.

## How it's built

- TLS 1.3 to the PC, with a key on each side. Any PC that shows another key than the one you paired with is refused before a word is said.
- The phone's key is made in Android's Keystore, in the phone's security chip where it has one, and can't be read out.
- It only connects to Tailscale's addresses. Your home network is a setting, off at first.
- Pairing proves both sides to each other. The code never travels.
- No link and no other app can make it pair or connect. You scan or type.
- What you type isn't learned by your keyboard, as far as the keyboard respects Android's request.
- The list of recent apps doesn't show the PC's screen (Android 13 and newer). Blocking screenshots altogether is a setting.
- Text from the PC is marked as sensitive, so Android doesn't show it when it's copied.
- Out of sight means disconnected.

## What it can't protect you from

Anyone who can unlock this phone can open your PC with this app. Remove the phone in Phosphor Remote if you lose it.

## How this is checked

Unit tests, and a test against the real Phosphor Remote: a wrong code, a used code, another PC at the same address. A weekly scan looks for leaked secrets (gitleaks). This app has had no outside security review.

## Supported versions

Only the newest release gets fixes.

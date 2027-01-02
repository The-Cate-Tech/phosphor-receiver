#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
# Gives this repository's builds Phosphor Receiver's own Android signing key, as encrypted
# GitHub secrets. Asks for the password itself; nothing is printed or written to disk.
#
#   scripts/set-signing-key.sh /path/to/phosphor-receiver-release.jks
#
# Receiver has a key of its own (docs/RELEASING.md). There is no default place for it: a
# script that guesses a key file may pick the wrong app's.
set -uo pipefail
repo=The-Cate-Tech/phosphor-receiver
die() { echo "set-signing-key: $*" >&2; exit 1; }
key=${1:-}
[ -n "$key" ] || die "give the key file: scripts/set-signing-key.sh /path/to/phosphor-receiver-release.jks"
[ -f "$key" ] || die "there's no key file at $key"
command -v keytool >/dev/null || die "keytool isn't installed (sudo dnf install java-21-openjdk-headless)"
command -v gh >/dev/null || die "gh isn't installed (sudo dnf install gh), or you aren't signed in (gh auth login)"
read -rsp "Password of $(basename "$key"): " pass; echo
[ -n "$pass" ] || die "no password was typed. Nothing was changed."
# 0.1.0 stopped here without a word when the password was wrong: the shell ended the script
# at the failing command before its own message could be printed.
listing=$(PASS=$pass keytool -list -keystore "$key" -storepass:env PASS 2>&1) \
    || die "that password doesn't open $(basename "$key"). Nothing was changed."
alias=$(printf '%s\n' "$listing" | sed -n 's/^\([^,]*\),.*PrivateKeyEntry.*/\1/p' | head -1)
[ -n "$alias" ] || die "$(basename "$key") opened, but holds no private key. Nothing was changed."
base64 -w0 "$key" | gh secret set PHOSPHOR_KEYSTORE_B64 -R "$repo" || die "GitHub didn't take the key (gh auth status says why)"
printf %s "$pass" | gh secret set PHOSPHOR_KEYSTORE_PASSWORD -R "$repo" || die "GitHub didn't take the password"
printf %s "$pass" | gh secret set PHOSPHOR_KEY_PASSWORD -R "$repo" || die "GitHub didn't take the password"
printf %s "$alias" | gh secret set PHOSPHOR_KEY_ALIAS -R "$repo" || die "GitHub didn't take the key's name"
echo "Done: $repo can sign releases with \"$alias\"."

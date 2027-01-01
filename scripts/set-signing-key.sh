#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
# Gives this repository's builds the suite's Android signing key, as encrypted GitHub secrets.
# Asks for the password itself; nothing is printed or written to disk.
set -euo pipefail
repo=The-Cate-Tech/phosphor-receiver
key=${1:-$HOME/phosphor-link-release.jks}
[ -f "$key" ] || { echo "No key file at $key. Give its place: scripts/set-signing-key.sh /path/to/key.jks" >&2; exit 1; }
read -rsp "Password of $(basename "$key"): " pass; echo
alias=$(PASS=$pass keytool -list -keystore "$key" -storepass:env PASS 2>/dev/null | sed -n 's/^\([^,]*\),.*PrivateKeyEntry.*/\1/p' | head -1)
[ -n "$alias" ] || { echo "That password doesn't open the key file, or keytool isn't installed (sudo dnf install java-21-openjdk-headless)." >&2; exit 1; }
base64 -w0 "$key" | gh secret set PHOSPHOR_KEYSTORE_B64 -R "$repo"
printf %s "$pass" | gh secret set PHOSPHOR_KEYSTORE_PASSWORD -R "$repo"
printf %s "$pass" | gh secret set PHOSPHOR_KEY_PASSWORD -R "$repo"
printf %s "$alias" | gh secret set PHOSPHOR_KEY_ALIAS -R "$repo"
echo "Done: $repo can sign releases with \"$alias\"."

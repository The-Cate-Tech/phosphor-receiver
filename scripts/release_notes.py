#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
"""A release's notes: its CHANGELOG.md entry, how to get and check the APK, and how the
release was made: from which commit, where it was built, and what was and wasn't tested.
The last comes from the first paragraph of docs/TESTING.md, so keep that one true."""
import os
import pathlib
import re
import subprocess
import sys

tag = sys.argv[1]
version = tag.removeprefix("v")
root = pathlib.Path(__file__).resolve().parents[1]
text = root.joinpath("CHANGELOG.md").read_text()
m = re.search(rf"^## {re.escape(version)} .*?$(.*?)(?=^## |\Z)", text, re.M | re.S)
if not m:
    sys.exit(f"CHANGELOG.md has no entry for {version}")
repo = "The-Cate-Tech/phosphor-receiver"
print(m.group(1).strip())
print(f"""
---

## Download

[`Phosphor-Receiver-{version}.apk`](https://github.com/{repo}/releases/download/{tag}/Phosphor-Receiver-{version}.apk): see and control your PC from your phone, over Tailscale. The PC needs [Phosphor Remote](https://github.com/The-Cate-Tech/phosphor-remote).

Open this page on the phone, tap the APK, and allow your browser to install apps when
Android asks (once). Updates install over the top: every release is signed with the same
key. `https://github.com/{repo}/releases/latest/download/Phosphor-Receiver.apk` is always the
newest. To check a download on a computer: `sha256sum -c SHA256SUMS --ignore-missing`.
""")

# How it was made. No build log goes here: logs carry names of accounts and folders.
commit = os.environ.get("GITHUB_SHA") or subprocess.run(
    ["git", "-C", str(root), "rev-parse", "HEAD"], capture_output=True, text=True
).stdout.strip()
if os.environ.get("GITHUB_ACTIONS"):
    image = os.environ.get("ImageOS", "")
    where = "Built and signed by GitHub" + (f" (its runner image {image})" if image else "")
    checks = ", after the unit tests, the licence check and a debug build had passed there"
else:
    where, checks = "Not built by GitHub", ""
tests = root.joinpath("docs/TESTING.md").read_text().split("\n\n")
said = next((p.strip() for p in tests[1:] if p.strip() and not p.lstrip().startswith("#")), "")
print(f"""## How this release was made

- Version {version}, from commit [`{commit[:12]}`](https://github.com/{repo}/commit/{commit})
- {where}{checks}. The key is Phosphor Receiver's own; the APK's SHA-256 is in `SHA256SUMS`
- What was tested, and what wasn't, is in [docs/TESTING.md](https://github.com/{repo}/blob/{tag}/docs/TESTING.md). It begins:

> {said}
""")

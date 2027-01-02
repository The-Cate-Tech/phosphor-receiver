#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
"""The APK carries its licences (app/src/main/assets/licenses/): every library the app
builds with has a line in NOTICES.md, every file NOTICES.md names is there, and the GPL
text is the repository's LICENSE. CI runs this; it fails the build when one slips."""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
LIC = ROOT / "app/src/main/assets/licenses"
KNOWN = {  # a Gradle dependency -> the words its line in NOTICES.md must have
    "androidx.compose": "Jetpack Compose", "androidx.activity": "AndroidX",
    "androidx.lifecycle": "AndroidX", "org.jetbrains.kotlinx:kotlinx-coroutines": "kotlinx.coroutines",
    "org.jetbrains.kotlinx:kotlinx-serialization": "kotlinx.serialization",
    "com.google.zxing:core": "ZXing core", "com.journeyapps:zxing-android-embedded": "zxing-android-embedded",
    "androidx.window": "AndroidX", "androidx.biometric": "AndroidX",
    "com.github.mwiede:jsch": "JSch",
}
errors = []
notices = (LIC / "NOTICES.md").read_text()
gradle = (ROOT / "app/build.gradle.kts").read_text()
for dep in re.findall(r'^\s*implementation\((?:platform\()?(?:files\()?"([^"]+)"', gradle, re.M):
    key = next((k for k in KNOWN if k in dep), None)
    if key is None:
        errors.append(f"{dep}: unknown here; add its licence to NOTICES.md and KNOWN")
    elif KNOWN[key] not in notices:
        errors.append(f"{dep}: no line in NOTICES.md")
if (LIC / "COPYING.txt").read_text() != (ROOT / "LICENSE").read_text():
    errors.append("COPYING.txt differs from LICENSE")
inside = notices.split("## What's inside")[1]
for name in set(re.findall(r"(?<![\w./-])([\w./-]+\.(?:txt|md)|[\w./-]+/LICENSE)\b", inside)):
    if not (LIC / name).exists():
        errors.append(f"NOTICES.md names {name}, which isn't there")
# Source that was copied in, not a Gradle dependency: it has to be named too.
if (ROOT / "app/src/main/java/com/termux").exists() and "Termux" not in notices:
    errors.append("app/src/main/java/com/termux: no line in NOTICES.md")
if errors:
    sys.exit("licence check failed:\n  " + "\n  ".join(errors))
print("licences: every library is listed, every named file is there")

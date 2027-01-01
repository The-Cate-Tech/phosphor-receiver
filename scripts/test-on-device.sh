#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
# A whole visit on the phone or emulator that adb sees: the Keystore, pairing, live video and
# touches, against Phosphor Remote's pretend PC on this computer. SECONDS_TO_WAIT for slow ones.
# It uses a debug build, which can't be installed over a release: remove the app first.
set -euo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}
pc=${PRETEND_PC:-../phosphor-remote/target/debug/examples/pretend-pc}
[ -x "$pc" ] || { echo "First: cd ../phosphor-remote && cargo build --example pretend-pc" >&2; exit 1; }
log=$(mktemp)
"$pc" 127.0.0.1:8769 > "$log" &
trap 'kill $! 2>/dev/null; $adb reverse --remove tcp:8769 2>/dev/null; rm -f "$log"' EXIT
for _ in $(seq 50); do [ -s "$log" ] && break; sleep 0.1; done
link=$(head -1 "$log")
./gradlew --no-daemon -q assembleDebug assembleDebugAndroidTest
$adb install -r -g app/build/outputs/apk/debug/app-debug.apk
$adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
$adb reverse tcp:8769 tcp:8769
out=$($adb shell am instrument -w -e link "'$link'" -e seconds "${SECONDS_TO_WAIT:-30}" org.catetech.phosphor.receiver.test/androidx.test.runner.AndroidJUnitRunner)
echo "$out"
for want in 'move 0' 'wheel 0 -1' 'wheel 0 1' 'Left true' 'Left false' 'Right true' 'Right false' 'sym 0x6f true'; do
    grep -q "^did $want" "$log" || { echo "The PC never heard: $want" >&2; exit 1; }
done
echo "The PC heard everything."
[ -z "${SHOT:-}" ] || $adb exec-out run-as org.catetech.phosphor.receiver cat files/live.png > "$SHOT"
grep -q '^OK (1 test)' <<< "$out"

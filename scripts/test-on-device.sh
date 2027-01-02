#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
# A whole visit on the phone or emulator that adb sees: the Keystore, pairing, live video and
# touches, against Phosphor Remote's pretend PC on this computer; and a terminal, opened with the
# key from the device's Keystore on an SSH server that the test starts for itself
# (scripts/lib-pretend.sh). SECONDS_TO_WAIT for slow ones. SHOT and SHOT_TERMINAL: where to put
# the app's own pictures of the two (black on an emulator image that draws nothing, such
# as Android's "ATD" ones).
# It uses a debug build, which can't be installed over a release: remove the app first.
set -euo pipefail
cd "$(dirname "$0")/.."
adb=${ADB:-adb}
. scripts/lib-pretend.sh
pretend_start 127.0.0.1:8769
log=$PRETEND_LOG
./gradlew --no-daemon -q assembleDebug assembleDebugAndroidTest
$adb install -r -g app/build/outputs/apk/debug/app-debug.apk
$adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
$adb reverse tcp:8769 tcp:8769
terminal=no
if [ -n "$PRETEND_SSH_PORT" ]; then
    # The device reaches the tests' own SSH server at its own 127.0.0.1, as it does the PC.
    $adb reverse "tcp:$PRETEND_SSH_PORT" "tcp:$PRETEND_SSH_PORT"
    terminal=yes
fi
trap '$adb reverse --remove-all 2>/dev/null; pretend_stop' EXIT
out=$($adb shell am instrument -w -e link "'$PRETEND_LINK'" -e terminal $terminal -e seconds "${SECONDS_TO_WAIT:-30}" org.catetech.phosphor.receiver.test/androidx.test.runner.AndroidJUnitRunner)
echo "$out"
for want in 'move 0' 'wheel 0 -1' 'wheel 0 1' 'Left true' 'Left false' 'Right true' 'Right false' 'sym 0x6f true'; do
    grep -q "^did $want" "$log" || { echo "The PC never heard: $want" >&2; exit 1; }
done
echo "The PC heard everything."
if [ "$terminal" = yes ]; then
    grep -q "^paired Device test terminal=true" "$log" || { echo "The PC didn't give the device a terminal." >&2; exit 1; }
    grep -q "Accepted publickey" "$PRETEND_DIR/sshd.log" || { echo "The SSH server never let the device's key in." >&2; exit 1; }
    echo "The SSH server let the device's key in, and the terminal worked."
fi
[ -z "${SHOT:-}" ] || $adb exec-out run-as org.catetech.phosphor.receiver cat files/live.png > "$SHOT"
[ -z "${SHOT_TERMINAL:-}" ] || [ "$terminal" != yes ] || $adb exec-out run-as org.catetech.phosphor.receiver cat files/terminal.png > "$SHOT_TERMINAL"
grep -q '^OK (1 test)' <<< "$out"

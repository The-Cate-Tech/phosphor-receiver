#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
# The unit tests, with one more: pairing, pictures, mouse and clipboard against the real
# Phosphor Remote, on this computer only. Needs its source beside this one and Rust, or
# PRETEND_PC pointing to its example "pretend-pc", already built.
set -euo pipefail
cd "$(dirname "$0")/.."
pc=${PRETEND_PC:-}
if [ -z "$pc" ]; then
    (cd ../phosphor-remote && cargo build --example pretend-pc)
    pc=../phosphor-remote/target/debug/examples/pretend-pc
fi
log=$(mktemp)
$pc 127.0.0.1:0 > "$log" &
trap 'kill $! 2>/dev/null; rm -f "$log"' EXIT
for _ in $(seq 50); do [ -s "$log" ] && break; sleep 0.1; done
PHOSPHOR_REMOTE_LINK=$(head -1 "$log") PHOSPHOR_REMOTE_LOG=$log ./gradlew --no-daemon testDebugUnitTest --tests '*NetTest*' --rerun "$@"

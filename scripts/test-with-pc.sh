#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
# The unit tests, with two more that need something to talk to, on this computer only:
#   - pairing, pictures, mouse and clipboard against the real Phosphor Remote (its pretend PC);
#   - a real terminal: pairing hands over a key, and a terminal opens with it on a real SSH
#     server that this script starts for itself (scripts/lib-pretend.sh says how, and why
#     nothing of yours is touched).
# Needs Phosphor Remote's source beside this one and Rust, or PRETEND_PC pointing to its
# example "pretend-pc", already built. For the terminal also openssh-server, and tmux if the
# part with tmux is to run.
#
# Against an older PC: build "pretend-pc" from Phosphor Remote 0.1.0's source, point PRETEND_PC
# at it and set PHOSPHOR_REMOTE_IS=0.1.0. That version has no terminal and doesn't say its
# name, so the terminal's test is skipped and the name isn't expected.
set -euo pipefail
cd "$(dirname "$0")/.."
. scripts/lib-pretend.sh
pretend_start 127.0.0.1:0
PHOSPHOR_REMOTE_LINK=$PRETEND_LINK PHOSPHOR_REMOTE_LOG=$PRETEND_LOG ./gradlew --no-daemon testDebugUnitTest --tests '*NetTest*' --tests '*SshTest*' --rerun "$@"

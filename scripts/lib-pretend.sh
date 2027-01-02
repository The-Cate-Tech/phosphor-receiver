# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
# For the test scripts, which read this file in. Starts, on this computer only:
#   - Phosphor Remote's pretend PC (its real host, with a painted screen), and
#   - an SSH server of the tests' own: as you, on a port of its own, with a key of its own.
# Nothing of yours is touched: the pretend PC gets a home folder of its own, so the key it
# writes for the terminal goes into a throwaway authorized_keys, and tmux gets its own corner.
#
#   pretend_start ADDRESS:PORT     sets PRETEND_LINK, PRETEND_LOG and PRETEND_SSH_PORT
#                                  (empty if no SSH server is installed here: then the
#                                  terminal's tests are skipped and say so)
#
# PRETEND_PC: the pretend PC, already built. Otherwise it's built from ../phosphor-remote.
# TMPDIR: where the throwaway files go.

pretend_start() {
    local at=$1 pc=${PRETEND_PC:-} sshd
    if [ -z "$pc" ]; then
        (cd ../phosphor-remote && cargo build --example pretend-pc)
        pc=../phosphor-remote/target/debug/examples/pretend-pc
    fi
    PRETEND_DIR=$(mktemp -d)
    PRETEND_LOG=$PRETEND_DIR/pc.log
    PRETEND_SSH_PORT=
    PRETEND_PIDS=
    trap pretend_stop EXIT
    sshd=$(command -v sshd || true)
    [ -n "$sshd" ] || for sshd in /usr/sbin/sshd /usr/local/sbin/sshd ""; do [ -x "$sshd" ] && break; done
    if [ -n "$sshd" ] && command -v ssh-keygen >/dev/null; then
        local port
        port=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1])')
        mkdir -p "$PRETEND_DIR/etc" "$PRETEND_DIR/pc-home" "$PRETEND_DIR/tmux"
        ssh-keygen -q -t ecdsa -b 256 -N '' -C '' -f "$PRETEND_DIR/etc/ssh_host_ecdsa_key"
        cat > "$PRETEND_DIR/sshd_config" <<CONF
Port $port
ListenAddress 127.0.0.1
HostKey $PRETEND_DIR/etc/ssh_host_ecdsa_key
PidFile $PRETEND_DIR/sshd.pid
AuthorizedKeysFile $PRETEND_DIR/pc-home/.ssh/authorized_keys
PasswordAuthentication no
KbdInteractiveAuthentication no
UsePAM no
StrictModes no
PermitRootLogin prohibit-password
SetEnv TMUX_TMPDIR=$PRETEND_DIR/tmux
LogLevel VERBOSE
CONF
        "$sshd" -D -e -f "$PRETEND_DIR/sshd_config" 2> "$PRETEND_DIR/sshd.log" &
        PRETEND_PIDS="$PRETEND_PIDS $!"
        PRETEND_SSH_PORT=$port
    else
        echo "No SSH server is installed here (openssh-server): the terminal's tests are skipped." >&2
    fi
    HOME=$PRETEND_DIR/pc-home PRETEND_SSH_PORT=$PRETEND_SSH_PORT PRETEND_SSH_DIR=$PRETEND_DIR/etc $pc "$at" > "$PRETEND_LOG" &
    PRETEND_PIDS="$PRETEND_PIDS $!"
    for _ in $(seq 80); do [ -s "$PRETEND_LOG" ] && break; sleep 0.1; done
    PRETEND_LINK=$(head -1 "$PRETEND_LOG")
    [ -n "$PRETEND_LINK" ] || { echo "The pretend PC didn't start." >&2; return 1; }
    export PRETEND_SSH_PORT
}

pretend_stop() {
    # Runs as the script ends. Nothing here may fail: with "set -e" that would become the
    # script's own result, and a passed test would read as a failed one.
    # shellcheck disable=SC2086
    kill $PRETEND_PIDS 2>/dev/null || true
    TMUX_TMPDIR=$PRETEND_DIR/tmux tmux kill-server 2>/dev/null || true
    [ -n "${PRETEND_KEEP:-}" ] || rm -rf "$PRETEND_DIR"
}

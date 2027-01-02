#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Dennis Walter Godowsky
#
# Tag the version in app/build.gradle.kts and push the tag: GitHub then builds, signs and
# publishes the release (.github/workflows/build.yml). Run on main, after pushing.
#
# It refuses when there's no CHANGELOG entry for the version, when the tag exists, when there
# are uncommitted changes, when main isn't GitHub's main, and when git has no name and address
# of its own to sign the tag with, or one that is this computer's: a tag says who made it, in
# public, for good. Left to itself git signs as ACCOUNT@COMPUTER (the suite's rule of
# 2027-01-01: no computer's own name in any repository).
set -euo pipefail
cd "$(dirname "$0")/.."
die() { echo "tag-release: $*" >&2; exit 1; }
version=$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts)
tag="v$version"
grep -q "^## $version " CHANGELOG.md || die "CHANGELOG.md has no '## $version' entry: write it first"
[ -z "$(git status --porcelain)" ] || die "uncommitted changes: commit and push first"
git fetch -q origin main --tags
[ "$(git rev-parse HEAD)" = "$(git rev-parse origin/main)" ] || die "main isn't pushed (or is behind): git pull / git push first"
git rev-parse -q --verify "refs/tags/$tag" >/dev/null && die "$tag already exists: raise versionName (and versionCode) in app/build.gradle.kts"

# who the tag will say made it
name="$(git config user.name || true)"
mail="$(git config user.email || true)"
pc="$(hostname 2>/dev/null | tr 'A-Z' 'a-z' || true)"
host="$(printf '%s' "${mail##*@}" | tr 'A-Z' 'a-z')"
local_mail=0
case "$host" in
    ""|*.lan|*.local|*.localdomain|*.internal|*.home|*.home.arpa|*.ts.net|localhost) local_mail=1 ;;
    *.*) ;;
    *) local_mail=1 ;;
esac
[ -n "$pc" ] && { [ "$host" = "$pc" ] || [ "$host" = "${pc%%.*}" ]; } && local_mail=1
if [ -z "$name" ] || [ -z "$mail" ] || [ "$local_mail" = 1 ]; then
    die "git has no name and address of your own for this tag (or one that names this computer).
Set them once, with your GitHub no-reply address:
    git config --global user.name \"Your Name\"
    git config --global user.email \"ID+USER@users.noreply.github.com\"
    git config --global user.useConfigOnly true
Nothing was tagged."
fi

git tag -a "$tag" -m "Phosphor Receiver $version"
git push -q origin "$tag"
echo "Tagged $tag. GitHub is building it: https://github.com/The-Cate-Tech/phosphor-receiver/actions"

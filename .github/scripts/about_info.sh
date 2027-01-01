#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 Lucas04-nhr
# Writes the data for the About section of the app into its assets, before Gradle builds it:
# - about.json: the repository, the commit and the maintainer's GitHub profile
# - avatars/<login>.png: the maintainer's avatar
#
# Needs GH_TOKEN, GITHUB_REPOSITORY and GITHUB_SHA (set in GitHub Actions), gh, jq and curl.
set -euo pipefail

out="app/src/main/assets/about"
login=Lucas04-nhr

rm -rf "$out"
mkdir -p "$out/avatars"
people="$(mktemp)"
trap 'rm -f "$people"' EXIT

repo="$(gh api "repos/$GITHUB_REPOSITORY")"
if user="$(gh api "users/$login")"; then
  login="$(jq -r .login <<< "$user")"
  avatar="avatars/$login.png"
  # avatar_url already has a query string (?v=4)
  if ! curl -fsSL --retry 3 -o "$out/$avatar" "$(jq -r .avatar_url <<< "$user")&s=128"; then
    echo "::warning title=About page::Could not download the avatar of $login."
    rm -f "$out/$avatar"
    avatar=""
  fi
  jq -c --arg avatar "$avatar" \
    '{login, name: (.name // .login), url: .html_url, avatar: $avatar}' \
    <<< "$user" >> "$people"
else
  echo "::warning title=About page::Could not read the GitHub user $login; using the app's fallback profile."
fi

jq -n --argjson repo "$repo" --arg commit "$GITHUB_SHA" \
  --slurpfile people "$people" '{
    repository: $repo.full_name,
    url: $repo.html_url,
    commit: $commit,
    contributors: $people
  }' > "$out/about.json"

jq -r '"\(.repository): \(.contributors | map(.login) | join(", "))"' "$out/about.json"

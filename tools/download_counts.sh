#!/usr/bin/env bash
# Prints one CSV line per release APK: date,tag,file,downloads
# GitHub only keeps a running total, so append the output to a file regularly to see the trend:
#   tools/download_counts.sh >> downloads.csv
set -euo pipefail
repo="${1:-kkedia803/pocket-todo}"
today="$(date -u +%F)"
gh api "repos/$repo/releases?per_page=100" \
  --jq '.[] | .tag_name as $tag | .assets[] | select(.name | endswith(".apk")) | [$tag, .name, .download_count] | @csv' |
  while IFS= read -r line; do printf '%s,%s\n' "$today" "$line"; done

#!/usr/bin/env bash
# Publishes docs/PRIVACY.md to the releases repo, where the app's "Privacy policy" link points.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REPO=$(grep -oP 'name="update_repo"[^>]*>\K[^<]+' "$ROOT/app/src/main/res/values/config.xml")
CONTENT=$(base64 -w0 "$ROOT/docs/PRIVACY.md")
SHA=$(GH_PAGER=cat gh api "repos/$REPO/contents/PRIVACY.md" -q .sha 2>/dev/null || true)
ARGS=(-X PUT "repos/$REPO/contents/PRIVACY.md" -f message="Update privacy policy" -f content="$CONTENT")
[ -n "$SHA" ] && ARGS+=(-f sha="$SHA")
GH_PAGER=cat gh api "${ARGS[@]}" -q .content.html_url

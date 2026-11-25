#!/usr/bin/env bash
# Builds a signed release and publishes it as a GitHub release. Every installed copy of the app
# sees an "Update" popup the next time it opens with internet.
#
# Usage: ./tools/release.sh "What changed in this version"
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

NOTES="${1:-}"
if [ -z "$NOTES" ]; then echo "Give release notes: ./tools/release.sh \"Fixed the backlog chart\"" >&2; exit 1; fi
if [ ! -f secrets/keystore.properties ]; then
  echo "secrets/keystore.properties is missing. See README, section 'Signing'." >&2; exit 1
fi
REPO=$(grep -oP 'name="update_repo"[^>]*>\K[^<]+' app/src/main/res/values/config.xml)
if [[ "$REPO" == OWNER/* ]]; then echo "Set update_repo in app/src/main/res/values/config.xml first." >&2; exit 1; fi
gh auth status >/dev/null 2>&1 || { echo "Log in to GitHub first: gh auth login" >&2; exit 1; }

# Every release needs a higher versionCode, or phones won't treat it as an update.
GRADLE=app/build.gradle.kts
CODE=$(grep -oP 'versionCode = \K[0-9]+' "$GRADLE")
NEXT=$((CODE + 1))
NAME="0.1.$NEXT"
sed -i "s/versionCode = $CODE/versionCode = $NEXT/; s/versionName = \"[^\"]*\"/versionName = \"$NAME\"/" "$GRADLE"
echo "Building version $NAME (code $NEXT)…"

./gradlew -q :app:assembleRelease
mkdir -p dist && rm -f dist/*
cp app/build/outputs/apk/release/app-release.apk dist/hamara-khata.apk
SHA=$(sha256sum dist/hamara-khata.apk | cut -d' ' -f1)

python3 -I - "$NEXT" "$NAME" "$NOTES" "$SHA" > dist/version.json <<'PY'
import json, sys
code, name, notes, sha = sys.argv[1:5]
print(json.dumps({"versionCode": int(code), "versionName": name, "notes": notes, "sha256": sha}, indent=2))
PY

gh release create "v$NAME" dist/hamara-khata.apk dist/version.json \
  --repo "$REPO" --title "Hamara Khata $NAME" --notes "$NOTES"
echo
echo "Published $NAME. Install link for new flatmates:"
echo "  https://github.com/$REPO/releases/latest/download/hamara-khata.apk"

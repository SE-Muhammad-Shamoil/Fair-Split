#!/usr/bin/env bash
# Deploys the FairSplit push Worker (push/) to this project's own Cloudflare account and points
# the app at it. Run it from your own terminal. It never prints the service-account key.
#
# One-time, before the first run:
#  1. Google Cloud console (https://console.cloud.google.com), project hamara-khata-315189,
#     signed in as the Firebase account:
#       IAM & Admin → Service accounts → Create service account, name "fairsplit-push".
#       Roles: "Cloud Datastore Viewer" (read only) and "Firebase Cloud Messaging API Admin".
#       Open it → Keys → Add key → JSON. Save the file as secrets/push-service-account.json.
#     (Use this narrow account, not the Firebase "admin SDK" key, which can change everything.)
#  2. APIs & Services → make sure "Firebase Cloud Messaging API" is enabled.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KEY="$ROOT/secrets/push-service-account.json"
CF="$ROOT/tools/cf"
CONFIG="$ROOT/app/src/main/res/values/config.xml"

if [ ! -f "$KEY" ]; then
  echo "Missing $KEY. See the one-time steps at the top of this script." >&2
  exit 1
fi
chmod 600 "$KEY"
node -e '
  const k = JSON.parse(require("fs").readFileSync(process.argv[1], "utf8"));
  if (k.type !== "service_account" || !k.client_email || !k.private_key) { console.error("That file is not a service-account key."); process.exit(1); }
  if (/firebase-adminsdk/.test(k.client_email)) { console.error("That is the Firebase admin key. Create the narrow fairsplit-push account instead (see the top of this script)."); process.exit(1); }
  console.log("Using service account " + k.client_email);
' "$KEY"

# Sign in to this project's own Cloudflare account (kept in .cf-cli/, separate from any other login).
if ! "$CF" auth whoami >/dev/null 2>&1; then
  echo "Sign in to the Cloudflare account for FairSplit (a new one, not your FYP account)."
  "$CF" auth login
fi
"$CF" auth whoami

# Worker tests first.
(cd "$ROOT/push" && node --test test/ >/dev/null) || { echo "Worker tests failed." >&2; exit 1; }

# Secrets file for this deploy only: private to you, deleted afterwards.
umask 077
TMP="$(mktemp)"
trap 'rm -f "$TMP"' EXIT
node -e '
  const fs = require("fs");
  fs.writeFileSync(process.argv[2], JSON.stringify({ SERVICE_ACCOUNT: fs.readFileSync(process.argv[1], "utf8") }));
' "$KEY" "$TMP"

OUT="$("$CF" deploy --secrets-file "$TMP" --message "FairSplit push" 2>&1 | tee /dev/stderr)"
URL="$(printf '%s' "$OUT" | grep -oE 'https://[A-Za-z0-9.-]+\.workers\.dev' | head -1 || true)"
if [ -z "$URL" ]; then
  echo
  echo "Couldn't spot the Worker's address in the output above."
  read -r -p "Paste it (https://fairsplit-push.<something>.workers.dev): " URL
fi
case "$URL" in https://*.workers.dev) ;; *) echo "That doesn't look like a workers.dev address." >&2; exit 1;; esac

STATUS="$(curl -s -o /dev/null -w '%{http_code}' "$URL/")"
echo "Worker answered with HTTP $STATUS at $URL"

sed -i "s#<string name=\"push_url\" translatable=\"false\">[^<]*</string>#<string name=\"push_url\" translatable=\"false\">$URL</string>#" "$CONFIG"
grep -q "$URL" "$CONFIG" && echo "The app now uses $URL. Build a release to ship it."

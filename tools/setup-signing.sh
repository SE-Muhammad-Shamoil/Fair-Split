#!/usr/bin/env bash
# Creates secrets/keystore.properties for release signing.
# Asks for the keystore password without showing it, checks it against the keystore,
# and writes the file readable only by you. The password never leaves this machine.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
KS="$ROOT/secrets/hamarakhata-release.jks"
OUT="$ROOT/secrets/keystore.properties"
ALIAS="hamarakhata"

[ -f "$KS" ] || { echo "Keystore not found at $KS" >&2; exit 1; }
if [ -f "$OUT" ]; then echo "$OUT already exists. Delete it first to recreate it." >&2; exit 1; fi

read -r -s -p "Keystore password: " KS_PASS; echo
export KS_PASS
if ! keytool -list -keystore "$KS" -alias "$ALIAS" -storepass:env KS_PASS >/dev/null 2>&1; then
  echo "That password doesn't open the keystore. Nothing was written." >&2
  exit 1
fi

umask 077
cat > "$OUT" <<EOF
storeFile=../secrets/hamarakhata-release.jks
storePassword=$KS_PASS
keyAlias=$ALIAS
keyPassword=$KS_PASS
EOF
unset KS_PASS
echo "Wrote $OUT (only you can read it). Release builds will now be signed."

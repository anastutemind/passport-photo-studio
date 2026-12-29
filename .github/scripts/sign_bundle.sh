#!/usr/bin/env bash
# Signs the bundle named by $1 with the upload key, then proves the right key was used.
# The key and passwords arrive as environment variables and are never printed.
set -euo pipefail
umask 077
bundle=$1

for name in UPLOAD_KEYSTORE_BASE64 UPLOAD_KEYSTORE_PASSWORD UPLOAD_KEY_PASSWORD UPLOAD_KEY_ALIAS UPLOAD_CERT_SHA256; do
  [ -n "${!name:-}" ] || { echo "::error::$name is not set. See .github/RELEASING.md."; exit 1; }
done

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
printf '%s' "$UPLOAD_KEYSTORE_BASE64" | base64 -d > "$work/upload.keystore"

# Gradle may have put a debug signature on the bundle. Only the upload key's may remain.
zip -q -d "$bundle" META-INF/MANIFEST.MF 'META-INF/*.SF' 'META-INF/*.RSA' 'META-INF/*.DSA' 'META-INF/*.EC' > /dev/null 2>&1 || [ $? -eq 12 ]

jarsigner -keystore "$work/upload.keystore" \
  -storepass:env UPLOAD_KEYSTORE_PASSWORD -keypass:env UPLOAD_KEY_PASSWORD \
  "$bundle" "$UPLOAD_KEY_ALIAS" > "$work/sign.log" 2>&1 \
  || { echo "::error::Signing failed: $(grep -m1 -iE 'error|not found' "$work/sign.log" || echo 'no reason given')"; exit 1; }

jarsigner -verify "$bundle" > "$work/verify.log"
grep -q '^jar verified' "$work/verify.log" || { echo "::error::The signature does not check out."; exit 1; }
keytool -printcert -jarfile "$bundle" > "$work/certs"
[ "$(grep -c '^Signer #' "$work/certs")" = 1 ] || { echo "::error::The bundle must have exactly one signer."; exit 1; }
plain() { tr -d ':[:space:]' | tr 'a-f' 'A-F'; }
used=$(grep -m1 'SHA256:' "$work/certs" | sed 's/.*SHA256://' | plain)
wanted=$(printf '%s' "$UPLOAD_CERT_SHA256" | plain)
[ "$used" = "$wanted" ] || { echo "::error::This is not the upload key Google Play expects for this app."; exit 1; }
echo "Signed with the expected upload key."

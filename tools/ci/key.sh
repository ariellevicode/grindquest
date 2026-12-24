#!/usr/bin/env bash
# Hands the signing key to the build. Without the owner's key it makes one for this build alone, so
# the phone and watch app still match each other, but the next build can't install over this one.
set -euo pipefail
file="$RUNNER_TEMP/signing.p12"
if [ -n "${SIGNING_KEY:-}" ] && [ -n "${SIGNING_PASSWORD:-}" ]; then
  printf '%s' "$SIGNING_KEY" | base64 -d > "$file"
  password="$SIGNING_PASSWORD"
  echo "Signed with your own key." >> "$GITHUB_STEP_SUMMARY"
else
  password="$(openssl rand -hex 16)"
  echo "::add-mask::$password"
  keytool -genkeypair -keystore "$file" -storetype PKCS12 -storepass "$password" -alias throwaway \
    -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=grindquest throwaway"
  echo "Signed with a throwaway key. A later build can't install over this one until tools/make-signing-key.ps1 has been run." >> "$GITHUB_STEP_SUMMARY"
fi
alias="$(keytool -list -keystore "$file" -storepass "$password" 2>/dev/null | grep PrivateKeyEntry | head -1 | cut -d, -f1)"
test -n "$alias"
{
  echo "SIGNING_FILE=$file"
  echo "SIGNING_PASSWORD=$password"
  echo "SIGNING_ALIAS=$alias"
} >> "$GITHUB_ENV"

#!/usr/bin/env bash
set -euo pipefail
for var in KEYSTORE_BASE64 KS_PASS KEY_ALIAS KEY_PASS CERT_SHA256 RELEASE_TAG; do
  if [ -z "${!var:-}" ]; then
    echo "::error::Falta configurar $var; consultar RELEASE.md"
    exit 1
  fi
done
expected=$(printf '%s' "$CERT_SHA256" | tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]')
[[ "$expected" =~ ^[0-9a-f]{64}$ ]] || { echo '::error::Huella SHA-256 invalida'; exit 1; }
umask 077
ks="$RUNNER_TEMP/recordat.jks"
trap 'rm -f "$ks" "$RUNNER_TEMP/aligned.apk"' EXIT
printf '%s' "$KEYSTORE_BASE64" | base64 --decode > "$ks"
tools="$ANDROID_HOME/build-tools/35.0.0"
apk="$RUNNER_TEMP/Recordat-$RELEASE_TAG.apk"
"$tools/zipalign" -P 16 -f 4 app/build/outputs/apk/release/app-release-unsigned.apk "$RUNNER_TEMP/aligned.apk"
"$tools/apksigner" sign --ks "$ks" --ks-key-alias "$KEY_ALIAS" --ks-pass env:KS_PASS --key-pass env:KEY_PASS --out "$apk" "$RUNNER_TEMP/aligned.apk"
"$tools/zipalign" -c -P 16 4 "$apk"
certs=$("$tools/apksigner" verify --verbose --print-certs "$apk")
actual=$(printf '%s\n' "$certs" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | tr '[:upper:]' '[:lower:]')
if [ "$actual" != "$expected" ]; then
  rm -f "$apk"
  echo '::error::El certificado del APK no coincide con RECORDAT_CERT_SHA256'
  exit 1
fi
printf '%s\n' "$certs"
cd "$RUNNER_TEMP"
sha256sum "Recordat-$RELEASE_TAG.apk" > SHA256SUMS.txt

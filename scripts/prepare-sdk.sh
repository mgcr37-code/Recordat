#!/usr/bin/env bash
set -euo pipefail
: "${ANDROID_HOME:?Falta ANDROID_HOME}"
missing=()
test -f "$ANDROID_HOME/platforms/android-35/android.jar" || missing+=('platforms;android-35')
for version in 34.0.0 35.0.0; do
  test -x "$ANDROID_HOME/build-tools/$version/apksigner" || missing+=("build-tools;$version")
done
if ((${#missing[@]})); then
  manager=$(command -v sdkmanager || true)
  if [ -z "$manager" ]; then
    for candidate in "$ANDROID_HOME"/cmdline-tools/latest/bin/sdkmanager "$ANDROID_HOME"/cmdline-tools/*/bin/sdkmanager; do
      if [ -x "$candidate" ]; then manager="$candidate"; break; fi
    done
  fi
  test -n "$manager" || { echo '::error::No se encontro sdkmanager en Android SDK'; exit 1; }
  "$manager" "${missing[@]}"
fi
test -f "$ANDROID_HOME/platforms/android-35/android.jar"
for version in 34.0.0 35.0.0; do
  test -x "$ANDROID_HOME/build-tools/$version/apksigner"
  test -x "$ANDROID_HOME/build-tools/$version/zipalign"
done

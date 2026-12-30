#!/usr/bin/env bash
# Build My Social Tracker APK without Gradle.
# Needs: JDK 17 + Android SDK platform 34 + build-tools 34.0.0
# Locally they live in tools/ (see README). On GitHub Actions they are preinstalled.
set -euo pipefail
cd "$(dirname "$0")"

if [ -d tools/jdk17 ]; then export JAVA_HOME="$PWD/tools/jdk17"; fi
if [ -d tools/android-sdk ]; then export ANDROID_HOME="$PWD/tools/android-sdk"; fi
# Local reuse: tools/ is a symlink to ../step-counter-app/tools (same
# JDK/SDK). If the symlink is absent, fall back to that folder directly.
if [ ! -d "${JAVA_HOME:-/nonexistent}" ] && [ -d ../step-counter-app/tools/jdk17 ]; then
  export JAVA_HOME="$PWD/../step-counter-app/tools/jdk17"
fi
if [ ! -d "${ANDROID_HOME:-/nonexistent}" ] && [ -d ../step-counter-app/tools/android-sdk ]; then
  export ANDROID_HOME="$PWD/../step-counter-app/tools/android-sdk"
fi
: "${JAVA_HOME:?Set JAVA_HOME to a JDK 17}"
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
export PATH="$JAVA_HOME/bin:$PATH"

BT="$ANDROID_HOME/build-tools/34.0.0"
PLATFORM="$ANDROID_HOME/platforms/android-34/android.jar"
OUT=build
rm -rf "$OUT"; mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "== aapt2 compile/link =="
find app/src/main/res -type f > "$OUT/res-files.txt"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" \
  -I "$PLATFORM" \
  --manifest app/src/main/AndroidManifest.xml \
  --java "$OUT/gen" \
  --min-sdk-version 26 --target-sdk-version 34 \
  "$OUT/res.zip"

echo "== javac =="
find app/src/main/java "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
javac -encoding UTF-8 -source 11 -target 11 \
  -classpath "$PLATFORM" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "== d8 =="
# NUL-delimited so paths with spaces survive; d8 emits classes.dex,
# classes2.dex, ... once the 64K method limit is passed (minSdk 26
# loads multi-dex natively, no MultiDex library needed).
find "$OUT/classes" -name '*.class' -print0 > "$OUT/classes.list"
mapfile -d '' CLASS_FILES < "$OUT/classes.list"
[ "${#CLASS_FILES[@]}" -gt 0 ] || { echo "ERROR: no .class files"; exit 1; }
"$BT/d8" --lib "$PLATFORM" --min-api 26 --output "$OUT/dex" \
  "${CLASS_FILES[@]}"

echo "== package =="
# Package EVERY dex d8 produced, not just classes.dex — dropping
# classes2.dex+ would ship an APK that crashes with
# NoClassDefFoundError for every class in the extra dex files.
shopt -s nullglob
DEX_FILES=( "$OUT"/dex/classes*.dex )
shopt -u nullglob
[ "${#DEX_FILES[@]}" -gt 0 ] || { echo "ERROR: d8 produced no dex"; exit 1; }
echo "dex files: ${DEX_FILES[*]##*/}"
cp "$OUT/unsigned.apk" "$OUT/app.apk"
( cd "$OUT/dex" && zip -q ../app.apk classes*.dex )
# Prove the packaged dex set matches what d8 produced.
APK_ENTRIES="$(jar tf "$OUT/app.apk")"
for d in "${DEX_FILES[@]}"; do
  grep -qx "${d##*/}" <<<"$APK_ENTRIES" \
    || { echo "ERROR: ${d##*/} missing from APK"; exit 1; }
done

echo "== sign (existing keystore only — signature continuity) =="
# debug.keystore is LOCAL ONLY since v3.7 (gitignored, untracked):
# the repo no longer carries the signing key. The owner must keep
# the file safely — it is the same key installed copies trust, and
# rotating it would BREAK in-place updates (signature mismatch ->
# uninstall required -> data loss, backup is off). Never a silent
# swap in build.sh; a key change needs a planned owner migration.
# Therefore: if the keystore is missing, FAIL instead of silently
# generating a new key whose APKs cannot update installed copies.
# Set ALLOW_NEW_KEYSTORE=1 only for a deliberate, understood reset.
KS=debug.keystore
if [ ! -f "$KS" ]; then
  if [ "${ALLOW_NEW_KEYSTORE:-0}" != "1" ]; then
    echo "ERROR: $KS missing. Refusing to generate a new signing key:" >&2
    echo "  a new key cannot update already-installed copies." >&2
    echo "  Restore the original keystore, or re-run with" >&2
    echo "  ALLOW_NEW_KEYSTORE=1 for a deliberate signature reset." >&2
    exit 1
  fi
  echo "WARNING: generating a NEW keystore (ALLOW_NEW_KEYSTORE=1);" >&2
  echo "  this APK will NOT update copies signed with the old key." >&2
  keytool -genkeypair -keystore "$KS" -alias androiddebugkey \
    -storepass android -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=My Social Tracker,C=BD"
fi
"$BT/zipalign" -f 4 "$OUT/app.apk" "$OUT/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out MySocialTracker.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --verbose MySocialTracker.apk | head -5
# Pin the expected signer so an accidental keystore swap fails the
# build instead of shipping an APK users cannot install as an update.
# (Skipped only for a deliberate ALLOW_NEW_KEYSTORE=1 reset.)
EXPECTED_CERT_SHA256="d184f9f067259342fd9ed564b75132af4ec89e3eea074b2a17556c9f44fbbae0"
ACTUAL_CERT_SHA256="$("$BT/apksigner" verify --print-certs MySocialTracker.apk \
  | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | head -1)"
echo "signer SHA-256: $ACTUAL_CERT_SHA256"
if [ -n "$EXPECTED_CERT_SHA256" ] && [ "${ALLOW_NEW_KEYSTORE:-0}" != "1" ] \
   && [ "$ACTUAL_CERT_SHA256" != "$EXPECTED_CERT_SHA256" ]; then
  echo "ERROR: signer certificate changed!" >&2
  echo "  expected: $EXPECTED_CERT_SHA256" >&2
  echo "  actual:   $ACTUAL_CERT_SHA256" >&2
  echo "  This APK would not update installed copies. Aborting." >&2
  exit 1
fi
ls -lh MySocialTracker.apk
echo "APK: $PWD/MySocialTracker.apk"

#!/usr/bin/env bash
# Gradle-free Android build: aapt2 -> javac -> d8 -> zipalign -> apksigner
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
SDK="${ANDROID_SDK:-/root/android-sdk}"
BT="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-34/android.jar"

BUILD="$ROOT/build"
DIST="$ROOT/dist"
VC="$(grep '^VERSION_CODE=' "$ROOT/version.properties" | cut -d= -f2)"
VN="$(grep '^VERSION_NAME=' "$ROOT/version.properties" | cut -d= -f2)"

KS="$ROOT/keystore/setka-release.jks"
KSPASS="${SETKA_KS_PASS:-setka2026}"
ALIAS="setka"
OUT="$DIST/setka-hesap-$VN.apk"

rm -rf "$BUILD"
mkdir -p "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$DIST"

echo "== aapt2 compile"
"$BT/aapt2" compile --dir "$ROOT/res" -o "$BUILD/res.zip"

echo "== aapt2 link (versionCode=$VC versionName=$VN)"
"$BT/aapt2" link -o "$BUILD/base.apk" -I "$PLATFORM" \
  --manifest "$ROOT/AndroidManifest.xml" --java "$BUILD/gen" \
  --min-sdk-version 26 --target-sdk-version 34 \
  --version-code "$VC" --version-name "$VN" "$BUILD/res.zip"

echo "== javac"
find "$ROOT/src" "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
javac -encoding UTF-8 --release 8 -Xlint:-options \
  -cp "$PLATFORM" \
  -d "$BUILD/classes" @"$BUILD/sources.txt"

echo "== d8"
find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
"$BT/d8" --min-api 26 --lib "$PLATFORM" --output "$BUILD/dex" @"$BUILD/classes.txt"

cp "$BUILD/base.apk" "$BUILD/unsigned.apk"
(cd "$BUILD/dex" && zip -q -j "$BUILD/unsigned.apk" classes.dex)

echo "== zipalign"
"$BT/zipalign" -f -p 4 "$BUILD/unsigned.apk" "$BUILD/aligned.apk"

echo "== apksigner"
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KSPASS" --key-pass "pass:$KSPASS" \
  --v1-signing-enabled true --v2-signing-enabled true \
  --out "$OUT" "$BUILD/aligned.apk"

"$BT/apksigner" verify --print-certs "$OUT" | head -4
echo "OK: $OUT"

#!/usr/bin/env bash
# Builds the APK without Gradle: aapt2 -> javac -> d8 -> zipalign -> apksigner.
set -euo pipefail
cd "$(dirname "$0")"

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/tmp/sdk}}"

JAVAC="javac"
if [ -n "${JAVA_HOME:-}" ] && [ -x "${JAVA_HOME}/bin/javac" ]; then JAVAC="${JAVA_HOME}/bin/javac"; fi

BT=""
for d in "$SDK"/build-tools/*/ "$SDK"/android-1*/ ; do
  [ -x "${d}aapt2" ] && BT="${d%/}"
done
if [ -z "$BT" ]; then
  echo "no build-tools found under $SDK" >&2
  exit 1
fi

JAR=""
for f in "$SDK"/platforms/android-*/android.jar "$SDK"/android-3*/android.jar; do
  [ -f "$f" ] && JAR="$f"
done
if [ -z "$JAR" ]; then
  echo "no android.jar found under $SDK" >&2
  exit 1
fi

MIN_SDK=26
TARGET_SDK=34
VERSION_CODE="${VERSION_CODE:-1}"
VERSION_NAME="${VERSION_NAME:-1.0}"

OUT=build
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex"

echo "aapt2 compile"
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"

echo "aapt2 link"
"$BT/aapt2" link \
  -o "$OUT/base.apk" \
  -I "$JAR" \
  --manifest app/src/main/AndroidManifest.xml \
  -R "$OUT/res.zip" \
  --java "$OUT/gen" \
  --min-sdk-version "$MIN_SDK" \
  --target-sdk-version "$TARGET_SDK" \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  --auto-add-overlay

echo "javac"
find app/src/main/java "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVAC" -nowarn -encoding UTF-8 -source 11 -target 11 \
  -classpath "$JAR" \
  -d "$OUT/classes" @"$OUT/sources.txt"

echo "d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --release --min-api "$MIN_SDK" --lib "$JAR" --output "$OUT/dex" @"$OUT/classes.txt"

echo "package"
cp "$OUT/base.apk" "$OUT/unsigned.apk"
( cd "$OUT/dex" && zip -q -X "../unsigned.apk" classes.dex )

echo "zipalign"
"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

echo "sign"
"$BT/apksigner" sign \
  --ks keystore.jks \
  --ks-pass "file:keystore.pass" \
  --out "$OUT/calculator-vault-$VERSION_NAME.apk" \
  "$OUT/aligned.apk"

"$BT/apksigner" verify --print-certs "$OUT/calculator-vault-$VERSION_NAME.apk" | head -5
ls -la "$OUT/calculator-vault-$VERSION_NAME.apk"
echo "done: $PWD/$OUT/calculator-vault-$VERSION_NAME.apk"

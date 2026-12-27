#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
TC="$HOME/workspace/android-toolchain"
export JAVA_HOME="$TC/jdk-17.0.21.1+2"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$TC/sdk/build-tools/34.0.0"
ANDROID_JAR="$TC/sdk/platforms/android-34/android.jar"
OUT="build/manual"
VERSION_NAME="0.7.1"
VERSION_CODE="8"
APK="speed-meter-$VERSION_NAME.apk"

# Release signing (optional): put a signing.properties file next to this
# script (it is gitignored, never commit it) with lines like:
#   KEYSTORE=/absolute/path/to/release.keystore
#   KEY_ALIAS=speed-meter
#   STORE_PASS_FILE=/absolute/path/to/password.txt
#   KEY_PASS_FILE=/absolute/path/to/password.txt
# Or set SPEED_METER_KEYSTORE / SPEED_METER_KEY_ALIAS /
# SPEED_METER_STORE_PASS_FILE / SPEED_METER_KEY_PASS_FILE in the environment.
# Without either, the APK is signed with a throwaway debug key instead.
KS="${SPEED_METER_KEYSTORE:-}"
ALIAS="${SPEED_METER_KEY_ALIAS:-speed-meter}"
STORE_PASS_FILE="${SPEED_METER_STORE_PASS_FILE:-}"
KEY_PASS_FILE="${SPEED_METER_KEY_PASS_FILE:-}"
if [ -f signing.properties ]; then
  while IFS='=' read -r k v; do
    case "$k" in
      KEYSTORE) [ -z "$KS" ] && KS="$v" ;;
      KEY_ALIAS) ALIAS="$v" ;;
      STORE_PASS_FILE) [ -z "$STORE_PASS_FILE" ] && STORE_PASS_FILE="$v" ;;
      KEY_PASS_FILE) [ -z "$KEY_PASS_FILE" ] && KEY_PASS_FILE="$v" ;;
    esac
  done < signing.properties
fi
[ -z "$KEY_PASS_FILE" ] && KEY_PASS_FILE="$STORE_PASS_FILE"

[ -f "$OUT/debug.keystore" ] && cp "$OUT/debug.keystore" /tmp/sm-debug.keystore || true
rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/res"
[ -f /tmp/sm-debug.keystore ] && cp /tmp/sm-debug.keystore "$OUT/debug.keystore" || true
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" -d "$OUT/classes" app/src/main/java/com/armanteam/speedmeter/*.java
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$ANDROID_JAR" "$OUT/res.zip" --manifest app/src/main/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cd "$OUT"
zip -q base.apk -j dex/classes.dex
"$BT/zipalign" -f 4 base.apk aligned.apk
if [ -n "$KS" ]; then
  if [ ! -f "$KS" ] || [ -z "$STORE_PASS_FILE" ] || [ ! -f "$STORE_PASS_FILE" ]; then
    echo "Release keystore or password file not found; refusing to sign." >&2
    exit 1
  fi
  echo "Signing with release key: $KS (alias $ALIAS)"
  "$BT/apksigner" sign --ks "$KS" --ks-key-alias "$ALIAS" \
    --ks-pass "file:$STORE_PASS_FILE" --key-pass "file:$KEY_PASS_FILE" \
    --out "$APK" aligned.apk
else
  echo "WARNING: no release key configured, signing with debug key." >&2
  if [ ! -f debug.keystore ]; then
    "$JAVA_HOME/bin/keytool" -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
  fi
  "$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out "$APK" aligned.apk
fi
"$BT/apksigner" verify --verbose --print-certs "$APK"
ls -l "$APK"

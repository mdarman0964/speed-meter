#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
TC="$HOME/workspace/android-toolchain"
export JAVA_HOME="$TC/jdk-17.0.21.1+2"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$TC/sdk/build-tools/34.0.0"
ANDROID_JAR="$TC/sdk/platforms/android-34/android.jar"
OUT="build/manual"
[ -f "$OUT/debug.keystore" ] && cp "$OUT/debug.keystore" /tmp/sm-debug.keystore || true
rm -rf "$OUT"; mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/res"
[ -f /tmp/sm-debug.keystore ] && cp /tmp/sm-debug.keystore "$OUT/debug.keystore" || true
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 -cp "$ANDROID_JAR" -d "$OUT/classes" app/src/main/java/com/armanteam/speedmeter/*.java
"$BT/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/base.apk" -I "$ANDROID_JAR" "$OUT/res.zip" --manifest app/src/main/AndroidManifest.xml --min-sdk-version 26 --target-sdk-version 34 --version-code 7 --version-name 0.7.0
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')
cd "$OUT"
zip -q base.apk -j dex/classes.dex
"$BT/zipalign" -f 4 base.apk aligned.apk
if [ ! -f debug.keystore ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore debug.keystore -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks debug.keystore --ks-pass pass:android --key-pass pass:android --out speed-meter-0.7.0.apk aligned.apk
"$BT/apksigner" verify speed-meter-0.7.0.apk
ls -l speed-meter-0.7.0.apk

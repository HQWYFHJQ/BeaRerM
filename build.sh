#!/bin/bash
# Builds BeaRerM using only the Android SDK command line tools and a JDK.
# No Gradle, no androidx, no third-party dependency: it links android.jar only.
set -e

SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT="$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)"
AJ="$(ls -d "$SDK"/platforms/*/android.jar 2>/dev/null | sort -V | tail -1)"
PROJ="$(cd "$(dirname "$0")" && pwd)"
OUT="$PROJ/build"
APK="$PROJ/BeaRerM.apk"
KS="$PROJ/.keystore.jks"

[ -n "$BT" ] || { echo "error: no build-tools found under $SDK"; exit 1; }
[ -n "$AJ" ] || { echo "error: no android.jar found under $SDK"; exit 1; }
echo "build-tools : $BT"
echo "android.jar : $AJ"

rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex"

echo "[1/5] compiling resources"
"$BT/aapt2" compile --dir "$PROJ/res" -o "$OUT/res.zip"
"$BT/aapt2" link \
    -o "$OUT/base.apk" \
    -I "$AJ" \
    --manifest "$PROJ/AndroidManifest.xml" \
    --min-sdk-version 26 \
    --target-sdk-version 33 \
    "$OUT/res.zip"

# Compiled from inside src with relative paths: an absolute project path
# containing spaces breaks both argfiles and shell word splitting.
echo "[2/5] compiling java"
( cd "$PROJ/src" && javac -source 11 -target 11 -nowarn -Xlint:none \
    -encoding UTF-8 \
    -classpath "$AJ" \
    -d "$OUT/classes" \
    $(find . -name '*.java') )

echo "[3/5] dexing"
( cd "$OUT/classes" && "$BT/d8" --lib "$AJ" --min-api 26 --release \
    --output "$OUT/dex" $(find . -name '*.class') )

echo "[4/5] packaging"
( cd "$OUT/dex" && zip -q "$OUT/base.apk" classes.dex )
"$BT/zipalign" -p -f 4 "$OUT/base.apk" "$OUT/aligned.apk"

echo "[5/5] signing"
if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -alias bearerm \
        -storepass bearerm -keypass bearerm \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=BeaRerM, O=local, C=CN" >/dev/null 2>&1
    echo "      generated $KS - keep it to install upgrades over the top, never commit it"
fi
"$BT/apksigner" sign \
    --ks "$KS" --ks-pass pass:bearerm --key-pass pass:bearerm \
    --out "$APK" "$OUT/aligned.apk"
"$BT/apksigner" verify "$APK" >/dev/null

echo
echo "built $APK ($(du -h "$APK" | cut -f1))"
echo
echo "MIUI and HyperOS often reject 'adb install'. Install as root instead:"
echo "  adb push \"$APK\" /data/local/tmp/"
echo "  adb shell \"su 0 sh -c 'pm install -r -t /data/local/tmp/BeaRerM.apk'\""

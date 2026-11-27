#!/usr/bin/env bash
# Builds an installable APK without Gradle (handy on machines that only have the Android build tools).
# For normal development use ./gradlew assembleDebug instead.
#
# Needs: JDK 17+, aapt2, dx, zipalign, apksigner, and two jars:
#   ANDROID_JAR  an android.jar / android-all jar of API 35 (used to compile)
#   AAPT_JAR     jar used only to link resources (defaults to ANDROID_JAR)
# Output: build/manual/Shelf.apk, signed with tools/debug.keystore (created on first run, git-ignored).
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?set ANDROID_JAR to the path of an API 35 android.jar}"
AAPT_JAR=${AAPT_JAR:-$ANDROID_JAR}
DX=${DX:-$(command -v dx || echo /usr/lib/android-sdk/build-tools/debian/dx)}
KEYSTORE=${KEYSTORE:-tools/debug.keystore}
OUT=build/manual

rm -rf "$OUT" && mkdir -p "$OUT/gen" "$OUT/classes"
# The source manifest has no package= (Gradle takes it from `namespace`); aapt2 needs it, so inject it.
sed 's|<manifest xmlns:android="http://schemas.android.com/apk/res/android">|<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="dev.malay.shelf">|' \
  app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
aapt2 compile --dir app/src/main/res -o "$OUT/res.zip"
aapt2 link -o "$OUT/base.apk" -I "$AAPT_JAR" --manifest "$OUT/AndroidManifest.xml" \
  --min-sdk-version 33 --target-sdk-version 35 --version-code 1 --version-name 0.1.0 \
  --java "$OUT/gen" "$OUT/res.zip"
javac --release 8 -Xlint:-options -cp "$ANDROID_JAR" -d "$OUT/classes" \
  $(find app/src/main/java "$OUT/gen" -name '*.java')
"$DX" --dex --min-sdk-version=26 --output="$OUT/classes.dex" "$OUT/classes"
cp "$OUT/base.apk" "$OUT/unaligned.apk"
(cd "$OUT" && zip -q -j unaligned.apk classes.dex)
zipalign -f -p 4 "$OUT/unaligned.apk" "$OUT/aligned.apk"
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android -keypass android -alias debug \
    -keyalg RSA -keysize 2048 -validity 36500 -dname "CN=Shelf Debug"
fi
apksigner sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT/Shelf.apk" "$OUT/aligned.apk"
apksigner verify "$OUT/Shelf.apk"
ls -la "$OUT/Shelf.apk"

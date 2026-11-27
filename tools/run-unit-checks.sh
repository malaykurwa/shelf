#!/usr/bin/env bash
# Runs the layout-model checks on a plain JVM (no Gradle, no Robolectric).
# Needs ANDROID_JAR: an android-all jar (it contains the real org.json and ComponentName).
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_JAR:?set ANDROID_JAR to an android-all jar}"
OUT=build/manual/test
mkdir -p "$OUT/main" "$OUT/test"
javac --release 8 -Xlint:-options -cp "$ANDROID_JAR" -d "$OUT/main" \
  app/src/main/java/dev/malay/shelf/{Item,Store}.java
javac --release 8 -Xlint:-options -cp "$ANDROID_JAR:$OUT/main" -d "$OUT/test" \
  app/src/test/java/dev/malay/shelf/StoreChecks.java
java -cp "$OUT/test:$OUT/main:$ANDROID_JAR" dev.malay.shelf.StoreChecks

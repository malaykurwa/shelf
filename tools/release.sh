#!/usr/bin/env bash
# Build, sign and publish a GitHub release for the version in app/build.gradle.kts.
#   tools/release.sh            # checks, builds, signs, tags vX.Y.Z and publishes
#   DRY_RUN=1 tools/release.sh  # everything except the tag and the GitHub release
# Signing secrets come from ~/.config/shelf/release.env (never from the repo).
set -euo pipefail
cd "$(dirname "$0")/.."

ENV_FILE=${SHELF_RELEASE_ENV:-$HOME/.config/shelf/release.env}
[ -f "$ENV_FILE" ] || { echo "missing $ENV_FILE (signing key settings)" >&2; exit 1; }
set -a; . "$ENV_FILE"; set +a

VERSION=$(sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts)
TAG="v$VERSION"
[ -z "$(git status --porcelain)" ] || { echo "working tree is not clean" >&2; exit 1; }
if git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then echo "$TAG already exists" >&2; exit 1; fi
NOTES=$(awk -v v="$VERSION" '$0 ~ "^## \\[" v "\\]" {on=1; next} /^## \[/ {on=0} on' CHANGELOG.md)
[ -n "$NOTES" ] || { echo "CHANGELOG.md has no section for $VERSION" >&2; exit 1; }

./gradlew --console=plain lintRelease testReleaseUnitTest assembleRelease bundleRelease

OUT=build/release
rm -rf "$OUT" && mkdir -p "$OUT"
cp app/build/outputs/apk/release/app-release.apk "$OUT/shelf-$VERSION.apk"
cp app/build/outputs/bundle/release/app-release.aab "$OUT/shelf-$VERSION.aab"
APKSIGNER=$(ls -d "${ANDROID_HOME:-$HOME/Library/Android/sdk}"/build-tools/*/apksigner | sort -V | tail -1)
"$APKSIGNER" verify --print-certs "$OUT/shelf-$VERSION.apk" | grep -q "CN=malaykurwa" \
  || { echo "APK is not signed with the release key" >&2; exit 1; }
(cd "$OUT" && shasum -a 256 shelf-"$VERSION".* > SHA256SUMS)
echo "Built and verified: $OUT"

[ -n "${DRY_RUN:-}" ] && { echo "DRY_RUN: not tagging or publishing"; exit 0; }
git tag -a "$TAG" -m "Shelf $VERSION"
git push origin "$TAG"
gh release create "$TAG" "$OUT"/shelf-"$VERSION".apk "$OUT"/shelf-"$VERSION".aab "$OUT"/SHA256SUMS \
  --title "Shelf $VERSION" --notes "$NOTES"

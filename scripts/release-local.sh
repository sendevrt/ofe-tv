#!/usr/bin/env bash
set -euo pipefail

# Local build & publish script for OFE TV (Android signed APK + macOS DMG -> GitHub Releases)
# Usage:
#   ./scripts/release-local.sh            # auto-reads versionName from app/build.gradle.kts
#   ./scripts/release-local.sh v1.3.4     # explicit release tag

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

if [ $# -ge 1 ]; then
  TAG="$1"
else
  VERSION="$(grep -E 'versionName\s*=' app/build.gradle.kts | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')"
  if [ -z "$VERSION" ]; then
    echo "Error: Could not detect versionName from app/build.gradle.kts. Pass tag explicitly, e.g. ./scripts/release-local.sh v1.3.4" >&2
    exit 1
  fi
  TAG="v${VERSION}"
fi

echo "==> Building OFE TV release ${TAG} locally..."

# 1. Verify unit tests
./gradlew :core:data:testDebugUnitTest :desktop:test

# 2. Build signed Android Release APK + macOS DMG
./gradlew assembleRelease :desktop:packageDmg

# 3. Collect and name release artifacts
DIST_DIR="$REPO_ROOT/dist/${TAG}"
rm -rf "$DIST_DIR"
mkdir -p "$DIST_DIR"

APK_SIGNED="app/build/outputs/apk/release/app-release.apk"
APK_UNSIGNED="app/build/outputs/apk/release/app-release-unsigned.apk"
if [ -f "$APK_SIGNED" ]; then
  cp "$APK_SIGNED" "$DIST_DIR/ofe-tv-${TAG}.apk"
elif [ -f "$APK_UNSIGNED" ]; then
  echo "Warning: No local keystore.properties found — copying unsigned release APK."
  cp "$APK_UNSIGNED" "$DIST_DIR/ofe-tv-${TAG}-unsigned.apk"
else
  echo "Error: Android release APK not found." >&2
  exit 1
fi

DMG_FILE="$(ls -t desktop/build/compose/binaries/main/dmg/*.dmg 2>/dev/null | head -n1 || true)"
if [ -n "$DMG_FILE" ] && [ -f "$DMG_FILE" ]; then
  cp "$DMG_FILE" "$DIST_DIR/ofe-tv-${TAG}-macos.dmg"
else
  echo "Warning: macOS .dmg not found; skipping DMG upload."
fi

(cd "$DIST_DIR" && shasum -a 256 *.apk *.dmg 2>/dev/null > SHA256SUMS.txt || shasum -a 256 *.apk > SHA256SUMS.txt)

echo "==> Packaged artifacts in $DIST_DIR:"
ls -lh "$DIST_DIR"

# 4. Publish to GitHub Releases via gh CLI
if ! command -v gh >/dev/null 2>&1; then
  echo "gh CLI not installed. Artifacts are ready locally in $DIST_DIR."
  exit 0
fi

echo "==> Publishing ${TAG} to GitHub Releases..."
if ! gh release view "$TAG" >/dev/null 2>&1; then
  gh release create "$TAG" --title "OFE TV ${TAG}" --generate-notes
fi

for asset in "$DIST_DIR"/*; do
  echo "==> Uploading $(basename "$asset")..."
  for attempt in 1 2 3; do
    if gh release upload "$TAG" "$asset" --clobber; then
      break
    fi
    if [ "$attempt" -eq 3 ]; then
      echo "Error: Failed to upload $asset after 3 attempts." >&2
      exit 1
    fi
    echo "    Retry $attempt/3 for $(basename "$asset")..."
    sleep 3
  done
done

echo "==> Done! Release URL:"
gh release view "$TAG" --json url --jq '.url'

#!/usr/bin/env bash
# Baut aus dem Tag v1.2.0 die signierte APK samt update.json nach dist/.
# Läuft in der GitHub Action; erwartet KEYSTORE_FILE und KEYSTORE_PASSWORD.
set -euo pipefail

tag="$1"
version="${tag#v}"
if [[ ! "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "Der Tag muss aussehen wie v1.2.0, nicht wie $tag" >&2
  exit 1
fi

mkdir -p dist
awk -v version="$version" '
  /^## / { found = ($2 == version); next }
  found  { print }
' CHANGELOG.md | sed -e '/./,$!d' > dist/changes.txt
if [[ ! -s dist/changes.txt ]]; then
  echo "In CHANGELOG.md fehlt der Abschnitt ## $version" >&2
  exit 1
fi

: "${KEYSTORE_FILE:?fehlt}" "${KEYSTORE_PASSWORD:?fehlt}"
./gradlew --no-configuration-cache -PappVersion="$version" testDebugUnitTest lintDebug assembleRelease

apk="dist/wod-box-$version.apk"
cp app/build/outputs/apk/release/app-release.apk "$apk"
tools="$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)"
"$tools/apksigner" verify --print-certs "$apk"

IFS=. read -r major minor patch <<< "$version"
jq -n \
  --argjson versionCode "$((10#$major * 10000 + 10#$minor * 100 + 10#$patch))" \
  --arg versionName "$version" \
  --arg sha256 "$(sha256sum "$apk" | cut -d' ' -f1)" \
  --rawfile changes dist/changes.txt \
  '{versionCode: $versionCode, versionName: $versionName, sha256: $sha256, changes: ($changes | rtrimstr("\n"))}' \
  > dist/update.json
cat dist/update.json

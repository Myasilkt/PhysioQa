#!/usr/bin/env sh
# Lightweight Gradle bootstrap. Downloads the pinned Gradle distribution on first run.
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
VERSION=8.9
DIST="$HOME/.gradle/wrapper/dists/gradle-$VERSION-bin/local"
BIN="$DIST/gradle-$VERSION/bin/gradle"
if [ ! -x "$BIN" ]; then
  mkdir -p "$DIST" || exit 1
  ZIP="$DIST/gradle.zip"
  echo "Gradle $VERSION is not cached. Downloading it now..."
  if command -v curl >/dev/null 2>&1; then curl -fL "https://services.gradle.org/distributions/gradle-$VERSION-bin.zip" -o "$ZIP" || exit 1
  elif command -v wget >/dev/null 2>&1; then wget -O "$ZIP" "https://services.gradle.org/distributions/gradle-$VERSION-bin.zip" || exit 1
  else echo "Install curl or wget first."; exit 1; fi
  unzip -q "$ZIP" -d "$DIST" || exit 1
  rm -f "$ZIP"
fi
exec "$BIN" -p "$APP_HOME" "$@"

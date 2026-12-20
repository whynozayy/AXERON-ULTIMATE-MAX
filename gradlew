#!/usr/bin/env sh
# Small Gradle bootstrapper used because this source bundle omits the binary wrapper JAR.
set -eu
ROOT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
GRADLE_VERSION="8.13"
if [ -n "${GRADLE_HOME:-}" ] && [ -x "$GRADLE_HOME/bin/gradle" ]; then
  exec "$GRADLE_HOME/bin/gradle" -p "$ROOT_DIR" "$@"
fi
if command -v gradle >/dev/null 2>&1; then
  exec gradle -p "$ROOT_DIR" "$@"
fi
CACHE_BASE="${GRADLE_USER_HOME:-$HOME/.gradle}/axeron-bootstrap"
GRADLE_HOME_LOCAL="$CACHE_BASE/gradle-$GRADLE_VERSION"
if [ ! -x "$GRADLE_HOME_LOCAL/bin/gradle" ]; then
  mkdir -p "$CACHE_BASE"
  ARCHIVE="$CACHE_BASE/gradle-$GRADLE_VERSION-bin.zip"
  URL="https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  if command -v curl >/dev/null 2>&1; then curl -fL --retry 2 "$URL" -o "$ARCHIVE"
  elif command -v wget >/dev/null 2>&1; then wget -O "$ARCHIVE" "$URL"
  else echo "Gradle 8.13 is required; install Gradle or add curl/wget." >&2; exit 1
  fi
  if command -v unzip >/dev/null 2>&1; then unzip -q -o "$ARCHIVE" -d "$CACHE_BASE"
  else echo "unzip is required to unpack Gradle 8.13." >&2; exit 1
  fi
fi
exec "$GRADLE_HOME_LOCAL/bin/gradle" -p "$ROOT_DIR" "$@"

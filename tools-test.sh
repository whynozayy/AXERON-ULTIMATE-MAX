#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
KOTLINC="${KOTLINC:-kotlinc}"
JAVA="${JAVA:-java}"
OUT="$ROOT/build/pure-tests"
mkdir -p "$OUT"
"$KOTLINC" \
  "$ROOT/app/src/main/java/com/axeron/ultimate/data/Models.kt" \
  "$ROOT/app/src/main/java/com/axeron/ultimate/tracking/UsageEventReducer.kt" \
  "$ROOT/app/src/main/java/com/axeron/ultimate/tracking/PackageIdPolicy.kt" \
  "$ROOT/tools/PureLogicTest.kt" \
  -include-runtime -d "$OUT/axeron-pure-tests.jar"
"$JAVA" -jar "$OUT/axeron-pure-tests.jar"

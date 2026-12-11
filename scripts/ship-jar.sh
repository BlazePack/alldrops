#!/usr/bin/env bash
# Build AllDrops and copy the playable jar into Cursor artifacts for download.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if [[ -x "$HOME/jdk-25/bin/java" ]]; then
  export JAVA_HOME="$HOME/jdk-25"
  export PATH="$JAVA_HOME/bin:$PATH"
fi

./gradlew build --quiet "$@"

VERSION="$(grep '^mod_version' gradle.properties | cut -d= -f2 | tr -d '[:space:]')"
SRC="build/libs/alldrops-${VERSION}.jar"
# Prefer the remapped/playable jar; Loom may also emit -sources
if [[ ! -f "$SRC" ]]; then
  SRC="$(ls -1 build/libs/alldrops-*.jar | grep -v -- '-sources' | grep -v -- '-dev' | head -1)"
fi

STAMP="$(date -u +%Y%m%d-%H%M%S)"
OUT_DIR="${ARTIFACTS_DIR:-/opt/cursor/artifacts}"
mkdir -p "$OUT_DIR"
# Unique name each time (Cursor artifacts are immutable / no overwrite)
DEST="${OUT_DIR}/alldrops_${VERSION}_${STAMP}.jar"
cp -f "$SRC" "$DEST"

echo "Built: $SRC"
echo "DOWNLOAD: $DEST"
ls -lh "$DEST"

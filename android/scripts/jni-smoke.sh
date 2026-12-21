#!/usr/bin/env bash
# Host JNI test: builds the Windows cdylib and calls every JNI entry point
# from a JVM. Needs a JDK on PATH (or JAVA_HOME).
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/../.." && pwd)"
OUT="${TMPDIR:-/tmp}/ferrum-jni-smoke"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"

cd "$ROOT"
cargo build --release --no-default-features --features jni

DLL="$ROOT/target/release/ferrum_navee.dll"
if [ ! -f "$DLL" ]; then
  DLL="$ROOT/target/release/libferrum_navee.so"
fi

rm -rf "$OUT"
mkdir -p "$OUT/classes"
"$JAVAC" -d "$OUT/classes" \
  android/tools/jni-smoke/com/ferrumindustries/navee/core/NativeEngine.java
"$JAVA" -cp "$(cygpath -w "$OUT/classes" 2>/dev/null || echo "$OUT/classes")" \
  com.ferrumindustries.navee.core.NativeEngine "$(cygpath -w "$DLL" 2>/dev/null || echo "$DLL")"

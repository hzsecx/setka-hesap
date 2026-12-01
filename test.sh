#!/usr/bin/env bash
# Formula tests; no Android device needed.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac -d "$OUT" "$ROOT/src/com/hzsetka/setka/Calc.java" "$ROOT/test/com/hzsetka/setka/CalcTest.java"
java -cp "$OUT" com.hzsetka.setka.CalcTest

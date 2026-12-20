#!/usr/bin/env bash
# Быстрая проверка одного модуля после правки:
#   1) форматирование изменённых файлов (ktlint, аналог spotlessApply);
#   2) компиляция модуля без сети;
#   3) если указан TestClass — точечный прогон тестов этого класса.
# Зависшие шаги снимаются по таймауту. Полные test/check/build/connected
# запускать нельзя — это делает CI.
# Запуск из корня репозитория: scripts/fast-check.sh <module> [TestClass]
set -e

if [ $# -lt 1 ]; then
  echo "usage: scripts/fast-check.sh <module> [TestClass]" >&2
  exit 2
fi

MODULE="$1"
TEST_CLASS="$2"

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"

echo "== [1/3] форматирование изменённых файлов"
if ! "$SCRIPT_DIR/format-changed.sh"; then
  echo "fast-check: warning: форматирование не прошло (ktlint не устранил нарушения)," \
       "продолжаю; полную проверку делает CI (ktlintCheck)"
fi
echo "== [2/3] компиляция :$MODULE:compileDebugKotlin --offline"
cd "$ROOT/android"
timeout 180 ./gradlew ":$MODULE:compileDebugKotlin" --offline --console=plain

if [ -n "$TEST_CLASS" ]; then
  echo "== [3/3] тесты :$MODULE:testDebugUnitTest --tests *$TEST_CLASS*"
  timeout 180 ./gradlew ":$MODULE:testDebugUnitTest" --tests "*$TEST_CLASS*" --console=plain
else
  echo "== [3/3] тесты пропущены (TestClass не указан)"
fi
echo "fast-check: OK"

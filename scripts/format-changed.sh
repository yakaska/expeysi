#!/usr/bin/env bash
# Форматирует только изменённые файлы: git diff (индексы + рабочее дерево)
# плюс новые untracked-файлы. Без компиляции.
# Запуск из корня репозитория: scripts/format-changed.sh
#
# Использует fat-jar ktlint; версия KT_VERSION ниже должна совпадать с
# версией ktlint, которую резолвит gradle-плагин org.jlleitschuh.ktlint
# (см. ~/.gradle/caches/modules-2/files-2.1/com.pinterest.ktlint/*/).
# Плагин 14.2.0 по умолчанию тянет ktlint 1.5.0, потому и закоммичена она.
# gradle-задачи ktlintFormat в этом плагине не умеют фильтровать по файлам.
set -e

KT_VERSION="1.5.0"

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
cd "$ROOT"

changed="$(git diff --name-only HEAD; git ls-files -o --exclude-standard)"
files=()
while IFS= read -r f; do
  case "$f" in
    *.kt|*.kts) [ -f "$f" ] && files+=("$f") ;;
  esac
done <<< "$changed"

if [ ${#files[@]} -eq 0 ]; then
  echo "format-changed: нет изменённых .kt/.kts файлов"
  exit 0
fi

CACHE="$HOME/.gradle/caches/expeysi"
jar="$CACHE/ktlint-$KT_VERSION.jar"
if [ ! -f "$jar" ]; then
  mkdir -p "$CACHE"
  echo "format-changed: скачиваю ktlint $KT_VERSION (один раз, ~70 MB)"
  if ! timeout 300 curl -fsSL -o "$jar.part" \
      "https://github.com/ktlint/ktlint/releases/download/$KT_VERSION/ktlint"; then
    echo "format-changed: не удалось скачать ktlint; прогони ./gradlew ktlintFormat" >&2
    rm -f "$jar.part"
    exit 1
  fi
  mv "$jar.part" "$jar"
fi

echo "format-changed: ktlint $KT_VERSION, файлов: ${#files[@]}"
set +e
timeout 180 java -jar "$jar" --format --log-level=error "${files[@]}"
status=$?
set -e
if [ $status -ne 0 ]; then
  echo "format-changed: ktlint не устранил все нарушения (exit $status) — см. ошибки выше" >&2
  exit 1
fi


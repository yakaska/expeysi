#!/usr/bin/env bash
# Точечный screenshot-тест одного компонента.
# ВНИМАНИЕ: в проекте нет screenshot-инфраструктуры (Paparazzi/Roborazzi) —
# компонент-preview тестов не существует. Скрипт ничего не запускает и
# говорит об этом честно; заработает после внедрения Roborazzi (вне
# текущей задачи).
# Запуск из корня репозитория: scripts/preview-check.sh <module> <Name>
set -e

if [ $# -lt 2 ]; then
  echo "usage: scripts/preview-check.sh <module> <Name>" >&2
  exit 2
fi

echo "preview-check: screenshot-тесты (Paparazzi/Roborazzi) в проекте не настроены," >&2
echo "задача ':$1:...' для теста '$2' не существует. Полный прогон screenshot-тестов запрещён и делает CI." >&2
exit 2

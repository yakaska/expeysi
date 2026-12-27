# Настройка Firebase

Этот этап нужен один раз, чтобы собрать приложение из исходников: без
настроенного Firebase-проекта и файла `google-services.json` сборка не пройдёт.
Пользователю приложения ничего из этого делать не нужно — он ставит готовый APK.

Проект создаётся вручную в [Firebase Console](https://console.firebase.google.com).
Достаточно бесплатного тарифа Spark. Здесь — чек-лист и файлы конфигурации.

> Правила включают изолированную схему книг. Публикация отдельно при [переходе](../docs/migration.md). Старые семьи сохраняют прежние пути. У семей с schemaVersion 2 прямой доступ к старым коллекциям закрыт.

> Для проверки минимальной версии клиенту нужен документ `config/app` с целым полем `minVersionCode` (например, `4` для 0.3.0). Правила не создают его автоматически. В проекте `expeysi` документ создан 23.12.2026 для проверки 0.3.0; в локальном `rules.test.cjs` он создаётся только внутри эмулятора с отключёнными правилами.

> Для ручной проверки этапа 5 правила из `firestore.rules` опубликованы 23.12.2026 в именованную базу `expeysi` проекта `expeysi`. Приложение использует именно её (`FirebaseFirestore.getInstance("expeysi")`), а не `(default)`.

## Проверка без рабочего проекта

Из firebase/ в Git Bash, с Node.js 22 и JDK 21. Установить инструменты во временную папку. Конфигурация использует локальный порт 8189 и идентификатор demo-expeysi.

```sh
tools=$(mktemp -d)
npm install --prefix "$tools" --no-audit --no-fund --ignore-scripts firebase-tools@14.27.0 @firebase/rules-unit-testing@5 firebase@12
export NODE_PATH="$tools/node_modules"
"$NODE_PATH/.bin/firebase" emulators:exec --only firestore --project demo-expeysi --config firebase.test.json "node rules.test.cjs"
```

В Windows при запуске из PowerShell задать NODE_PATH полным путём Windows и использовать firebase.cmd. Отказы PERMISSION_DENIED для отрицательных сценариев ожидаемы. Успех определяют проверки assert и код завершения скрипта. Сценарий создаёт 10 000 синтетических записей внутри эмулятора.

## Чек-лист консоли для исходной версии

1. **Authentication** → Sign-in method → включить **Google**, указать имя проекта
   и email поддержки. Для Android-приложения добавить SHA-1 debug/release ключей.
2. **Firestore Database** → Create database → Production mode → регион
   `europe-west1` (или ближайший).
3. **Firestore Database** → Rules → вставить содержимое `firestore.rules` → Publish.
4. **Project settings** → Your apps → Add app → Android:
   - package name: `com.expeysi.app`
   - nickname: `expeysi-android`
   - скачать `google-services.json` — кладётся в `android/app/`.
     **В git не коммитить** (файл в `.gitignore`).

## Файлы

- `firestore.rules` — правила безопасности: доступ к данным семьи только у её
  членов; присоединение — созданием своего документа в `members/` по коду семьи.

Модель данных и правила слияния — в [архиве 0.2.0](../docs/v0.2.0/data-model.md).

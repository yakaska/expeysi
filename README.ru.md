# Expeysi — семейный бюджет для Android

[English](README.md) · **Русский**

Expeysi — бесплатное приложение с открытым исходным кодом для совместного учёта доходов и расходов. Ведите бюджет вдвоём или всей семьёй. Запишите покупку продуктов на одном телефоне, и после синхронизации на другом появится новый остаток.

[![Скачать APK из последнего релиза](https://img.shields.io/github/v/release/yakaska/expeysi?style=for-the-badge&logo=android&logoColor=white&color=146C43&label=%D0%A1%D0%BA%D0%B0%D1%87%D0%B0%D1%82%D1%8C%20APK)](https://github.com/yakaska/expeysi/releases/latest)
[![GPL 3.0](https://img.shields.io/badge/license-GPL%203.0-315DAA?style=for-the-badge)](LICENSE)
[![Загрузки](https://img.shields.io/github/downloads/yakaska/expeysi/total?style=for-the-badge&color=315DAA)](https://github.com/yakaska/expeysi/releases)

Android 8.0 и новее · Вход через Google · Русский и английский интерфейс

<p align="center">
  <img src="docs/media/ru-0.png" width="32%" alt="Общий баланс и движение средств">
  <img src="docs/media/ru-1.png" width="32%" alt="История операций">
  <img src="docs/media/ru-2.png" width="32%" alt="Расходы по категориям">
</p>

*Снимки экранов Expeysi 0.3.2 с вымышленными данными.*

## Возможности

- Ведите отдельные книги для повседневных расходов и поездок. В каждой книге свои счета и категории.
- Учитывайте наличные и карты в разных валютах. При переводе указывайте курс и комиссию.
- Отмечайте, кто кому должен, записывайте частичные погашения и взаимозачёты.
- Ищите операции по периоду, счёту, валюте и категории. Сравнивайте расходы по категориям в отчётах.

## Как начать вести бюджет вместе

> **Переходите с 0.2.0?** До обновления сохраните полный расширенный CSV вне приложения. История автоматически не переносится. Следуйте [инструкции по переезду](docs/migration.md).

1. На каждом телефоне откройте [последний релиз](https://github.com/yakaska/expeysi/releases/latest). В разделе **Assets** скачайте файл с расширением `.apk` и установите его.
2. Подключитесь к интернету и войдите через Google. Одному участнику нужно создать семью и передать остальным код приглашения.
3. На остальных телефонах выберите присоединение к семье и введите код. Откройте одну и ту же книгу.

## Частые вопросы

**Можно ли записывать расходы без интернета?** Да, если книга уже загружена на телефон. Изменения синхронизируются, когда связь восстановится.

**Где хранятся данные?** На телефоне в базе Room и в облаке Google Cloud Firestore для синхронизации между участниками семьи. Для входа используется Firebase Authentication.

**Как сохранить резервную копию?** Экспортируйте активные и архивные книги семьи в файл `.expeisy`. Можно задать пароль. При восстановлении появятся отдельные копии книг, существующие записи сохранятся.

## Для разработчиков

Приложение написано на Kotlin с Jetpack Compose и Material 3. Для сборки нужны JDK 17 и Android SDK 36. Укажите путь к SDK в `android/local.properties`, [настройте Firebase](firebase/README.md) и поместите свой `google-services.json` в `android/app/`. Из каталога `android/` выполните `./gradlew :app:assembleDebug`.

[Архитектура](docs/architecture.md) · [Модель данных](docs/data-model.md) · [Операции](docs/financial-events.md) · [Долги](docs/debts.md) · [Синхронизация](docs/sync.md) · [Копии](docs/backup.md) · [План](docs/plan.md) · [Проверки](docs/testing.md) · [Выпуск](docs/releases.md) · [Правила разработки](AGENTS.md) · [Архив](docs/v0.2.0/data-model.md)

Код и APK распространяются по лицензии [GNU GPL v3](LICENSE).

[![Keep Android Open](docs/media/open-ru.png)](https://keepandroidopen.org/ru/)

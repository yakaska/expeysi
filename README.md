# Expeysi — Shared expense tracker for Android

**English** · [Русский](README.ru.md)

Expeysi is a free, open-source app for couples and families to track income and expenses together. Record a grocery run on one phone and see the updated household balance on the other.

[![Download APK from the latest release](https://img.shields.io/github/v/release/yakaska/expeysi?style=for-the-badge&logo=android&logoColor=white&color=146C43&label=Download%20APK)](https://github.com/yakaska/expeysi/releases/latest)
[![GPL 3.0](https://img.shields.io/badge/license-GPL%203.0-315DAA?style=for-the-badge)](LICENSE)
[![Downloads](https://img.shields.io/github/downloads/yakaska/expeysi/total?style=for-the-badge&color=315DAA)](https://github.com/yakaska/expeysi/releases)

Android 8.0 or later · Google sign-in · English and Russian

<p align="center">
  <img src="docs/media/en-0.png" width="32%" alt="Family balance and cash flow">
  <img src="docs/media/en-1.png" width="32%" alt="Transaction history">
  <img src="docs/media/en-2.png" width="32%" alt="Spending by category">
</p>

*Screenshots from Expeysi 0.3.2 with sample data.*

## Features

- Keep everyday spending and travel in separate ledgers, each with its own accounts and categories.
- Track cash and cards in multiple currencies. Record exchange rates and transfer fees.
- See who owes whom, record partial repayments and offset mutual debts.
- Filter transactions by date, account, currency or category. Compare spending across categories in reports.

## Start tracking expenses together

> **Upgrading from 0.2.0?** Save a full extended CSV export outside the app before updating. History does not migrate automatically. Follow the [migration guide in Russian](docs/migration.md).

1. On each phone, open the [latest release](https://github.com/yakaska/expeysi/releases/latest). Under **Assets**, download and install the file ending in `.apk`.
2. Connect to the internet and sign in with Google. One person creates a family and shares the invitation code with the others.
3. On the other phones, choose to join a family and enter the code. Open the same ledger on each phone.

## FAQ

**Can I add expenses offline?** Yes, once you’ve downloaded the ledger. Changes sync when you reconnect.

**Where is my data stored?** Expeysi stores records locally in Room and syncs them across family members’ devices through Google Cloud Firestore. Sign-in uses Firebase Authentication.

**How do I back up my data?** Export the family’s active and archived ledgers to a single `.expeisy` file with an optional password. Restoring creates independent copies and leaves existing ledgers intact.

## For developers

Expeysi uses Kotlin, Jetpack Compose and Material 3. Install JDK 17 and Android SDK 36. Set `sdk.dir` in `android/local.properties`, [configure Firebase](firebase/README.md) and place your `google-services.json` in `android/app/`. Run `./gradlew :app:assembleDebug` from `android/`.

[Architecture](docs/architecture.md) · [Data model](docs/data-model.md) · [Sync](docs/sync.md) · [Backups](docs/backup.md) · [Release process](docs/releases.md) · [Full documentation index in Russian](README.ru.md#для-разработчиков)

Source code and APKs are licensed under the [GNU GPL v3](LICENSE).

[![Keep Android Open](docs/media/open-en.png)](https://keepandroidopen.org/)

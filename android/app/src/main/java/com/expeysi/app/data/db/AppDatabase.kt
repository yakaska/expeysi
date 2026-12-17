package com.expeysi.app.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.expeysi.app.data.seed.CurrencySeed
import com.expeysi.app.data.seed.PresetData
import java.util.UUID

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN currencyCode TEXT NOT NULL DEFAULT 'RUB'")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS currencies (" +
                "code TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, symbol TEXT NOT NULL)",
        )
        CurrencySeed.all.forEach { row ->
            db.execSQL(
                "INSERT OR IGNORE INTO currencies (code, name, symbol) VALUES (?, ?, ?)",
                arrayOf(row.code, row.name, row.symbol),
            )
        }
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS balances (" +
                "id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, currencyCode TEXT NOT NULL, " +
                "deleted INTEGER NOT NULL DEFAULT 0, updatedAt INTEGER NOT NULL)",
        )
        db.execSQL("ALTER TABLE accounts ADD COLUMN balanceId TEXT NOT NULL DEFAULT ''")

        // По балансу на каждую валюту существующих счетов. id детерминированный
        // от кода валюты — одинаковый на всех устройствах, что важно для синка.
        val codes = mutableListOf<String>()
        db.query("SELECT DISTINCT currencyCode FROM accounts").use { cursor ->
            while (cursor.moveToNext()) codes.add(cursor.getString(0))
        }
        val now = System.currentTimeMillis()
        codes.forEach { code ->
            val id = UUID.nameUUIDFromBytes("expeysi-balance-$code".toByteArray()).toString()
            val name = if (code == "RUB") "Основной" else "Баланс $code"
            db.execSQL(
                "INSERT OR IGNORE INTO balances (id, name, currencyCode, deleted, updatedAt) " +
                    "VALUES (?, ?, ?, 0, ?)",
                arrayOf(id, name, code, now),
            )
            db.execSQL("UPDATE accounts SET balanceId = ? WHERE currencyCode = ?", arrayOf(id, code))
        }
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE categories ADD COLUMN colorKey TEXT NOT NULL DEFAULT 'default'")
        val now = System.currentTimeMillis()
        PresetData.categories.forEach { c ->
            // Новые предзаписанные категории доезжают на существующие установки;
            // уже существующие (в т.ч. переименованные) получают только цвет.
            db.execSQL(
                "INSERT OR IGNORE INTO categories (id, name, iconKey, type, colorKey, deleted, updatedAt) " +
                    "VALUES (?, ?, ?, ?, ?, 0, ?)",
                arrayOf(c.id, c.name, c.iconKey, c.type.wire, c.colorKey, now),
            )
            db.execSQL("UPDATE categories SET colorKey = ? WHERE id = ?", arrayOf(c.colorKey, c.id))
        }
        // «Продукты» → «Еда», только если пользователь не переименовывал категорию.
        db.execSQL(
            "UPDATE categories SET name = 'Еда', iconKey = 'restaurant' " +
                "WHERE id = '00000000-0000-4000-8000-000000000101' AND name = 'Продукты'",
        )
        // Цвета для старых предзаписанных категорий, которых нет в новом наборе.
        mapOf(
            "00000000-0000-4000-8000-000000000104" to "orange", // Кафе
            "00000000-0000-4000-8000-000000000107" to "default", // Прочее (расход)
            "00000000-0000-4000-8000-000000000202" to "green", // Подработка
            "00000000-0000-4000-8000-000000000203" to "default", // Прочее (доход)
        ).forEach { (id, colorKey) ->
            db.execSQL("UPDATE categories SET colorKey = ? WHERE id = ?", arrayOf(colorKey, id))
        }
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE accounts ADD COLUMN colorKey TEXT NOT NULL DEFAULT 'default'")
        PresetData.accounts.forEach { a ->
            db.execSQL("UPDATE accounts SET colorKey = ? WHERE id = ?", arrayOf(a.colorKey, a.id))
        }
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE balances ADD COLUMN iconKey TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE balances ADD COLUMN colorKey TEXT NOT NULL DEFAULT 'default'")
        // Иконка и цвет пресет-баланса (детерминированный id), как с цветами счетов в 5→6.
        db.execSQL(
            "UPDATE balances SET iconKey = 'payments', colorKey = 'blue' WHERE id = ?",
            arrayOf(PresetData.BALANCE_MAIN_ID),
        )
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // В существующих БД символы записаны INSERT OR IGNORE-ом из старого сида
        // (Locale.ROOT возвращает ISO-код вместо глифа); выравниваем по сиду.
        CurrencySeed.all.forEach { row ->
            db.execSQL(
                "UPDATE currencies SET symbol = ? WHERE code = ?",
                arrayOf(row.symbol, row.code),
            )
        }
    }
}

val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Поля ног перевода: связка пары и счёт на другой стороне; у обычных
        // операций значения пустые, существующим записям их добавляет дефолт.
        db.execSQL("ALTER TABLE transactions ADD COLUMN linkedId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN counterpartyAccountId TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Комиссия перевода отдельным полем ноги списания; существующим
        // записям миграция ставит ноль — «без комиссии».
        db.execSQL("ALTER TABLE transactions ADD COLUMN feeMinor INTEGER NOT NULL DEFAULT 0")
    }
}

val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Долги: вторая сторона операции — контрагент вместо счёта-получателя,
        // срок возврата у долга выданного и взятого. Существующим записям
        // миграция ставит пустого контрагента и NULL-срок, новые таблицы пустые.
        db.execSQL("ALTER TABLE transactions ADD COLUMN counterpartyId TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE transactions ADD COLUMN dueDate INTEGER")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS counterparties (" +
                "id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, " +
                "note TEXT NOT NULL DEFAULT '', archived INTEGER NOT NULL DEFAULT 0, " +
                "deleted INTEGER NOT NULL DEFAULT 0, updatedAt INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS debt_adjustments (" +
                "id TEXT NOT NULL PRIMARY KEY, counterpartyId TEXT NOT NULL, kind TEXT NOT NULL, " +
                "amountMinor INTEGER NOT NULL, currencyCode TEXT NOT NULL, date INTEGER NOT NULL, " +
                "note TEXT NOT NULL DEFAULT '', countInStats INTEGER NOT NULL DEFAULT 0, " +
                "deleted INTEGER NOT NULL DEFAULT 0, updatedAt INTEGER NOT NULL)",
        )
    }
}

val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Привязка погашения к долговому выдачу или займу, которое оно
        // уменьшает; у существующих записей привязки не было — NULL.
        db.execSQL("ALTER TABLE transactions ADD COLUMN debtTargetId TEXT")
    }
}

/** Все миграции в порядке возрастания версий: регистрирует DataModule, гоняют миграционные тесты. */
val ALL_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_1_2,
    MIGRATION_2_3,
    MIGRATION_3_4,
    MIGRATION_4_5,
    MIGRATION_5_6,
    MIGRATION_6_7,
    MIGRATION_7_8,
    MIGRATION_8_9,
    MIGRATION_9_10,
    MIGRATION_10_11,
    MIGRATION_11_12,
)

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        CurrencyEntity::class,
        BalanceEntity::class,
        CounterpartyEntity::class,
        DebtAdjustmentEntity::class,
    ],
    version = 12,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun currencyDao(): CurrencyDao
    abstract fun balanceDao(): BalanceDao
    abstract fun counterpartyDao(): CounterpartyDao
    abstract fun debtAdjustmentDao(): DebtAdjustmentDao
}

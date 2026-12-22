package com.expeysi.app.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Миграция 11→12 против коммитнутых схем: v11 собирается из assets по `11.json`,
 * сырым SQL вставляются строки, `runMigrationsAndValidate` накатывает миграцию
 * и валидирует результат по `12.json`. Схемы лежат ассетами androidTest
 * (`schemas/` в build.gradle.kts).
 */
@RunWith(AndroidJUnit4::class)
class Migration11To12Test {

    private val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    // Задача D8 запрещает пробелы в именах методов androidTest (в отличие от JVM-тестов).
    @Test
    fun migration11To12_oldRowsGetNullTarget_bindingReadable() {
        helper.createDatabase(DB_NAME, 11).use { db ->
            db.execSQL(
                "INSERT INTO transactions " +
                    "(id, type, amountMinor, accountId, categoryId, date, note, linkedId, counterpartyAccountId, " +
                    "feeMinor, counterpartyId, dueDate, deleted, updatedAt, updatedBy) " +
                    "VALUES ('old', 'expense', 500, 'acc', 'cat', 1000, '', '', '', 0, '', '', 0, 1, 'u')",
            )
        }

        val db = helper.runMigrationsAndValidate(DB_NAME, 12, true, MIGRATION_11_12)

        // Существующим записям привязка не досталась: колонка появилась NULL'ом.
        db.query("SELECT debtTargetId FROM transactions WHERE id = 'old'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertTrue(cursor.isNull(0))
        }
        // Привязка пишется и читается: id операции, которую погашение уменьшает.
        db.execSQL(
            "INSERT INTO transactions " +
                "(id, type, amountMinor, accountId, categoryId, date, note, linkedId, counterpartyAccountId, " +
                "feeMinor, counterpartyId, dueDate, debtTargetId, deleted, updatedAt, updatedBy) " +
                "VALUES ('repay', 'income', 1000, 'acc', '', '', '', '', '', 0, 'c1', '', 't1', 0, 2, 'u')",
        )
        db.query("SELECT debtTargetId FROM transactions WHERE id = 'repay'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("t1", cursor.getString(0))
        }
        db.close()
    }

    private companion object {
        const val DB_NAME = "migration-11-12-test"
    }
}

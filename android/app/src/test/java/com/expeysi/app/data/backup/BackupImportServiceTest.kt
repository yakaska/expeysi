package com.expeysi.app.data.backup

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.expeysi.app.data.db.AppDatabase
import com.expeysi.app.data.db.CurrencyEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupImportServiceTest {
    @Test
    fun ownRoomExportImportsForeignBalanceWithDefaultAccountCurrency() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("roundtrip", Context.MODE_PRIVATE)
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val file = File.createTempFile("roundtrip-", ".expeisy", context.cacheDir)
        try {
            val source = parseBackupData(financialFixture())
            val foreign = source.copy(
                currencies = source.currencies + CurrencyEntity("USD", "Dollar", "$"),
                balances = source.balances.map { it.copy(currencyCode = "USD") },
            )
            val original = db.appendBackup(foreign)
            val uri = Uri.fromFile(file)
            BackupExportService(context, db, prefs) { null }.export(uri)
            var uploaded: BackupData? = null
            BackupImportService(context, db) { uploaded = it }.importBackup(uri, null)
            val imported = requireNotNull(uploaded)
            assertNotEquals(original.balances.single().id, imported.balances.single().id)
            assertEquals("USD", imported.balances.single().currencyCode)
            assertEquals("RUB", imported.accounts.first().currencyCode)
            assertTrue(imported.accounts.all { it.balanceId == imported.balances.single().id })
            assertEquals(8, db.transactionDao().observeAll().first().size)
            assertEquals(2, db.debtAdjustmentDao().observeAll().first().size)
            assertTrue(imported.categories.single().deleted)
        } finally {
            db.close()
            file.delete()
        }
    }

    @Test
    fun repeatedImportAddsIndependentCopiesWithoutReplacingCurrencies() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java).build()
        try {
            val original = CurrencyEntity("RUB", "Original", "R")
            db.currencyDao().insertAll(listOf(original))
            val data = parseBackupData(financialFixture())
            db.balanceDao().upsert(data.balances.single())
            val first = db.appendBackup(data)
            val second = db.appendBackup(data)
            assertEquals(listOf(original), db.currencyDao().listAll())
            assertEquals(data.balances.single(), db.balanceDao().byId("b"))
            assertEquals(3, db.balanceDao().observeActive().first().size)
            assertNotEquals(first.balances.single().name, second.balances.single().name)
            assertNotEquals(first.transactions.first().linkedId, second.transactions.first().linkedId)
            assertEquals(4, db.accountDao().observeAll().first().size)
            assertEquals(8, db.transactionDao().observeAll().first().size)
            assertEquals(2, db.counterpartyDao().observeAll().first().size)
            assertEquals(2, db.debtAdjustmentDao().observeAll().first().size)
            assertTrue(db.categoryDao().observeAll().first().all { it.deleted })
        } finally {
            db.close()
        }
    }
}

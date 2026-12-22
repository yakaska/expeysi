package com.expeysi.app.data.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.expeysi.app.data.db.AppDatabase
import com.expeysi.app.data.importer.importedBalanceName
import com.expeysi.app.data.sync.SyncEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import javax.inject.Inject

class BackupImportService internal constructor(
    private val context: Context,
    private val database: AppDatabase,
    private val upload: suspend (BackupData) -> Unit,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        database: AppDatabase,
        syncEngine: SyncEngine,
    ) : this(context, database, { copy ->
        syncEngine.uploadImportedData(
            copy.balances,
            copy.accounts,
            copy.categories,
            copy.transactions,
            copy.counterparties,
            copy.debtAdjustments,
        )
    })

    suspend fun importBackup(uri: Uri, password: CharArray?): Unit = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open backup")
        val files = input.use { BackupReader.read(it, password) }
        val source = try {
            parseBackupData(files)
        } catch (error: RuntimeException) {
            if (error is CancellationException) throw error
            throw BackupFormatException(error)
        }
        val copy = database.appendBackup(source)
        try {
            upload(copy)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Локальная копия уже сохранена. При следующем старте синхронизации
            // uploadMissingLocal отправит недостающие записи без повторного импорта.
            Log.w("BackupImport", "Upload deferred after local import", error)
        }
    }
}

internal suspend fun AppDatabase.appendBackup(source: BackupData): BackupData = withTransaction {
    val names = balanceDao().observeActive().first().map { it.name }.toSet()
    val copy = source.remap(names, System.currentTimeMillis())
    // У валют общий справочник с INSERT OR IGNORE. Остальные ключи у копии новые.
    currencyDao().insertAll(copy.currencies)
    balanceDao().upsertAll(copy.balances)
    accountDao().upsertAll(copy.accounts)
    categoryDao().upsertAll(copy.categories)
    counterpartyDao().upsertAll(copy.counterparties)
    transactionDao().upsertAll(copy.transactions)
    debtAdjustmentDao().upsertAll(copy.debtAdjustments)
    copy
}

internal fun BackupData.remap(takenNames: Set<String>, now: Long): BackupData {
    fun uuid() = UUID.randomUUID().toString()
    val balance = balances.associate { it.id to uuid() }
    val account = accounts.associate { it.id to uuid() }
    val category = categories.associate { it.id to uuid() }
    val party = counterparties.associate { it.id to uuid() }
    val links = mutableMapOf<String, String>()
    val names = takenNames.toMutableSet()

    return copy(
        balances = balances.map {
            val name = importedBalanceName(it.name, names)
            if (!it.deleted) names.add(name)
            it.copy(id = balance.getValue(it.id), name = name, updatedAt = now)
        },
        accounts = accounts.map {
            it.copy(id = account.getValue(it.id), balanceId = balance.getValue(it.balanceId), updatedAt = now)
        },
        categories = categories.map { it.copy(id = category.getValue(it.id), updatedAt = now) },
        counterparties = counterparties.map { it.copy(id = party.getValue(it.id), updatedAt = now) },
        transactions = transactions.map { tx ->
            tx.copy(
                id = uuid(),
                accountId = account.getValue(tx.accountId),
                categoryId = category[tx.categoryId].orEmpty(),
                counterpartyAccountId = account[tx.counterpartyAccountId].orEmpty(),
                counterpartyId = party[tx.counterpartyId].orEmpty(),
                linkedId = if (tx.linkedId.isEmpty()) "" else links.getOrPut(tx.linkedId) { uuid() },
                updatedAt = now,
            )
        },
        debtAdjustments = debtAdjustments.map {
            it.copy(id = uuid(), counterpartyId = party.getValue(it.counterpartyId), updatedAt = now)
        },
    )
}

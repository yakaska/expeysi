package com.expeysi.app.data.ledger

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Единственный владелец открытой базы книг в процессе. Экземпляр привязан к паре
 * UID + семья; при смене контекста старый экземпляр закрывается до открытия нового.
 */
@Singleton
class LedgerDatabaseProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private var current: Pair<Pair<String, String>, LedgerDatabase>? = null

    @Synchronized
    internal fun open(userId: String, familyId: String): LedgerDatabase {
        val key = userId to familyId
        current?.let { (openedKey, database) ->
            if (openedKey == key) return database
            database.close()
            current = null
        }
        require(userId.isNotBlank() && familyId.isNotBlank())
        val database = LedgerDatabase.open(context, userId, familyId)
        current = key to database
        return database
    }

    @Synchronized
    internal fun close() {
        current?.second?.close()
        current = null
    }

    @Synchronized
    internal fun currentUserId(): String? = current?.first?.first
}

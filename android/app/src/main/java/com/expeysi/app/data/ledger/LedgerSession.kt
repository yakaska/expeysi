package com.expeysi.app.data.ledger

import android.content.SharedPreferences
import com.expeysi.core.backup.BackupManifest
import com.expeysi.sync.Admission
import com.expeysi.sync.Cloud
import com.expeysi.sync.LedgerSync
import com.expeysi.sync.Temporary
import com.expeysi.sync.admission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.util.UUID

/**
 * Проверка минимальной версии и запуск синхронизации одной семьи.
 * Базу открывает и закрывает централизованный [LedgerDatabaseProvider]; смена
 * книги не закрывает базу и не создаёт второй одновременно работающий sync.
 */
class LedgerSession internal constructor(
    private val versionCache: SharedPreferences,
    private val fetchMinimum: suspend () -> Long,
    private val databases: LedgerDatabaseProvider,
    private val cloud: (String) -> Cloud,
) {
    private class Active(
        val user: String,
        val family: String,
        val scope: CoroutineScope,
        val snapshot: LedgerSnapshot,
    )

    @Volatile
    private var active: Active? = null

    // Снимок отменяется и при уходе из сессии, и при отмене команды экспорта.
    internal suspend fun writeSnapshot(
        user: String,
        family: String,
        output: OutputStream,
        version: String,
    ): BackupManifest {
        val source = active?.takeIf { it.user == user && it.family == family }
            ?: throw SnapshotUnavailable(SnapshotIssue.INCOMPLETE)
        val task = source.scope.async { source.snapshot.write(output, version) }
        return try {
            task.await()
        } finally {
            withContext(NonCancellable) { task.cancelAndJoin() }
        }
    }

    suspend fun access(code: Long, now: Long = System.currentTimeMillis()): Admission {
        val cached = if (versionCache.contains(KEY_MINIMUM)) versionCache.getLong(KEY_MINIMUM, 0) else null
        if (cached != null && now - versionCache.getLong(KEY_CHECKED, 0) in 0L until CACHE_MILLIS) {
            return admission(code, cached)
        }
        return try {
            val minimum = fetchMinimum()
            versionCache.edit()
                .putLong(KEY_MINIMUM, minimum)
                .putLong(KEY_CHECKED, now)
                .apply()
            admission(code, minimum)
        } catch (_: Temporary) {
            admission(code, cached)
        }
    }

    /**
     * Запускает observation каталога и выбранной книги. Возвращается только при
     * запрете входа; при ALLOW корутина живёт до отмены вызывающей стороной.
     */
    suspend fun observe(
        code: Long,
        user: String,
        family: String,
        book: UUID?,
        status: (Throwable?) -> Unit,
    ): Admission {
        val result = access(code)
        if (result != Admission.ALLOW) return result
        val database = databases.open(user, family)
        val sync = LedgerSync(RoomReplica(database, user), cloud(family))
        supervisorScope {
            active = Active(user, family, this, LedgerSnapshot(database, sync))
            try {
                sync.observe(book, status)
            } finally {
                active = null
            }
        }
        return result
    }

    private companion object {
        const val KEY_MINIMUM = "minimum"
        const val KEY_CHECKED = "checked"
        const val CACHE_MILLIS = 3_600_000L
    }
}

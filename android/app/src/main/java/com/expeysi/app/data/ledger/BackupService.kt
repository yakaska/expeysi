package com.expeysi.app.data.ledger

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.Room
import com.expeysi.app.R
import com.expeysi.app.data.AccountSession
import com.expeysi.core.backup.BackupCodec
import com.expeysi.core.backup.BackupManifest
import com.expeysi.core.backup.BackupProtection
import com.expeysi.core.backup.BackupRecord
import com.expeysi.core.backup.Book
import com.expeysi.core.backup.PasswordBackupCodec
import com.google.firebase.firestore.FirebaseFirestore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.conscrypt.Conscrypt
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

internal class PasswordNeeded : Exception()
internal class PasswordInvalid : Exception()

internal data class BackupTarget(val user: String, val family: String)

internal class ImportPreview(
    val manifest: BackupManifest,
    val attempt: ImportAttempt,
    val previous: ImportAttempt?,
    val target: BackupTarget,
    val cloud: ImportCloud?,
    val stage: ImportStage,
    private val cleanup: () -> Unit,
) : Closeable {
    override fun close() = cleanup()
}

@Singleton
internal class BackupService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val manager: LedgerSessionManager,
    private val accounts: AccountSession,
    private val firestore: FirebaseFirestore,
) {
    private val encrypted by lazy { PasswordBackupCodec(Conscrypt.newProvider()) }
    private val lock = Mutex()
    private val resolver get() = context.contentResolver
    private val directory by lazy {
        File(context.cacheDir, "family-backups").apply {
            mkdirs()
            // При первом запуске после гибели процесса удаляем оставшиеся рабочие файлы.
            listFiles()?.filter { it.isFile }?.forEach { it.delete() }
        }
    }

    fun target(): BackupTarget {
        val family = manager.state.value as? SessionState.Family ?: throw BackupChanged()
        return BackupTarget(accounts.currentUserId.value ?: throw BackupChanged(), family.familyId)
    }

    private fun checkTarget(expected: BackupTarget) {
        if (target() != expected) throw BackupChanged()
    }

    private suspend fun digest(uri: Uri): ByteArray {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65536)
        (resolver.openInputStream(uri) ?: throw IOException()).use { input ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                hash.update(buffer, 0, n)
            }
        }
        return hash.digest()
    }

    private fun existingContent(uri: Uri): Boolean = try {
        resolver.openInputStream(uri)?.use { it.read() >= 0 } ?: false
    } catch (_: Exception) {
        false
    }

    // URI получается исключительно из CreateDocument. Существующие документы не перезаписываем.
    suspend fun export(uri: Uri, target: BackupTarget, password: CharArray?, confirmation: CharArray) {
        var success = false
        var existed = false
        try {
            lock.withLock {
                checkTarget(target)
                // Некоторые провайдеры возвращают URI выбранного файла для замены.
                // Старую копию не усекаем: недописанный файл хуже отказа.
                existed = existingContent(uri)
                if (existed) throw IOException("Backup target already exists")
                val file = File.createTempFile("export-", ".tmp", directory)
                try {
                    val manifest = file.outputStream().buffered().use { output ->
                        if (password == null) {
                            manager.writeFamilySnapshot(output)
                        } else {
                            encrypted.writeSnapshot(output, password, confirmation, manager::writeFamilySnapshot)
                        }
                    }
                    currentCoroutineContext().ensureActive()
                    val checked = file.inputStream().buffered().use { input ->
                        if (password == null) BackupCodec.read(input) else encrypted.read(input, password)
                    }
                    require(checked == manifest)
                    checkTarget(target)
                    val hash = MessageDigest.getInstance("SHA-256")
                    file.inputStream().use { input ->
                        (resolver.openOutputStream(uri, "wt") ?: throw IOException()).use { output ->
                            val buffer = ByteArray(65536)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val n = input.read(buffer)
                                if (n < 0) break
                                hash.update(buffer, 0, n)
                                output.write(buffer, 0, n)
                            }
                        }
                    }
                    if (!hash.digest().contentEquals(digest(uri))) throw IOException()
                    checkTarget(target)
                    success = true
                } finally {
                    file.delete()
                }
            }
        } finally {
            if (!success && !existed) runCatching { DocumentsContract.deleteDocument(resolver, uri) }
        }
    }

    private fun decode(
        uri: Uri,
        password: CharArray?,
        accept: (String, BackupRecord) -> Unit,
    ): BackupManifest = (resolver.openInputStream(uri) ?: throw IOException()).buffered().use { input ->
        when (PasswordBackupCodec.detect(input)) {
            BackupProtection.PLAIN -> BackupCodec.read(input, accept)
            BackupProtection.PASSWORD -> {
                if (password == null) throw PasswordNeeded()
                try {
                    encrypted.read(input, password, accept)
                } catch (e: java.security.GeneralSecurityException) {
                    throw PasswordInvalid()
                } catch (e: IOException) {
                    // Обрыв или повреждение шифротекста Jagged сообщает IOException,
                    // а не ошибкой AEAD. Для пользователя это тот же неверный/повреждённый файл.
                    throw PasswordInvalid()
                }
            }
        }
    }

    suspend fun preview(uri: Uri, target: BackupTarget, password: CharArray?): ImportPreview = lock.withLock {
        checkTarget(target)
        val job = currentCoroutineContext()
        val titles = linkedMapOf<String, String>()
        val manifest = decode(uri, password) { source, row ->
            job.ensureActive()
            if (row is Book) {
                require(row.name.isNotBlank())
                titles[source] = row.name
            }
        }
        require(titles.isNotEmpty())
        val remote = ImportCloud(firestore, target.family, manifest)
        var available = true
        val previous = try {
            remote.latest()
        } catch (_: com.google.firebase.firestore.FirebaseFirestoreException) {
            // Проверка файла доступна и без сети. Публикация требует подтверждённой истории.
            available = false
            null
        }
        checkTarget(target)
        val catalog = (manager.state.value as SessionState.Family).catalog
        val cloud = remote.takeIf { available && catalog.catalogLoaded }
        val used = (catalog.active + catalog.archived + catalog.trash).map { it.name }.toMutableSet()
        previous?.names?.values?.let { used += it }
        val names = titles.mapValues { (_, title) ->
            var candidate = title
            var n = 1
            while (!used.add(candidate)) {
                candidate = if (n == 1) {
                    context.getString(R.string.backup_copy_name, title)
                } else {
                    context.getString(R.string.backup_copy_number, title, n)
                }
                n++
            }
            candidate
        }
        val attempt = previous?.takeIf { it.finished == null }
            ?: ImportAttempt(UUID.randomUUID().toString(), System.currentTimeMillis(), names)
        job.ensureActive()
        val file = File(directory, "import-${UUID.randomUUID()}.db")
        val db = Room.databaseBuilder(context, LedgerDatabase::class.java, file.absolutePath).build()
        fun cleanup() {
            try {
                db.close()
            } finally {
                android.database.sqlite.SQLiteDatabase.deleteDatabase(file)
            }
        }
        try {
            val stage = ImportStage(db, UUID.fromString(attempt.id), target.user, attempt.started, attempt.names)
            db.runInTransaction(
                Runnable {
                    val verified = decode(uri, password) { source, row ->
                        job.ensureActive()
                        stage.accept(source, row)
                    }
                    if (verified != manifest) throw BackupChanged()
                    stage.verify { job.ensureActive() }
                },
            )
            job.ensureActive()
            checkTarget(target)
            ImportPreview(manifest, attempt, previous, target, cloud, stage, ::cleanup)
        } catch (e: Throwable) {
            cleanup()
            throw e
        }
    }

    suspend fun confirm(preview: ImportPreview) = lock.withLock {
        checkTarget(preview.target)
        requireNotNull(preview.cloud).publish(preview.stage, preview.attempt, preview.previous) { checkTarget(preview.target) }
        checkTarget(preview.target)
    }
}

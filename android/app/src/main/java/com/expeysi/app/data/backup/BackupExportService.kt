package com.expeysi.app.data.backup

import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.net.Uri
import android.util.JsonWriter
import androidx.room.withTransaction
import com.expeysi.app.data.AuthRepository
import com.expeysi.app.data.db.AppDatabase
import com.expeysi.app.domain.TxType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.Instant
import javax.inject.Inject

class BackupExportService internal constructor(
    private val context: Context,
    private val database: AppDatabase,
    private val prefs: SharedPreferences,
    private val userId: () -> String?,
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        database: AppDatabase,
        prefs: SharedPreferences,
        auth: AuthRepository,
    ) : this(context, database, prefs, { auth.userId })

    suspend fun export(uri: Uri, password: CharArray? = null): Unit = withContext(Dispatchers.IO) {
        require(password == null || password.isNotEmpty())
        val archive = File.createTempFile("backup-", ".zip", context.cacheDir)
        try {
            val digest = sha256()
            DigestOutputStream(archive.outputStream().buffered(), digest).use { output ->
                BackupWriter.write(output, password) { writeSnapshot(this) }
            }
            currentCoroutineContext().ensureActive()
            val resolver = context.contentResolver
            val output = resolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open backup")
            output.use { target ->
                archive.inputStream().use { it.transfer(target) }
            }
            // Проверяем именно документ провайдера, включая центральный каталог ZIP.
            val actual = sha256()
            val input = resolver.openInputStream(uri) ?: throw IOException("Cannot read backup")
            input.use { it.transfer(DigestOutputStream(DiscardOutput, actual)) }
            if (!actual.digest().contentEquals(digest.digest())) throw IOException("Backup checksum mismatch")
        } finally {
            archive.delete()
        }
    }

    private suspend fun InputStream.transfer(target: OutputStream) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val size = read(buffer)
            if (size < 0) return
            target.write(buffer, 0, size)
        }
    }

    private suspend fun writeSnapshot(writer: BackupWriter) {
        database.withTransaction {
            val db = database.openHelper.writableDatabase
            val createdAt = Instant.now()
            val settings = settings()
            for (table in BackupWriter.tables) {
                currentCoroutineContext().ensureActive()
                // Сохраняем исходные столбцы SQLite, включая флаги 0/1 и удалённые строки.
                db.query("SELECT * FROM `$table`").use { cursor ->
                    writer.entry("$table.json") { output ->
                        val json = JsonWriter(output.bufferedWriter())
                        val columns = cursor.columnNames
                        var count = 0
                        json.beginArray()
                        while (cursor.moveToNext()) {
                            currentCoroutineContext().ensureActive()
                            json.beginObject()
                            columns.forEachIndexed { index, column ->
                                json.name(column)
                                when (cursor.getType(index)) {
                                    Cursor.FIELD_TYPE_NULL -> json.nullValue()
                                    Cursor.FIELD_TYPE_INTEGER -> json.value(cursor.getLong(index))
                                    Cursor.FIELD_TYPE_FLOAT -> json.value(cursor.getDouble(index))
                                    Cursor.FIELD_TYPE_STRING -> json.value(cursor.getString(index))
                                    else -> throw IOException("Unsupported column $table.$column")
                                }
                            }
                            json.endObject()
                            count++
                        }
                        json.endArray().flush()
                        count
                    }
                }
            }
            writer.entry("settings.json") { output ->
                output.write(settings.toString().toByteArray())
                settings.length()
            }
            writer.finish(createdAt, db.version)
        }
    }

    private fun settings(): JSONObject {
        val user = userId() ?: "local"
        val values = prefs.all
        val result = JSONObject()
        values.forEach { (key, value) ->
            if (key in SETTINGS || key.startsWith("last_transfer_rate:")) result.put(key, value)
        }
        result.put("last_transaction_account", values["last_transaction_account:$user"])
        result.put("last_debt_counterparty", values["last_debt_counterparty:$user"])
        TxType.entries.forEach { type ->
            result.put("last_transaction_category:${type.wire}", values["last_transaction_category:$user:${type.wire}"])
        }
        return result
    }

    private fun sha256(): MessageDigest = MessageDigest.getInstance("SHA-256")

    private object DiscardOutput : OutputStream() {
        override fun write(b: Int) = Unit

        override fun write(b: ByteArray, off: Int, len: Int) = Unit
    }

    private companion object {
        val SETTINGS = setOf("theme_mode", "selected_balance_id", "reminder_enabled", "reminder_hour", "reminder_minute")
    }
}

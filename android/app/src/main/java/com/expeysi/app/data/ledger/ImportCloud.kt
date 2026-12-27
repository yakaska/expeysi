package com.expeysi.app.data.ledger

import com.expeysi.core.backup.BackupManifest
import com.expeysi.sync.Record
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await

internal data class ImportAttempt(
    val id: String,
    val started: Long,
    val names: Map<String, String>,
    val finished: Long? = null,
)

internal class BackupChanged : Exception()

internal class ImportCloud(
    private val db: FirebaseFirestore,
    family: String,
    private val manifest: BackupManifest,
) {
    private val root = db.collection("families").document(family)
    private val books = root.collection("ledgers")
    private val state = root.collection("backupImports").document(manifest.backupId)
    private val fingerprint = manifest.fingerprint()

    suspend fun latest(): ImportAttempt? {
        val doc = state.get(Source.SERVER).await()
        if (!doc.exists()) return null
        if (doc.getString("digest") != fingerprint) throw BackupChanged()
        val names = doc.get("names") as Map<*, *>
        return ImportAttempt(
            requireNotNull(doc.getString("attempt")),
            requireNotNull(doc.getLong("started")),
            names.entries.associate { it.key as String to it.value as String },
            doc.getTimestamp("finished")?.toDate()?.time,
        )
    }

    private fun DocumentSnapshot.matches(attempt: ImportAttempt) = getString("attempt") == attempt.id && getString("digest") == fingerprint

    private fun Record.payload() = data + mapOf(
        "syncedAt" to FieldValue.serverTimestamp(),
        "backupId" to manifest.backupId,
    )

    suspend fun publish(
        stage: ImportStage,
        attempt: ImportAttempt,
        previous: ImportAttempt?,
        checkSession: () -> Unit,
    ) {
        val job = currentCoroutineContext()
        val history = state.collection("attempts").document(attempt.id)
        val headers = stage.books.map { it.wire() }
        val targets = headers.map { it.id.toString() }
        val total = manifest.ledgers.sumOf { ledger -> ledger.entries.drop(1).sumOf { it.count.toLong() } }
        fun guard() {
            job.ensureActive()
            checkSession()
        }
        // Резервирование и проверка повтора являются одной операцией для всех участников.
        val start = db.runTransaction { tx ->
            guard()
            val last = tx.get(state)
            if (last.matches(attempt)) {
                require(last.get("names") == attempt.names && last.get("targets") == targets)
                return@runTransaction requireNotNull(last.getLong("next"))
            }
            if (last.exists() && (previous?.finished == null || !last.matches(previous) || last.get("finished") == null)) {
                throw BackupChanged()
            }
            if (!last.exists() && previous != null) throw BackupChanged()
            for (target in targets) require(!tx.get(books.document(target)).exists())
            val fields = mapOf(
                "attempt" to attempt.id,
                "digest" to fingerprint,
                "started" to attempt.started,
                "names" to attempt.names,
                "targets" to targets,
                "next" to 0L,
                "total" to total,
                "finished" to null,
            )
            tx.set(state, fields)
            tx.set(history, fields)
            0L
        }.await()
        var offset = 0L
        for (records in stage.batches()) {
            guard()
            val first = offset
            val end = first + records.size
            offset = end
            if (end <= start) continue
            db.runTransaction { tx ->
                guard()
                val last = tx.get(state)
                if (!last.matches(attempt)) throw BackupChanged()
                val next = requireNotNull(last.getLong("next"))
                if (next < end) {
                    require(next >= first && last.get("finished") == null)
                    for (record in records.drop((next - first).toInt())) {
                        val parent = books.document(requireNotNull(record.stream.book).toString())
                        tx.set(parent.collection(record.stream.kind.path).document(record.id.toString()), record.payload())
                    }
                    tx.update(state, "next", end)
                }
            }.await()
        }
        require(offset == total)
        // До этой транзакции нет ни одного родительского документа в каталоге.
        db.runTransaction { tx ->
            guard()
            val last = tx.get(state)
            if (!last.matches(attempt)) throw BackupChanged()
            if (last.get("finished") == null) {
                require(last.getLong("next") == total)
                for (target in targets) require(!tx.get(books.document(target)).exists())
                for (header in headers) tx.set(books.document(header.id.toString()), header.payload())
                val done = mapOf("next" to total, "finished" to FieldValue.serverTimestamp())
                tx.update(state, done)
                tx.update(history, done)
            }
        }.await()
    }
}

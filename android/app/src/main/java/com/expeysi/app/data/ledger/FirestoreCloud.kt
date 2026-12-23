package com.expeysi.app.data.ledger

import android.content.Context
import androidx.core.content.edit
import com.expeysi.sync.Admission
import com.expeysi.sync.Bulk
import com.expeysi.sync.Cloud
import com.expeysi.sync.LedgerSync
import com.expeysi.sync.Position
import com.expeysi.sync.Record
import com.expeysi.sync.Stamp
import com.expeysi.sync.Stream
import com.expeysi.sync.Temporary
import com.expeysi.sync.admission
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

private fun FirebaseFirestoreException.classified() = if (code in setOf(Code.ABORTED, Code.UNAVAILABLE, Code.DEADLINE_EXCEEDED, Code.INTERNAL)) Temporary(this) else this

private suspend fun <T> online(block: suspend () -> T): T = try {
    block()
} catch (e: FirebaseFirestoreException) {
    throw e.classified()
}

internal class FirestoreCloud(private val db: FirebaseFirestore, family: String) : Cloud {
    init {
        require(family.isNotBlank() && '/' !in family)
    }
    private val books = db.collection("families").document(family).collection("ledgers")
    private fun collection(s: Stream) = s.book?.let { books.document(it.toString()).collection(s.kind.path) } ?: books
    private fun ref(r: Record) = collection(r.stream).document(r.id.toString())
    private fun control(book: UUID) = books.document(book.toString()).collection("control").document("bulk")
    private fun Stamp.timestamp() = Timestamp(seconds, nanos)
    private fun DocumentSnapshot.record(s: Stream): Record {
        if (metadata.hasPendingWrites() || metadata.isFromCache) throw Temporary()
        val t = requireNotNull(getTimestamp("syncedAt"))
        return Record(s, UUID.fromString(id), requireNotNull(data) - "syncedAt", Stamp(t.seconds, t.nanoseconds))
    }
    private fun ordered(s: Stream) = collection(s).orderBy("syncedAt").orderBy(FieldPath.documentId())

    override suspend fun page(stream: Stream, from: Stamp?, after: Position?, limit: Int) = online {
        val q = ordered(stream)
        val range = when {
            after != null -> q.startAfter(after.time.timestamp(), after.id)
            from != null -> q.startAt(from.timestamp())
            else -> q
        }
        range.limit(limit.toLong()).get(Source.SERVER).await().documents.map { it.record(stream) }
    }

    override fun watch(stream: Stream, from: Stamp?): Flow<List<Record>> = callbackFlow {
        val q = ordered(stream)
        val range = if (from == null) q else q.startAt(from.timestamp())
        var replay = true
        val sub = range.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
            if (error != null) {
                close(error.classified())
                return@addSnapshotListener
            }
            if (snap == null || snap.metadata.isFromCache || snap.metadata.hasPendingWrites()) {
                replay = true
                return@addSnapshotListener
            }
            try {
                val docs = if (replay) snap.documents else snap.documentChanges.map { it.document }.filter { it.exists() }
                replay = false
                val records = docs.map { it.record(stream) }
                if (records.isNotEmpty() && trySend(records).isFailure) close(Temporary())
            } catch (e: Exception) {
                close(e)
            }
        }
        awaitClose { sub.remove() }
    }

    override suspend fun bulk(book: UUID) = online {
        val snap = control(book).get(Source.SERVER).await()
        if (snap.exists()) Bulk(requireNotNull(snap.getString("group")), requireNotNull(snap.getBoolean("done"))) else null
    }

    private fun payload(r: Record) = r.data + ("syncedAt" to FieldValue.serverTimestamp())

    override suspend fun publish(records: List<Record>, part: Int, total: Int): List<Record> = online {
        if (total > 1) {
            val marker = control(requireNotNull(records.first().stream.book))
            val group = requireNotNull(records.first().group)
            db.runTransaction { tx ->
                val old = tx.get(marker)
                val same = old.getString("group") == group
                if (!same && old.getBoolean("done") == false) throw Temporary()
                val next = if (same) requireNotNull(old.getLong("next")).toInt() else 0
                check(part <= next)
                if (next == part) {
                    records.forEach { tx.set(ref(it), payload(it)) }
                    tx.set(marker, mapOf("group" to group, "next" to part + 1, "done" to (part + 1 == total)))
                }
                true
            }.await()
            emptyList()
        } else {
            var pending = records
            while (pending.isNotEmpty()) {
                val batch = db.batch()
                pending.forEach { batch.set(ref(it), payload(it)) }
                try {
                    batch.commit().await()
                    break
                } catch (e: FirebaseFirestoreException) {
                    if (e.code != Code.PERMISSION_DENIED) throw e
                    val saved = pending.mapNotNull { r -> ref(r).get(Source.SERVER).await().takeIf { it.exists() }?.record(r.stream)?.let { it to it.compare(r) } }
                    val winners = saved.filter { it.second > 0 }.map { it.first }
                    if (winners.isNotEmpty()) return@online winners
                    val identical = saved.filter { it.second == 0 }.map { it.first.stream to it.first.id }.toSet()
                    if (identical.isEmpty()) throw e
                    pending = pending.filterNot { (it.stream to it.id) in identical }
                }
            }
            emptyList()
        }
    }
}

internal class LedgerSession(private val context: Context, private val firestore: FirebaseFirestore, private val user: String, private val family: String) {
    private val cache = context.getSharedPreferences("ledger-version", Context.MODE_PRIVATE)
    suspend fun access(code: Long, now: Long = System.currentTimeMillis()): Admission {
        val cached = if (cache.contains("minimum")) cache.getLong("minimum", 0) else null
        if (cached != null && now - cache.getLong("checked", 0) in 0L until 3600000L) return admission(code, cached)
        return try {
            val config = online { firestore.document("config/app").get(Source.SERVER).await() }
            val min = requireNotNull(config.getLong("minVersionCode"))
            cache.edit {
                putLong("minimum", min)
                putLong("checked", now)
            }
            admission(code, min)
        } catch (_: Temporary) {
            admission(code, cached)
        }
    }

    suspend fun observe(code: Long, book: UUID?, status: (Throwable?) -> Unit): Admission {
        val result = access(code)
        if (result != Admission.ALLOW) return result
        val db = LedgerDatabase.open(context, user, family)
        try {
            LedgerSync(RoomReplica(db, user), FirestoreCloud(firestore, family)).observe(book, status)
        } finally {
            db.close()
        }
        return result
    }
}

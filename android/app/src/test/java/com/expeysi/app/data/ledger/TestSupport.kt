package com.expeysi.app.data.ledger

import android.app.Application
import com.expeysi.app.ui.ledger.BookSeeds
import com.expeysi.sync.Bulk
import com.expeysi.sync.Cloud
import com.expeysi.sync.Position
import com.expeysi.sync.Record
import com.expeysi.sync.Stamp
import com.expeysi.sync.Stream
import com.expeysi.sync.Temporary
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Production-набор шаблонов с именами из ресурсов для проверок посева. */
internal fun seedTemplates(application: Application): List<Template> = BookSeeds.categories.map {
    Template(
        key = it.key,
        name = application.getString(it.nameRes),
        icon = it.iconKey,
        color = it.colorKey,
        direction = it.direction,
        role = it.role,
    )
}

/** Сервер в памяти для двух телефонов: ключ записи — поток и UUID. */
internal class MemoryCloud : Cloud {
    private val lock = Any()
    private val rows = linkedMapOf<Pair<Stream, UUID>, Record>()
    private val clock = AtomicLong(1)
    val active: MutableSet<Stream> = ConcurrentHashMap.newKeySet()
    val watchCalls = AtomicLong()
    private val publishCounts = ConcurrentHashMap<Pair<Stream, UUID>, AtomicLong>()

    @Volatile var offline: Boolean = false

    override suspend fun bulk(book: UUID): Bulk? {
        if (offline) throw Temporary()
        return null
    }

    override suspend fun page(stream: Stream, from: Stamp?, after: Position?, limit: Int): List<Record> {
        if (offline) throw Temporary()
        val snapshot = synchronized(lock) {
            rows.values.filter { it.stream == stream }
                .filter { from == null || it.position.time >= from }
                .filter { record ->
                    after == null ||
                        record.position.time > after.time ||
                        (record.position.time == after.time && record.id.toString() > after.id)
                }
                .sortedWith(compareBy({ it.position.time.seconds }, { it.position.time.nanos }, { it.id.toString() }))
                .take(limit)
        }
        return snapshot
    }

    override fun watch(stream: Stream, from: Stamp?): Flow<List<Record>> = flow {
        if (offline) throw Temporary()
        active.add(stream)
        watchCalls.incrementAndGet()
        try {
            val snapshot = synchronized(lock) {
                rows.values.filter { it.stream == stream && (from == null || it.position.time >= from) }
                    .sortedWith(compareBy({ it.position.time.seconds }, { it.position.time.nanos }, { it.id.toString() }))
            }
            if (snapshot.isNotEmpty()) emit(snapshot)
            awaitCancellation()
        } finally {
            active.remove(stream)
        }
    }

    override suspend fun publish(records: List<Record>, part: Int, total: Int): List<Record> {
        if (offline) throw Temporary()
        records.forEach { record ->
            publishCounts.computeIfAbsent(record.stream to record.id) { AtomicLong() }.incrementAndGet()
        }
        synchronized(lock) {
            val winners = records.mapNotNull { record ->
                rows[record.stream to record.id]?.takeIf { it.compare(record) > 0 }
            }
            if (winners.isNotEmpty()) return winners
            for (record in records) {
                val previous = rows[record.stream to record.id]
                if (previous == null || record.compare(previous) > 0) {
                    val stamp = Stamp(clock.getAndIncrement(), 0)
                    rows[record.stream to record.id] = record.copy(stamp = stamp)
                }
            }
            return emptyList()
        }
    }

    fun has(stream: Stream, id: UUID): Boolean = synchronized(lock) { rows.containsKey(stream to id) }

    fun record(stream: Stream, id: UUID): Record? = synchronized(lock) { rows[stream to id] }

    fun rowsFor(stream: Stream): List<Record> = synchronized(lock) { rows.values.filter { it.stream == stream } }

    fun publishCount(stream: Stream, id: UUID): Long = publishCounts[stream to id]?.get() ?: 0L
}

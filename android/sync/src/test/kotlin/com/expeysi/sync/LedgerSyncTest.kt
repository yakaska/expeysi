package com.expeysi.sync

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class LedgerSyncTest {
    private val book = UUID.randomUUID()
    private val events = Stream(Kind.EVENT, book)
    private fun row(id: Int, time: Long = 1, stamp: Long = 1, deleted: Boolean = false, author: String = "a", group: String? = null) = Record(events, UUID(0, id.toLong()), mapOf("schemaVersion" to 1L, "type" to "INCOME", "updatedAt" to time, "updatedBy" to author, "deleted" to deleted, "mutationId" to UUID.randomUUID().toString(), "changeGroupId" to group), Stamp(10, stamp.toInt()))

    private class Phone : Replica {
        val rows = mutableMapOf<UUID, Record>()
        val queue = mutableListOf<Record>()
        val cursors = mutableMapOf<Stream, Position>()
        val applySizes = mutableListOf<Int>()
        override val edits = emptyFlow<Unit>()
        override suspend fun boundary(stream: Stream) = cursors[stream]?.time
        override suspend fun newer(records: List<Record>) = records.any { rows[it.id] != it }
        override suspend fun pending() = queue.toList()
        override suspend fun confirm(records: List<Record>) {
            queue.removeAll(records.toSet())
        }
        override suspend fun apply(records: List<Record>, progress: Map<Stream, Position>) {
            applySizes += records.size
            for (r in records) {
                val old = rows[r.id]
                if (old == null || r.compare(old) > 0) {
                    rows[r.id] = r
                    queue.removeAll { it.id == r.id && it.compare(r) < 0 }
                }
            }
            cursors.putAll(progress)
        }
    }

    private class Server : Cloud {
        val rows = mutableMapOf<UUID, Record>()
        var reads = 0
        var writes = 0
        var next = 0
        var marker: Bulk? = null
        var failPart = -1
        var failPage = -1
        var onCommit: () -> Unit = {}
        override suspend fun bulk(book: UUID) = marker
        val active = mutableSetOf<Stream>()
        override fun watch(stream: Stream, from: Stamp?) = flow {
            active.add(stream)
            try {
                emit(rows.values.filter { it.stream == stream })
                awaitCancellation()
            } finally {
                active.remove(stream)
            }
        }
        override suspend fun page(stream: Stream, from: Stamp?, after: Position?, limit: Int): List<Record> {
            if (reads == failPage) throw Temporary()
            return rows.values.filter { it.stream == stream && (from == null || it.position.time >= from) && (after == null || it.position.time > after.time || it.position.time == after.time && it.id.toString() > after.id) }.sortedWith(compareBy({ it.position.time }, { it.id.toString() })).take(limit).also { reads += it.size }
        }
        override suspend fun publish(records: List<Record>, part: Int, total: Int): List<Record> {
            if (part == failPart) throw Temporary()
            if (total > 1 && part < next) return emptyList()
            val winners = records.mapNotNull { r -> rows[r.id]?.takeIf { it.compare(r) > 0 } }
            if (winners.isNotEmpty()) return winners
            records.forEach {
                if (rows[it.id] != it) {
                    rows[it.id] = it
                    writes++
                }
            }
            if (total > 1) {
                next++
                marker = Bulk(requireNotNull(records.first().group), next == total)
            }
            onCommit()
            return emptyList()
        }
    }

    private val a = Phone()
    private val b = Phone()
    private val server = Server()
    private fun sync(phone: Phone) = LedgerSync(phone, server, 2)

    @Test fun s01s02s03RestartAndLateAck() = runBlocking {
        val one = row(1)
        val two = row(1, 2, 2)
        a.queue.add(one)
        server.onCommit = {
            a.queue.clear()
            a.queue.add(two)
            server.onCommit = {}
        }
        sync(a).refresh(null)
        assertEquals(2, server.writes)
        assertEquals(two, server.rows[one.id])
        sync(b).refresh(UUID.randomUUID())
        assertTrue(b.rows.isEmpty())
        sync(b).refresh(book)
        assertEquals(two, b.rows[one.id])
        assertTrue(a.queue.isEmpty())
    }

    @Test fun s04s05StaleAndDeleteTies() = runBlocking {
        val deleted = row(1, 3, 2, true, "b")
        a.queue.add(deleted)
        sync(a).refresh(book)
        b.queue.add(row(1, 3, 3, false, "a"))
        sync(b).refresh(null)
        sync(b).refresh(book)
        assertEquals(deleted, b.rows[deleted.id])
        val edit = row(1, 4, 4)
        b.queue.add(edit)
        sync(b).refresh(book)
        sync(a).refresh(book)
        assertEquals(edit, a.rows[edit.id])
        assertEquals(2, server.writes)
        assertTrue(runCatching { edit.compare(edit.copy(data = edit.data + ("deleted" to true))) }.isFailure)
    }

    @Test fun s06s07InclusivePagesAndFailure() = runBlocking {
        (1..6).map { row(it, 50, 4) }.forEach { server.rows[it.id] = it }
        server.failPage = 2
        assertTrue(runCatching { sync(a).refresh(book) }.exceptionOrNull() is Temporary)
        assertTrue(a.cursors.isEmpty())
        server.failPage = -1
        sync(a).refresh(book)
        listOf(row(0, 1, 4), row(7, 2, 5)).forEach { server.rows[it.id] = it }
        sync(a).refresh(book)
        assertEquals(8, a.rows.size)
        server.reads = 0
        sync(a).refresh(book)
        assertEquals(1, server.reads)
        assertEquals(0, server.writes)
    }

    @Test fun s08s14FailureAndResume() = runBlocking {
        val group = UUID.randomUUID().toString()
        a.queue.addAll((1..401).map { row(it, group = group) })
        server.failPart = 1
        assertTrue(runCatching { sync(a).refresh(book) }.isFailure)
        assertEquals(401, a.queue.size)
        assertTrue(runCatching { sync(b).refresh(book) }.isFailure)
        assertTrue(b.rows.isEmpty())
        server.failPart = -1
        LedgerSync(a, server).refresh(book)
        LedgerSync(b, server).refresh(book)
        assertEquals(401, server.writes)
        assertEquals(401, b.rows.size)
        assertTrue(a.queue.isEmpty())
    }

    @Test fun s09s10Access() {
        assertEquals(Admission.UPDATE, admission(2, 3))
        assertEquals(Admission.ALLOW, admission(3, 3))
        assertEquals(Admission.ALLOW, admission(4, 3))
        assertEquals(Admission.FIRST_CONNECTION, admission(4, null))
        assertTrue(Action.entries.none { allowed(false, it, false, false) })
        assertTrue(!allowed(true, Action.WRITE, true, false))
        assertTrue(allowed(true, Action.RESTORE, false, true))
    }

    @Test fun sizeGuard() {
        val r = row(1)
        assertTrue(runCatching { pack(listOf(r.copy(data = r.data + ("note" to "я".repeat(530000))))) }.isFailure)
    }

    @Test fun snapshotReadsUnopenedBookInBoundedPages() = runBlocking {
        (1..6).map { row(it, 50, 4) }.forEach { server.rows[it.id] = it }
        var snapshots = 0
        sync(a).withFamilySnapshot(
            books = { listOf(book) },
            snapshot = {
                snapshots++
                assertEquals(listOf(book), it)
            },
        )
        assertEquals(1, snapshots)
        assertEquals(6, a.rows.size)
        assertEquals(listOf(2, 2, 2), a.applySizes.filter { it > 0 })
        assertTrue(a.applySizes.all { it <= 2 })
    }

    @Test fun s01CancelAndSwitch() = runBlocking {
        val session = sync(a)
        withTimeout(5000) {
            for (id in listOf(book, UUID.randomUUID())) {
                val task = launch { session.observe(id) { check(it == null) } }
                while (server.active.size < 6) yield()
                assertEquals(setOf(null, id), server.active.map { it.book }.toSet())
                task.cancelAndJoin()
                assertTrue(server.active.isEmpty())
            }
        }
    }
}

package com.expeysi.sync

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

private val origin = Stamp(0, 0)
private val catalog = Stream(Kind.BOOK)

class LedgerSync(private val local: Replica, private val cloud: Cloud, private val pageSize: Int = 200) {
    init {
        require(pageSize > 0)
    }
    private val lock = Mutex()
    private val subscription = Mutex()
    private fun streams(book: UUID?) = listOf(catalog) + if (book == null) emptyList() else Kind.entries.drop(1).map { Stream(it, book) }

    // Один согласованный снимок для всех зависимостей и границ.
    private suspend fun pull(streams: List<Stream>) {
        val book = streams.last().book
        val before = book?.let { cloud.bulk(it) }
        if (before?.done == false) {
            send()
            if (cloud.bulk(requireNotNull(book))?.done != true) throw Temporary()
            return pull(streams)
        }
        val changes = mutableListOf<Record>()
        val progress = mutableMapOf<Stream, Position>()
        for (stream in streams) {
            val start = local.boundary(stream)
            var after: Position? = null
            do {
                val page = cloud.page(stream, start, after, pageSize)
                changes.addAll(page)
                if (page.isNotEmpty()) after = page.last().position
            } while (page.size == pageSize)
            progress[stream] = after ?: Position(start ?: origin, "")
        }
        if (book != null && changes.any { it.group != null } && cloud.bulk(book) != before) throw Temporary()
        local.apply(changes, progress)
    }

    // Для снимка семьи первая загрузка неоткрытой книги идёт постранично и не копит
    // весь журнал в памяти до начала сериализации. Если книга уже читалась, остаёмся
    // на обычном pull: repair удалённых ссылок рассчитывает на применение группы целиком.
    private suspend fun pullBounded(streams: List<Stream>) {
        if (streams.any { local.boundary(it) != null }) {
            pull(streams)
            return
        }
        val book = streams.last().book
        val before = book?.let { cloud.bulk(it) }
        if (before?.done == false) {
            send()
            if (cloud.bulk(requireNotNull(book))?.done != true) throw Temporary()
            return pullBounded(streams)
        }
        var grouped = false
        for (stream in streams) {
            val start = local.boundary(stream)
            var after: Position? = null
            while (true) {
                val page = cloud.page(stream, start, after, pageSize)
                if (page.isEmpty()) {
                    if (after == null) local.apply(emptyList(), mapOf(stream to Position(start ?: origin, "")))
                    break
                }
                grouped = grouped || page.any { it.group != null }
                after = page.last().position
                local.apply(page, mapOf(stream to after))
                if (page.size < pageSize) break
            }
        }
        if (book != null && grouped && cloud.bulk(book) != before) throw Temporary()
    }

    private suspend fun send() {
        while (true) {
            val group = local.pending()
            if (group.isEmpty()) return
            val packs = pack(group)
            var conflict = false
            for ((index, pack) in packs.withIndex()) {
                val winners = cloud.publish(pack, index, packs.size)
                if (winners.isNotEmpty()) {
                    local.apply(winners, emptyMap())
                    check(packs.size == 1) { "Concurrent bulk change" }
                    conflict = true
                    break
                }
            }
            if (!conflict) local.confirm(group)
        }
    }

    suspend fun refresh(book: UUID?) = lock.withLock {
        pull(streams(book))
        send()
    }

    // Одна очередь с обычным наблюдением. Сетевые запросы завершаются до чтения снимка Room.
    suspend fun <T> withFamilySnapshot(
        books: suspend () -> List<UUID>,
        snapshot: suspend (List<UUID>) -> T,
    ): T = lock.withLock {
        pull(listOf(catalog))
        send()
        val ids = books()
        for (id in ids) {
            pullBounded(streams(id).filterNot { it == catalog })
        }
        send()
        // Если за время обхода появилась книга, вызывающий код отклонит неполный набор.
        pull(listOf(catalog))
        snapshot(ids)
    }

    // Смена книги отменяет предыдущий collect и все регистрации SDK.
    suspend fun observe(book: UUID?, status: (Throwable?) -> Unit) = subscription.withLock {
        listen(book, status)
    }

    private suspend fun listen(book: UUID?, status: (Throwable?) -> Unit) = coroutineScope {
        var pause = 1000L
        var missing = 0
        while (true) {
            try {
                refresh(book)
                status(null)
                val signals = streams(book).map { cloud.watch(it, local.boundary(it)) }
                merge(*signals.toTypedArray(), local.edits.map { emptyList<Record>() }).collect { remote ->
                    lock.withLock {
                        if (remote.isNotEmpty()) {
                            val stream = remote.first().stream
                            val last = remote.maxBy { it.position.time }.position
                            val start = local.boundary(stream)
                            if (remote.any { it.group != null } && local.newer(remote)) {
                                pull(streams(book))
                            } else if (start == null || last.time >= start) {
                                local.apply(remote, mapOf(stream to last))
                            }
                        }
                        send()
                    }
                    pause = 1000L
                    missing = 0
                    status(null)
                }
                return@coroutineScope
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                status(e)
                if (e !is Temporary && !(e is MissingReference && ++missing <= 3)) throw e
                delay(pause)
                pause = (pause * 2).coerceAtMost(60000L)
            }
        }
    }
}

// Консервативная оценка с запасом на имена полей, путь и метаданные.
private fun size(value: Any?): Long = when (value) {
    is String -> value.toByteArray().size + 1L
    is Map<*, *> -> 32L + value.entries.sumOf { size(it.key) + size(it.value) }
    is List<*> -> value.sumOf { size(it) }
    else -> 8L
}

fun pack(records: List<Record>): List<List<Record>> {
    val result = mutableListOf<MutableList<Record>>()
    var bytes = 0L
    for (record in records) {
        val n = size(record.data) + 2048
        require(n <= 1048576)
        if (result.isEmpty() || result.last().size >= 200 || bytes + n > 8000000) {
            result.add(mutableListOf())
            bytes = 0
        }
        result.last().add(record)
        bytes += n
    }
    return result
}

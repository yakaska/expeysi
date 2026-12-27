package com.expeysi.sync

import com.expeysi.core.ledger.EventType
import kotlinx.coroutines.flow.Flow
import java.util.UUID

enum class Kind(val path: String) {
    BOOK("ledgers"),
    ACCOUNT("accounts"),
    CATEGORY("categories"),
    PARTY("counterparties"),
    DEBT("debts"),
    EVENT("events"),
}

data class Stream(val kind: Kind, val book: UUID? = null) {
    init {
        require((kind == Kind.BOOK) == (book == null))
    }
    val scope get() = book?.toString() ?: "catalog"
}

data class Stamp(val seconds: Long, val nanos: Int) : Comparable<Stamp> {
    init {
        require(nanos in 0..999999999)
    }
    override fun compareTo(other: Stamp) = compareValuesBy(this, other, Stamp::seconds, Stamp::nanos)
}

data class Position(val time: Stamp, val id: String)
data class Version(val time: Long, val author: String, val mutation: String) : Comparable<Version> {
    init {
        require(author.isNotBlank() && author.all { it.code in 32..126 } && UUID.fromString(mutation).toString() == mutation)
    }
    override fun compareTo(other: Version) = compareValuesBy(this, other, Version::time, Version::author, Version::mutation)
}

typealias Fields = Map<String, Any?>

data class Record(val stream: Stream, val id: UUID, val data: Fields, val stamp: Stamp? = null) {
    val version = Version(data["updatedAt"] as Long, data["updatedBy"] as String, data["mutationId"] as String)
    val group = data["changeGroupId"] as String?
    val position get() = Position(requireNotNull(stamp), id.toString())
    init {
        require(data["schemaVersion"] == 1L && data["deleted"] is Boolean)
        if (stream.kind == Kind.EVENT) EventType.valueOf(data["type"] as String)
    }
    fun compare(other: Record): Int {
        require(stream == other.stream && id == other.id)
        val order = version.compareTo(other.version)
        check(order != 0 || data == other.data)
        return order
    }
}

interface Replica {
    val edits: Flow<Unit>
    suspend fun boundary(stream: Stream): Stamp?
    suspend fun apply(records: List<Record>, progress: Map<Stream, Position>)
    suspend fun newer(records: List<Record>): Boolean
    suspend fun pending(): List<Record>
    suspend fun confirm(records: List<Record>)
}

data class Bulk(val group: String, val done: Boolean)

interface Cloud {
    suspend fun page(stream: Stream, from: Stamp?, after: Position?, limit: Int): List<Record>
    fun watch(stream: Stream, from: Stamp?): Flow<List<Record>>
    suspend fun bulk(book: UUID): Bulk?

    // Возвращаются только победившие серверные версии при отказе пакета.
    suspend fun publish(records: List<Record>, part: Int, total: Int): List<Record>
}

class Temporary(cause: Throwable? = null) : Exception(cause)
class MissingReference : Exception()
enum class Admission { UPDATE, ALLOW, FIRST_CONNECTION }

fun admission(code: Long, minimum: Long?) = when {
    minimum == null -> Admission.FIRST_CONNECTION
    code < minimum -> Admission.UPDATE
    else -> Admission.ALLOW
}

enum class Action { READ, WRITE, ARCHIVE, DELETE, RESTORE, IMPORT, EXPORT }

fun allowed(member: Boolean, action: Action, archived: Boolean, deleted: Boolean) = member &&
    when (action) {
        Action.READ -> true
        Action.RESTORE -> archived || deleted
        Action.DELETE, Action.EXPORT -> !deleted
        else -> !deleted && !archived
    }

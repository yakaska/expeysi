package com.expeysi.app.data.ledger

import com.expeysi.core.ledger.EventType
import com.expeysi.sync.Fields
import com.expeysi.sync.Kind
import com.expeysi.sync.Record
import com.expeysi.sync.Stream
import java.util.UUID

private fun Revision.fields(): Fields = mapOf(
    "schemaVersion" to 1L,
    "createdAt" to createdAt,
    "createdBy" to createdBy,
    "updatedAt" to updatedAt,
    "updatedBy" to updatedBy,
    "deleted" to deleted,
    "mutationId" to mutationId.toString(),
    "changeGroupId" to changeGroupId?.toString(),
)

internal fun BookRow.wire() = Record(
    Stream(Kind.BOOK),
    id,
    revision.fields() + mapOf(
        "name" to name,
        "iconKey" to iconKey,
        "colorKey" to colorKey,
        "archived" to archived,
    ),
)
internal fun AccountRow.wire() = Record(
    Stream(Kind.ACCOUNT, book),
    id,
    revision.fields() + mapOf(
        "name" to name,
        "currency" to currency,
        "iconKey" to iconKey,
        "colorKey" to colorKey,
        "archived" to archived,
    ),
)
internal fun CategoryRow.wire() = Record(
    Stream(Kind.CATEGORY, book),
    id,
    revision.fields() + mapOf(
        "name" to name,
        "direction" to direction.name,
        "role" to role.name,
        "iconKey" to iconKey,
        "colorKey" to colorKey,
        "archived" to archived,
    ),
)
internal fun PartyRow.wire() = Record(
    Stream(Kind.PARTY, book),
    id,
    revision.fields() + mapOf(
        "name" to name,
        "type" to type,
        "note" to note,
        "archived" to archived,
    ),
)
internal fun DebtRow.wire() = Record(
    Stream(Kind.DEBT, book),
    id,
    revision.fields() + mapOf(
        "partyId" to partyId.toString(),
        "currency" to currency,
        "side" to side.name,
        "title" to title,
        "dueDay" to dueDay,
        "note" to note,
    ),
)
internal fun EventRow.wire(dao: LedgerDao) = Record(
    Stream(Kind.EVENT, book),
    id,
    revision.fields() + mapOf(
        "type" to type.name,
        "date" to date,
        "note" to note,
        "accountMovements" to dao.cash(book, id).map { movement(it.id, "accountId", it.accountId, it.amount, it.currency) },
        "debtMovements" to dao.claim(book, id).map { movement(it.id, "debtId", it.debtId, it.amount, it.currency) },
        "categoryAllocations" to dao.allocation(book, id).map { movement(it.id, "categoryId", it.categoryId, it.amount, it.currency) + mapOf("direction" to it.direction.name, "role" to it.role.name) },
    ),
)

private fun movement(id: UUID, key: String, ref: UUID, amount: Long, currency: String) = mapOf("id" to id.toString(), key to ref.toString(), "amountMinor" to amount, "currencyCode" to currency)

private fun Fields.uuid(key: String) = UUID.fromString(getValue(key) as String)

@Suppress("UNCHECKED_CAST")
private fun Fields.items(key: String) = if (containsKey(key)) getValue(key) as List<Fields> else emptyList()

internal fun LedgerDao.current(stream: Stream, id: UUID): Record? = when (stream.kind) {
    Kind.BOOK -> book(id)?.wire()
    Kind.ACCOUNT -> account(requireNotNull(stream.book), id)?.wire()
    Kind.CATEGORY -> category(requireNotNull(stream.book), id)?.wire()
    Kind.PARTY -> party(requireNotNull(stream.book), id)?.wire()
    Kind.DEBT -> debt(requireNotNull(stream.book), id)?.wire()
    Kind.EVENT -> event(requireNotNull(stream.book), id)?.wire(this)
}

internal fun LedgerDao.store(record: Record) {
    val id = record.id
    val f = record.data
    val book = record.stream.book ?: id
    val v = Revision(f["createdAt"] as Long, f["createdBy"] as String, record.version.time, record.version.author, f["deleted"] as Boolean, false, f.uuid("mutationId"), record.group?.let(UUID::fromString), record.stamp?.seconds, record.stamp?.nanos)
    when (record.stream.kind) {
        Kind.BOOK -> put(BookRow(id, v, f["name"] as String, f["iconKey"] as String, f["colorKey"] as String, f["archived"] as Boolean))
        Kind.ACCOUNT -> put(AccountRow(book, id, v, f["name"] as String, f["currency"] as String, f["iconKey"] as String, f["colorKey"] as String, f["archived"] as Boolean))
        Kind.CATEGORY -> put(CategoryRow(book, id, v, f["name"] as String, enumValueOf(f["direction"] as String), enumValueOf(f["role"] as String), f["iconKey"] as String, f["colorKey"] as String, f["archived"] as Boolean))
        Kind.PARTY -> put(PartyRow(book, id, v, f["name"] as String, f["type"] as String, f["note"] as String, f["archived"] as Boolean))
        Kind.DEBT -> put(DebtRow(book, id, v, f.uuid("partyId"), f["currency"] as String, enumValueOf(f["side"] as String), f["title"] as String, f["dueDay"] as Long?, f["note"] as String))
        Kind.EVENT -> {
            put(EventRow(book, id, v, EventType.valueOf(f["type"] as String), f["date"] as Long, f["note"] as String))
            clearCash(book, id)
            clearAllocation(book, id)
            clearClaim(book, id)
            insertCash(f.items("accountMovements").map { CashRow(book, it.uuid("id"), id, it.uuid("accountId"), it["amountMinor"] as Long, it["currencyCode"] as String) })
            insertClaim(f.items("debtMovements").map { ClaimRow(book, it.uuid("id"), id, it.uuid("debtId"), it["amountMinor"] as Long, it["currencyCode"] as String) })
            insertAllocation(f.items("categoryAllocations").map { AllocationRow(book, it.uuid("id"), id, it.uuid("categoryId"), it["amountMinor"] as Long, it["currencyCode"] as String, enumValueOf(it["direction"] as String), enumValueOf(it["role"] as String)) })
        }
    }
}

package com.expeysi.core.backup

import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.util.UUID

internal fun uuid(id: String): UUID = UUID.fromString(id).also { require(it.toString() == id) }

internal class Budget {
    private var bytes = 0L
    private var ids = 0

    fun consume(size: Int) {
        bytes += size
        require(bytes <= 512L * 1024 * 1024)
    }

    fun addId() {
        require(++ids <= 1_000_000)
    }
}

// Индекс живёт только до конца текущей книги. Строки журнала в памяти не накапливаются.
internal class BackupIndex(
    private val budget: Budget,
) {
    private val accounts = mutableSetOf<UUID>()
    private val categories = mutableSetOf<UUID>()
    private val parties = mutableSetOf<UUID>()
    private val debts = mutableSetOf<UUID>()
    private val events = mutableSetOf<UUID>()
    private val cash = mutableSetOf<UUID>()
    private val allocations = mutableSetOf<UUID>()
    private val claims = mutableSetOf<UUID>()

    private fun register(
        ids: MutableSet<UUID>,
        id: String,
    ) {
        budget.addId()
        require(ids.add(uuid(id))) { "Duplicate record" }
    }

    fun add(record: BackupRecord) {
        val id = record.revision.id
        when (record) {
            is Book -> {
                budget.addId()
                uuid(id)
            }
            is Account -> register(accounts, id)
            is Category -> {
                register(categories, id)
                Direction.valueOf(record.direction)
                CategoryRole.valueOf(record.role)
            }
            is Party -> register(parties, id)
            is Debt -> {
                register(debts, id)
                require(uuid(record.partyId) in parties)
                DebtSide.valueOf(record.side)
            }
            is Event -> {
                register(events, id)
                EventType.valueOf(record.type)
                for (line in record.cash) {
                    register(cash, line.id)
                    require(uuid(line.targetId) in accounts)
                }
                for (line in record.allocations) {
                    register(allocations, line.id)
                    require(uuid(line.categoryId) in categories)
                    Direction.valueOf(line.direction)
                    AllocationRole.valueOf(line.role)
                }
                for (line in record.claims) {
                    register(claims, line.id)
                    require(uuid(line.targetId) in debts)
                }
            }
        }
    }
}

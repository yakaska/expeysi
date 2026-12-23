package com.expeysi.app.data.ledger

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import java.util.UUID

data class Revision(
    val createdAt: Long,
    val createdBy: String,
    val updatedAt: Long = createdAt,
    val updatedBy: String = createdBy,
    val deleted: Boolean = false,
    val pendingSync: Boolean = true,
    val mutationId: UUID = UUID.randomUUID(),
    val changeGroupId: UUID? = null,
    val syncedSeconds: Long? = null,
    val syncedNanos: Int? = null,
)

@Entity(
    primaryKeys = ["id"],
    indices = [Index("pendingSync", "id"), Index("changeGroupId"), Index("deleted", "archived")],
)
data class BookRow(
    val id: UUID,
    @Embedded val revision: Revision,
    val name: String,
    val iconKey: String = "",
    val colorKey: String = "",
    val archived: Boolean = false,
)

@Entity(
    primaryKeys = ["book", "id"],
    foreignKeys = [ForeignKey(BookRow::class, ["id"], ["book"])],
    indices = [Index("pendingSync", "book"), Index("changeGroupId"), Index("deleted", "archived")],
)
data class AccountRow(
    val book: UUID,
    val id: UUID,
    @Embedded val revision: Revision,
    val name: String,
    val currency: String,
    val iconKey: String = "",
    val colorKey: String = "",
    val archived: Boolean = false,
)

@Entity(
    primaryKeys = ["book", "id"],
    foreignKeys = [ForeignKey(BookRow::class, ["id"], ["book"])],
    indices = [Index("pendingSync", "book"), Index("changeGroupId"), Index("deleted", "archived")],
)
data class CategoryRow(
    val book: UUID,
    val id: UUID,
    @Embedded val revision: Revision,
    val name: String,
    val direction: Direction,
    val role: CategoryRole = CategoryRole.NONE,
    val iconKey: String = "",
    val colorKey: String = "",
    val archived: Boolean = false,
)

@Entity(
    primaryKeys = ["book", "id"],
    foreignKeys = [ForeignKey(BookRow::class, ["id"], ["book"])],
    indices = [Index("pendingSync", "book"), Index("changeGroupId"), Index("deleted", "archived")],
)
data class PartyRow(
    val book: UUID,
    val id: UUID,
    @Embedded val revision: Revision,
    val name: String,
    val type: String,
    val note: String = "",
    val archived: Boolean = false,
)

@Entity(
    primaryKeys = ["book", "id"],
    foreignKeys = [ForeignKey(BookRow::class, ["id"], ["book"]), ForeignKey(PartyRow::class, ["book", "id"], ["book", "partyId"])],
    indices = [Index("pendingSync", "book"), Index("changeGroupId"), Index("book", "partyId", "currency")],
)
data class DebtRow(
    val book: UUID,
    val id: UUID,
    @Embedded val revision: Revision,
    val partyId: UUID,
    val currency: String,
    val side: DebtSide,
    val title: String,
    val dueDay: Long?,
    val note: String,
)

@Entity(
    primaryKeys = ["book", "id"],
    foreignKeys = [ForeignKey(BookRow::class, ["id"], ["book"])],
    indices = [Index("pendingSync", "book"), Index("changeGroupId"), Index("book", "deleted", "date", "id")],
)
data class EventRow(
    val book: UUID,
    val id: UUID,
    @Embedded val revision: Revision,
    val type: EventType,
    val date: Long,
    val note: String,
)

@Entity(
    primaryKeys = ["book", "id"],
    foreignKeys = [ForeignKey(EventRow::class, ["book", "id"], ["book", "eventId"]), ForeignKey(AccountRow::class, ["book", "id"], ["book", "accountId"])],
    indices = [Index("book", "eventId"), Index("book", "accountId", "eventId")],
)
data class CashRow(
    val book: UUID,
    val id: UUID,
    val eventId: UUID,
    val accountId: UUID,
    val amount: Long,
    val currency: String,
)

@Entity(
    primaryKeys = ["book", "id"],
    foreignKeys = [ForeignKey(EventRow::class, ["book", "id"], ["book", "eventId"]), ForeignKey(DebtRow::class, ["book", "id"], ["book", "debtId"])],
    indices = [Index("book", "eventId"), Index("book", "debtId", "eventId")],
)
data class ClaimRow(
    val book: UUID,
    val id: UUID,
    val eventId: UUID,
    val debtId: UUID,
    val amount: Long,
    val currency: String,
)

@Entity(
    primaryKeys = ["book", "id"],
    foreignKeys = [ForeignKey(EventRow::class, ["book", "id"], ["book", "eventId"]), ForeignKey(CategoryRow::class, ["book", "id"], ["book", "categoryId"])],
    indices = [Index("book", "eventId"), Index("book", "categoryId", "eventId")],
)
data class AllocationRow(
    val book: UUID,
    val id: UUID,
    val eventId: UUID,
    val categoryId: UUID,
    val amount: Long,
    val currency: String,
    val direction: Direction,
    val role: AllocationRole,
)

@Entity(primaryKeys = ["scope", "collection"])
data class CursorRow(
    val scope: String,
    val collection: String,
    val seconds: Long,
    val nanos: Int,
    val lastId: String,
    val complete: Boolean,
)

data class AmountTotal(val currency: String, val total: Long)

data class CategoryTotal(val categoryId: UUID, val direction: Direction, val currency: String, val total: Long)

/** Счёт с вычисляемым остатком и признаком использования в неудалённых событиях. */
data class AccountWithBalance(
    @Embedded val account: AccountRow,
    val balance: Long,
    val used: Boolean,
)

/** Категория с признаком использования в распределениях неудалённых событий. */
data class CategoryWithUsage(
    @Embedded val category: CategoryRow,
    val used: Boolean,
)

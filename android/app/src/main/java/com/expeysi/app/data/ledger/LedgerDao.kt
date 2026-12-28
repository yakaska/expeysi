package com.expeysi.app.data.ledger

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Dao
internal interface LedgerDao {
    @Query("SELECT * FROM EventRow WHERE book=:book AND deleted=0 AND type IN ('INCOME','EXPENSE','TRANSFER') ORDER BY date DESC,id DESC LIMIT :limit")
    fun observeOperations(book: UUID, limit: Int): Flow<List<EventRow>>

    @Query("SELECT * FROM EventRow WHERE book=:book AND deleted=0 AND type LIKE 'DEBT_%' ORDER BY date DESC,id DESC")
    fun observeDebtEvents(book: UUID): Flow<List<EventRow>>

    @Query(
        "SELECT m.accountId, m.currency, SUM(m.amount) AS net FROM CashRow m " +
            "WHERE m.book=:book AND (:currency IS NULL OR m.currency=:currency) " +
            "AND (:accountFilter=0 OR m.accountId IN (:accounts)) AND m.eventId IN (SELECT e.id " +
            JOURNAL_FILTER + ") GROUP BY m.accountId,m.currency ORDER BY net DESC,m.accountId",
    )
    fun accountActivity(
        book: UUID,
        start: Long,
        end: Long,
        accounts: List<UUID>,
        accountFilter: Int,
        categories: List<UUID>,
        categoryFilter: Int,
        transfers: Boolean,
        direction: Direction?,
        currency: String?,
    ): List<AccountActivity>

    @Query("SELECT e.* " + JOURNAL_FILTER + " AND (:before IS NULL OR e.date < :before OR (e.date=:before AND e.id<:last)) ORDER BY e.date DESC,e.id DESC LIMIT :limit")
    fun history(
        book: UUID,
        start: Long,
        end: Long,
        accounts: List<UUID>,
        accountFilter: Int,
        categories: List<UUID>,
        categoryFilter: Int,
        transfers: Boolean,
        direction: Direction?,
        before: Long?,
        last: UUID?,
        limit: Int,
        currency: String? = null,
    ): List<EventRow>

    @Query("SELECT COUNT(*) " + JOURNAL_FILTER)
    fun journalCount(
        book: UUID,
        start: Long,
        end: Long,
        accounts: List<UUID>,
        accountFilter: Int,
        categories: List<UUID>,
        categoryFilter: Int,
        transfers: Boolean,
        direction: Direction?,
        currency: String? = null,
    ): Int

    @Query("SELECT a.categoryId,a.currency,a.direction,SUM(a.amount) AS total FROM AllocationRow a JOIN EventRow e ON e.book=a.book AND e.id=a.eventId " + REPORT_FILTER + " AND (:currency IS NULL OR a.currency=:currency) AND (:categoryFilter=0 OR a.categoryId IN (:categories)) AND (:direction IS NULL OR a.direction=:direction) AND " + SIDE + " GROUP BY a.categoryId,a.currency,a.direction ORDER BY total DESC")
    fun reportTotals(
        book: UUID,
        start: Long,
        end: Long,
        accounts: List<UUID>,
        accountFilter: Int,
        categories: List<UUID>,
        categoryFilter: Int,
        transfers: Boolean,
        direction: Direction?,
        currency: String? = null,
    ): List<CategoryTotal>

    @Query("SELECT m.currency, m.amount<0 AS outgoing, SUM(m.amount) AS total FROM CashRow m JOIN EventRow e ON e.book=m.book AND e.id=m.eventId WHERE e.book=:book AND e.date>=:start AND e.date<:end AND e.deleted=0 AND e.type='TRANSFER' AND (:accountFilter=0 OR m.accountId IN (:accounts)) AND (:currency IS NULL OR m.currency=:currency) GROUP BY m.currency,m.amount<0")
    fun transferTotals(
        book: UUID,
        start: Long,
        end: Long,
        accounts: List<UUID>,
        accountFilter: Int,
        currency: String? = null,
    ): List<TransferTotal>

    @Query(
        "SELECT a.categoryId,a.currency,a.direction,COUNT(DISTINCT e.id) AS operations " +
            "FROM AllocationRow a JOIN EventRow e ON e.book=a.book AND e.id=a.eventId " +
            REPORT_FILTER +
            " AND (:currency IS NULL OR a.currency=:currency)" +
            " AND (:categoryFilter=0 OR a.categoryId IN (:categories))" +
            " AND (:direction IS NULL OR a.direction=:direction) AND " +
            SIDE +
            " GROUP BY a.categoryId,a.currency,a.direction",
    )
    fun categoryCounts(
        book: UUID,
        start: Long,
        end: Long,
        accounts: List<UUID>,
        accountFilter: Int,
        categories: List<UUID>,
        categoryFilter: Int,
        transfers: Boolean,
        direction: Direction?,
        currency: String? = null,
    ): List<CategoryCount>

    @Query(
        """
        SELECT currency FROM AccountRow WHERE book=:book AND deleted=0
        UNION SELECT a.currency FROM AllocationRow a JOIN EventRow e ON e.book=a.book AND e.id=a.eventId
        WHERE e.book=:book AND e.deleted=0 ORDER BY currency
    """,
    )
    fun observeCurrencies(book: UUID): Flow<List<String>>

    @Query("SELECT * FROM CashRow WHERE book=:book AND eventId IN (:ids) ORDER BY rowid")
    fun pageCash(book: UUID, ids: List<UUID>): List<CashRow>

    @Query("SELECT * FROM AllocationRow WHERE book=:book AND eventId IN (:ids) ORDER BY rowid")
    fun pageParts(book: UUID, ids: List<UUID>): List<AllocationRow>

    @Query("SELECT * FROM ClaimRow WHERE book=:book AND eventId IN (:ids) ORDER BY rowid")
    fun pageClaims(book: UUID, ids: List<UUID>): List<ClaimRow>

    @Insert
    fun create(row: BookRow)

    @Upsert
    fun put(row: BookRow)

    @Query("SELECT * FROM BookRow WHERE id = :id")
    fun book(id: UUID): BookRow?

    @Query("SELECT * FROM BookRow WHERE pendingSync = 1 LIMIT :limit")
    fun pendingBook(limit: Int): List<BookRow>

    @Query("UPDATE BookRow SET pendingSync = 0, syncedSeconds = :seconds, syncedNanos = :nanos WHERE id = :id AND mutationId = :mutation")
    fun acknowledgeBook(id: UUID, mutation: UUID, seconds: Long, nanos: Int): Int

    @Upsert
    fun put(row: AccountRow)

    @Query("SELECT * FROM AccountRow WHERE book = :book AND id = :id")
    fun account(book: UUID, id: UUID): AccountRow?

    @Query("SELECT * FROM AccountRow WHERE pendingSync = 1 AND book = :book LIMIT :limit")
    fun pendingAccount(book: UUID, limit: Int): List<AccountRow>

    @Query("UPDATE AccountRow SET pendingSync = 0, syncedSeconds = :seconds, syncedNanos = :nanos WHERE book = :book AND id = :id AND mutationId = :mutation")
    fun acknowledgeAccount(book: UUID, id: UUID, mutation: UUID, seconds: Long, nanos: Int): Int

    @Upsert
    fun put(row: CategoryRow)

    @Query("SELECT * FROM CategoryRow WHERE book = :book AND id = :id")
    fun category(book: UUID, id: UUID): CategoryRow?

    @Query("SELECT * FROM CategoryRow WHERE pendingSync = 1 AND book = :book LIMIT :limit")
    fun pendingCategory(book: UUID, limit: Int): List<CategoryRow>

    @Query("UPDATE CategoryRow SET pendingSync = 0, syncedSeconds = :seconds, syncedNanos = :nanos WHERE book = :book AND id = :id AND mutationId = :mutation")
    fun acknowledgeCategory(book: UUID, id: UUID, mutation: UUID, seconds: Long, nanos: Int): Int

    @Upsert
    fun put(row: PartyRow)

    @Query("SELECT * FROM PartyRow WHERE book = :book AND id = :id")
    fun party(book: UUID, id: UUID): PartyRow?

    @Query("SELECT * FROM PartyRow WHERE pendingSync = 1 AND book = :book LIMIT :limit")
    fun pendingParty(book: UUID, limit: Int): List<PartyRow>

    @Query("UPDATE PartyRow SET pendingSync = 0, syncedSeconds = :seconds, syncedNanos = :nanos WHERE book = :book AND id = :id AND mutationId = :mutation")
    fun acknowledgeParty(book: UUID, id: UUID, mutation: UUID, seconds: Long, nanos: Int): Int

    @Upsert
    fun put(row: DebtRow)

    @Query("SELECT * FROM DebtRow WHERE book = :book AND id = :id")
    fun debt(book: UUID, id: UUID): DebtRow?

    @Query("SELECT * FROM DebtRow WHERE pendingSync = 1 AND book = :book LIMIT :limit")
    fun pendingDebt(book: UUID, limit: Int): List<DebtRow>

    @Query("UPDATE DebtRow SET pendingSync = 0, syncedSeconds = :seconds, syncedNanos = :nanos WHERE book = :book AND id = :id AND mutationId = :mutation")
    fun acknowledgeDebt(book: UUID, id: UUID, mutation: UUID, seconds: Long, nanos: Int): Int

    @Upsert
    fun put(row: EventRow)

    @Query("SELECT * FROM EventRow WHERE book = :book AND id = :id")
    fun event(book: UUID, id: UUID): EventRow?

    @Query("SELECT * FROM EventRow WHERE book=:book AND deleted=0 ORDER BY date DESC, id")
    fun observeEvents(book: UUID): Flow<List<EventRow>>

    @Query("SELECT * FROM EventRow WHERE pendingSync = 1 AND book = :book LIMIT :limit")
    fun pendingEvent(book: UUID, limit: Int): List<EventRow>

    @Query("UPDATE EventRow SET pendingSync = 0, syncedSeconds = :seconds, syncedNanos = :nanos WHERE book = :book AND id = :id AND mutationId = :mutation")
    fun acknowledgeEvent(book: UUID, id: UUID, mutation: UUID, seconds: Long, nanos: Int): Int

    @Insert
    fun insertCash(rows: List<CashRow>)

    @Query("SELECT * FROM CashRow WHERE book = :book AND eventId = :id ORDER BY rowid")
    fun cash(book: UUID, id: UUID): List<CashRow>

    @Query("DELETE FROM CashRow WHERE book = :book AND eventId = :id")
    fun clearCash(book: UUID, id: UUID)

    @Query("SELECT EXISTS(SELECT 1 FROM CashRow m JOIN EventRow e ON e.book=m.book AND e.id=m.eventId WHERE m.book=:book AND m.accountId=:id AND e.deleted=0)")
    fun usesAccount(book: UUID, id: UUID): Boolean

    @Insert
    fun insertClaim(rows: List<ClaimRow>)

    @Query("SELECT * FROM ClaimRow WHERE book = :book AND eventId = :id ORDER BY rowid")
    fun claim(book: UUID, id: UUID): List<ClaimRow>

    @Query("DELETE FROM ClaimRow WHERE book = :book AND eventId = :id")
    fun clearClaim(book: UUID, id: UUID)

    @Query("SELECT EXISTS(SELECT 1 FROM ClaimRow m JOIN EventRow e ON e.book=m.book AND e.id=m.eventId WHERE m.book=:book AND m.debtId=:id AND e.deleted=0)")
    fun usesDebt(book: UUID, id: UUID): Boolean

    @Insert
    fun insertAllocation(rows: List<AllocationRow>)

    @Query("SELECT * FROM AllocationRow WHERE book = :book AND eventId = :id ORDER BY rowid")
    fun allocation(book: UUID, id: UUID): List<AllocationRow>

    @Query("DELETE FROM AllocationRow WHERE book = :book AND eventId = :id")
    fun clearAllocation(book: UUID, id: UUID)

    @Query("SELECT EXISTS(SELECT 1 FROM AllocationRow m JOIN EventRow e ON e.book=m.book AND e.id=m.eventId WHERE m.book=:book AND m.categoryId=:id AND e.deleted=0)")
    fun usesCategory(book: UUID, id: UUID): Boolean

    @Query("SELECT m.eventId FROM ClaimRow m JOIN EventRow e ON e.book=m.book AND e.id=m.eventId WHERE m.book=:book AND m.debtId=:id AND e.deleted=0")
    fun claimEvents(book: UUID, id: UUID): List<UUID>

    @Upsert
    fun put(row: CursorRow)

    @Query("SELECT * FROM CursorRow WHERE scope=:scope AND collection=:collection")
    fun cursor(scope: String, collection: String): CursorRow?

    @Query("SELECT * FROM BookRow WHERE deleted=:deleted AND archived=:archived")
    fun books(deleted: Boolean = false, archived: Boolean = false): List<BookRow>

    @Query("SELECT * FROM BookRow ORDER BY name COLLATE NOCASE, id")
    fun observeBooks(): Flow<List<BookRow>>

    @Query("SELECT * FROM CursorRow WHERE scope=:scope")
    fun cursors(scope: String): List<CursorRow>

    @Query(
        """
        SELECT a.*,
            COALESCE((
                SELECT SUM(m.amount) FROM CashRow m
                JOIN EventRow e ON e.book = m.book AND e.id = m.eventId
                WHERE m.book = a.book AND m.accountId = a.id AND e.deleted = 0
            ), 0) AS balance,
            EXISTS(
                SELECT 1 FROM CashRow m
                JOIN EventRow e ON e.book = m.book AND e.id = m.eventId
                WHERE m.book = a.book AND m.accountId = a.id AND e.deleted = 0
            ) AS used
        FROM AccountRow a
        WHERE a.book = :book AND a.deleted = 0
        ORDER BY a.name COLLATE NOCASE, a.id
        """,
    )
    fun observeAccounts(book: UUID): Flow<List<AccountWithBalance>>

    @Query(
        """
        SELECT c.*,
            EXISTS(
                SELECT 1 FROM AllocationRow a
                JOIN EventRow e ON e.book = a.book AND e.id = a.eventId
                WHERE a.book = c.book AND a.categoryId = c.id AND e.deleted = 0
            ) AS used
        FROM CategoryRow c
        WHERE c.book = :book AND c.deleted = 0
        ORDER BY c.direction, c.name COLLATE NOCASE, c.id
        """,
    )
    fun observeCategories(book: UUID): Flow<List<CategoryWithUsage>>

    @Query("SELECT * FROM AccountRow WHERE book = :book AND deleted = 0 AND archived = 0 ORDER BY name COLLATE NOCASE, id")
    fun selectableAccounts(book: UUID): List<AccountRow>

    @Query("SELECT * FROM CategoryRow WHERE book = :book AND deleted = 0 AND archived = 0 ORDER BY direction, name COLLATE NOCASE, id")
    fun selectableCategories(book: UUID): List<CategoryRow>

    @Query("SELECT * FROM PartyRow WHERE book = :book AND deleted = 0 ORDER BY name COLLATE NOCASE, id")
    fun observeParties(book: UUID): Flow<List<PartyRow>>

    @Query("SELECT * FROM DebtRow WHERE book = :book AND deleted = 0 ORDER BY id")
    fun observeDebts(book: UUID): Flow<List<DebtRow>>

    @Query("SELECT * FROM AccountRow WHERE book=:book AND deleted=0")
    fun accounts(book: UUID): List<AccountRow>

    @Query("SELECT * FROM CategoryRow WHERE book=:book AND deleted=0")
    fun categories(book: UUID): List<CategoryRow>

    @Query("SELECT * FROM PartyRow WHERE book=:book AND deleted=0")
    fun parties(book: UUID): List<PartyRow>

    @Query("SELECT * FROM DebtRow WHERE book=:book AND partyId=:party AND deleted=0")
    fun debts(book: UUID, party: UUID): List<DebtRow>

    @Query("SELECT * FROM DebtRow WHERE book=:book AND deleted=0")
    fun debtRows(book: UUID): List<DebtRow>

    @Query(
        """
        SELECT EXISTS(
            SELECT 1 FROM ClaimRow c
            JOIN EventRow e ON e.book = c.book AND e.id = c.eventId
            JOIN DebtRow d ON d.book = c.book AND d.id = c.debtId
            WHERE d.book = :book AND d.partyId = :party AND e.deleted = 0
        )
        """,
    )
    fun partyHasEvents(book: UUID, party: UUID): Boolean

    @Query("SELECT * FROM EventRow WHERE book=:book AND deleted=0 ORDER BY date DESC, id DESC LIMIT :limit")
    fun firstPage(book: UUID, limit: Int): List<EventRow>

    @Query("SELECT * FROM EventRow WHERE book=:book AND deleted=0 AND date<=:date AND (date<:date OR id<:id) ORDER BY date DESC, id DESC LIMIT :limit")
    fun nextPage(book: UUID, date: Long, id: UUID, limit: Int): List<EventRow>

    @Query("SELECT e.id FROM EventRow e JOIN CashRow c ON c.book=e.book AND c.eventId=e.id WHERE e.book=:book AND c.accountId=:account AND e.deleted=0 AND e.type=:type LIMIT 1")
    fun opening(book: UUID, account: UUID, type: EventType = EventType.OPENING_BALANCE): UUID?

    @Query("SELECT m.currency, SUM(m.amount) AS total FROM CashRow m JOIN EventRow e ON e.book=m.book AND e.id=m.eventId WHERE m.book=:book AND e.deleted=0 GROUP BY m.currency")
    fun totals(book: UUID): List<AmountTotal>

    @Query("SELECT COALESCE(SUM(m.amount),0) FROM CashRow m JOIN EventRow e ON e.book=m.book AND e.id=m.eventId WHERE m.book=:book AND m.accountId=:id AND e.deleted=0")
    fun balance(book: UUID, id: UUID): Long

    @Query("SELECT COALESCE(SUM(m.amount),0) FROM ClaimRow m JOIN EventRow e ON e.book=m.book AND e.id=m.eventId WHERE m.book=:book AND m.debtId=:id AND e.deleted=0")
    fun outstanding(book: UUID, id: UUID): Long

    @Query("SELECT a.categoryId, a.direction, a.currency, SUM(a.amount) AS total FROM AllocationRow a JOIN EventRow e ON e.book=a.book AND e.id=a.eventId WHERE a.book=:book AND e.deleted=0 AND e.date>=:start AND e.date<:end GROUP BY a.categoryId, a.direction, a.currency")
    fun allocations(book: UUID, start: Long, end: Long): List<CategoryTotal>

    @Query("SELECT * FROM BookRow WHERE pendingSync=1 ORDER BY id LIMIT 1")
    fun firstBook(): BookRow?

    @Query("SELECT * FROM BookRow WHERE changeGroupId=:group AND pendingSync=1 ORDER BY id")
    fun groupBook(group: UUID): List<BookRow>

    @Query("UPDATE BookRow SET pendingSync=0 WHERE id=:id AND mutationId=:mutation AND pendingSync=1")
    fun sentBook(id: UUID, mutation: UUID): Int

    @Query("SELECT * FROM AccountRow WHERE pendingSync=1 AND book IN (SELECT id FROM BookRow WHERE deleted=0 AND archived=0) ORDER BY book, id LIMIT 1")
    fun firstAccount(): AccountRow?

    @Query("SELECT * FROM AccountRow WHERE changeGroupId=:group AND pendingSync=1 ORDER BY id")
    fun groupAccount(group: UUID): List<AccountRow>

    @Query("UPDATE AccountRow SET pendingSync=0 WHERE book=:book AND id=:id AND mutationId=:mutation AND pendingSync=1")
    fun sentAccount(book: UUID, id: UUID, mutation: UUID): Int

    @Query("SELECT * FROM CategoryRow WHERE pendingSync=1 AND book IN (SELECT id FROM BookRow WHERE deleted=0 AND archived=0) ORDER BY book, id LIMIT 1")
    fun firstCategory(): CategoryRow?

    @Query("SELECT * FROM CategoryRow WHERE changeGroupId=:group AND pendingSync=1 ORDER BY id")
    fun groupCategory(group: UUID): List<CategoryRow>

    @Query("UPDATE CategoryRow SET pendingSync=0 WHERE book=:book AND id=:id AND mutationId=:mutation AND pendingSync=1")
    fun sentCategory(book: UUID, id: UUID, mutation: UUID): Int

    @Query("SELECT * FROM PartyRow WHERE pendingSync=1 AND book IN (SELECT id FROM BookRow WHERE deleted=0 AND archived=0) ORDER BY book, id LIMIT 1")
    fun firstParty(): PartyRow?

    @Query("SELECT * FROM PartyRow WHERE changeGroupId=:group AND pendingSync=1 ORDER BY id")
    fun groupParty(group: UUID): List<PartyRow>

    @Query("UPDATE PartyRow SET pendingSync=0 WHERE book=:book AND id=:id AND mutationId=:mutation AND pendingSync=1")
    fun sentParty(book: UUID, id: UUID, mutation: UUID): Int

    @Query("SELECT * FROM DebtRow WHERE pendingSync=1 AND book IN (SELECT id FROM BookRow WHERE deleted=0 AND archived=0) ORDER BY book, id LIMIT 1")
    fun firstDebt(): DebtRow?

    @Query("SELECT * FROM DebtRow WHERE changeGroupId=:group AND pendingSync=1 ORDER BY id")
    fun groupDebt(group: UUID): List<DebtRow>

    @Query("UPDATE DebtRow SET pendingSync=0 WHERE book=:book AND id=:id AND mutationId=:mutation AND pendingSync=1")
    fun sentDebt(book: UUID, id: UUID, mutation: UUID): Int

    @Query("SELECT * FROM EventRow WHERE pendingSync=1 AND book IN (SELECT id FROM BookRow WHERE deleted=0 AND archived=0) ORDER BY book, id LIMIT 1")
    fun firstEvent(): EventRow?

    @Query("SELECT * FROM EventRow WHERE changeGroupId=:group AND pendingSync=1 ORDER BY id")
    fun groupEvent(group: UUID): List<EventRow>

    @Query("UPDATE EventRow SET pendingSync=0 WHERE book=:book AND id=:id AND mutationId=:mutation AND pendingSync=1")
    fun sentEvent(book: UUID, id: UUID, mutation: UUID): Int

    @Query("SELECT DISTINCT e.* FROM EventRow e JOIN ClaimRow m ON e.book=m.book AND e.id=m.eventId WHERE e.book=:book AND m.debtId=:id AND e.deleted=1 AND e.changeGroupId=:group")
    fun cancelled(book: UUID, id: UUID, group: UUID): List<EventRow>
}

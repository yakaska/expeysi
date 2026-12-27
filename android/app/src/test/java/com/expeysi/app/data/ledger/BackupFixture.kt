package com.expeysi.app.data.ledger

import android.app.Application
import androidx.room.Room
import com.expeysi.core.backup.Account
import com.expeysi.core.backup.BackupCodec
import com.expeysi.core.backup.BackupLedger
import com.expeysi.core.backup.BackupManifest
import com.expeysi.core.backup.BackupRecord
import com.expeysi.core.backup.Book
import com.expeysi.core.backup.Category
import com.expeysi.core.backup.Debt
import com.expeysi.core.backup.Event
import com.expeysi.core.backup.Party
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.LedgerSync
import java.time.LocalDate
import java.util.UUID

/**
 * Синтетическая семья для проверок резервных копий. Ничего не читает из рабочего
 * каталога: только in-memory Room и сервер в памяти.
 */
internal class SyntheticBackupFamily(
    private val app: Application,
    val user: String = "user-a",
) : AutoCloseable {
    val cloud = MemoryCloud()
    val db: LedgerDatabase = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    val dao get() = db.dao()

    private var now = 1_790_000_000_000L

    fun tick(): Long {
        now += 1_000
        return now
    }

    val activeBook: UUID = UUID.randomUUID()
    val archivedBook: UUID = UUID.randomUUID()
    val trashedBook: UUID = UUID.randomUUID()

    lateinit var cash: UUID
    lateinit var card: UUID
    lateinit var usd: UUID
    lateinit var food: UUID
    lateinit var transport: UUID
    lateinit var salary: UUID
    lateinit var archivedAccount: UUID
    lateinit var archivedCategory: UUID
    lateinit var deletedAccount: UUID
    lateinit var deletedCategory: UUID
    lateinit var deletedParty: UUID
    lateinit var deletedEvent: UUID
    lateinit var ivan: UUID
    lateinit var ivanSecond: UUID
    lateinit var petr: UUID
    lateinit var oleg: UUID
    lateinit var debtIvan: UUID
    lateinit var debtPetr: UUID
    lateinit var debtOleg: UUID
    lateinit var transferEvent: UUID
    lateinit var futureEvent: UUID

    private fun money(text: String, currency: String) = LedgerMoney.parse(text, currency)

    suspend fun build() {
        val templates = seedTemplates(app)
        val a = LedgerStore(db, activeBook)
        check(a.create("Семейные финансы", user, tick(), templates, "RUB", listOf("Наличные", "Карта")))
        cash = dao.accounts(activeBook).single { it.name == "Наличные" }.id
        card = dao.accounts(activeBook).single { it.name == "Карта" }.id
        usd = UUID.randomUUID()
        check(a.createAccount(usd, "USD", "USD", "savings", "green", user, tick()))
        val categories = dao.categories(activeBook)
        val expenses = categories.filter { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        food = expenses[0].id
        transport = expenses[1].id
        salary = categories.first { it.role == CategoryRole.NONE && it.direction == Direction.INCOME }.id

        a.saveIncome(
            null,
            cash,
            money("20000", "RUB"),
            salary,
            LocalDate.of(2026, 12, 1),
            "salary",
            user,
            tick(),
        )
        a.saveExpense(
            null,
            card,
            money("1500", "RUB"),
            listOf(AllocationPart(food, money("1000", "RUB")), AllocationPart(transport, money("500", "RUB"))),
            LocalDate.of(2026, 12, 5),
            "split",
            user,
            tick(),
        )
        transferEvent = a.saveTransfer(
            null, cash, usd, Exchange(money("9000", "RUB"), money("100", "USD")),
            money("100", "RUB"), money("2", "USD"), LocalDate.of(2026, 12, 10), "exchange with fees", user, tick(),
        )
        futureEvent = a.saveExpense(
            null,
            card,
            money("500", "RUB"),
            listOf(AllocationPart(food, money("500", "RUB"))),
            LocalDate.of(2027, 1, 15),
            "future expense",
            user,
            tick(),
        )

        archivedAccount = UUID.randomUUID()
        check(
            a.createAccount(
                archivedAccount,
                "Старая карта",
                "RUB",
                "wallet",
                "orange",
                user,
                tick(),
                money("3000", "RUB").amountMinor,
            ),
        )
        archivedCategory = UUID.randomUUID()
        check(a.createCategory(archivedCategory, "Старая категория", Direction.EXPENSE, "star", "pink", user, tick()))
        a.saveExpense(
            null,
            archivedAccount,
            money("300", "RUB"),
            listOf(AllocationPart(archivedCategory, money("300", "RUB"))),
            LocalDate.of(2026, 11, 2),
            "old category",
            user,
            tick(),
        )
        a.archiveAccount(archivedAccount, user, tick())
        a.archiveCategory(archivedCategory, user, tick())

        deletedAccount = UUID.randomUUID()
        check(a.createAccount(deletedAccount, "Удалённый счёт", "RUB", "wallet", "orange", user, tick()))
        a.deleteAccount(deletedAccount, user, tick())
        deletedCategory = UUID.randomUUID()
        check(a.createCategory(deletedCategory, "Удалённая категория", Direction.EXPENSE, "star", "pink", user, tick()))
        a.deleteCategory(deletedCategory, user, tick())
        deletedParty = UUID.randomUUID()
        a.createParty(deletedParty, "Удалённый контрагент", "person", "", user, tick())
        a.deleteParty(deletedParty, user, tick())
        deletedEvent = a.saveExpense(
            null,
            cash,
            money("100", "RUB"),
            listOf(AllocationPart(food, money("100", "RUB"))),
            LocalDate.of(2026, 11, 3),
            "deleted operation",
            user,
            tick(),
        )
        a.deleteOperation(deletedEvent, user, tick())

        ivan = UUID.randomUUID()
        a.createParty(ivan, "Иван", "person", "first", user, tick())
        ivanSecond = UUID.randomUUID()
        a.createParty(ivanSecond, "Иван", "person", "second", user, tick())
        petr = UUID.randomUUID()
        a.createParty(petr, "Пётр", "person", "", user, tick())
        oleg = UUID.randomUUID()
        a.createParty(oleg, "Олег", "person", "", user, tick())

        debtIvan = a.createDebt(
            ivan, null, "RUB", DebtSide.RECEIVABLE, "Долг Ивана", LocalDate.of(2027, 1, 10), "receivable",
            money("10000", "RUB"), card, money("10000", "RUB"), LocalDate.of(2026, 12, 11), user, tick(),
        ).debtId
        a.saveRepayment(
            null, cash, money("6000", "RUB"), listOf(DebtShare(debtIvan, money("6000", "RUB"))), null,
            LocalDate.of(2026, 12, 12), "repayment", user, tick(),
        )
        debtPetr = a.createDebt(
            petr, null, "USD", DebtSide.PAYABLE, "Долг Петру", null, "payable",
            money("100", "USD"), null, null, LocalDate.of(2026, 12, 13), user, tick(),
        ).debtId
        a.saveOffset(
            null, debtIvan, money("4000", "RUB"), debtPetr, money("50", "USD"),
            LocalDate.of(2026, 12, 14), "offset", user, tick(),
        )
        debtOleg = a.createDebt(
            oleg, null, "RUB", DebtSide.RECEIVABLE, "Долг Олега", null, "",
            money("5000", "RUB"), null, null, LocalDate.of(2026, 12, 15), user, tick(),
        ).debtId
        a.saveWriteOff(
            null,
            debtOleg,
            money("5000", "RUB"),
            null,
            LocalDate.of(2026, 12, 16),
            "write off",
            user,
            tick(),
        )
        a.archiveParty(oleg, user, tick())
        a.saveRepayment(
            null, usd, money("20", "USD"), listOf(DebtShare(debtPetr, money("20", "USD"))), null,
            LocalDate.of(2027, 1, 20), "future repayment", user, tick(),
        )

        val b = LedgerStore(db, archivedBook)
        check(b.create("Архивная книга", user, tick(), templates, "RUB", listOf("Наличные", "Карта")))
        val bCash = dao.accounts(archivedBook).single { it.name == "Наличные" }.id
        val bSalary = dao.categories(archivedBook).first { it.role == CategoryRole.NONE && it.direction == Direction.INCOME }.id
        b.saveIncome(
            null,
            bCash,
            money("1000", "RUB"),
            bSalary,
            LocalDate.of(2026, 10, 1),
            "archive income",
            user,
            tick(),
        )

        val c = LedgerStore(db, trashedBook)
        check(c.create("Корзина", user, tick(), templates, "RUB", listOf("Наличные", "Карта")))
        val cCash = dao.accounts(trashedBook).single { it.name == "Наличные" }.id
        val cSalary = dao.categories(trashedBook).first { it.role == CategoryRole.NONE && it.direction == Direction.INCOME }.id
        c.saveIncome(
            null,
            cCash,
            money("100", "RUB"),
            cSalary,
            LocalDate.of(2026, 10, 2),
            "trash income",
            user,
            tick(),
        )

        sync()
        LedgerStore(db, archivedBook).archiveBook(user, tick())
        sync()
        LedgerStore(db, trashedBook).trashBook(user, tick())
        sync()
    }

    suspend fun sync() {
        LedgerSync(RoomReplica(db, user), cloud).refresh(null)
    }

    override fun close() {
        db.close()
    }
}

internal data class DecodedBackup(
    val manifest: BackupManifest,
    val records: Map<String, List<BackupRecord>>,
)

internal fun decodeBackup(bytes: ByteArray): DecodedBackup {
    val records = linkedMapOf<String, MutableList<BackupRecord>>()
    val manifest = BackupCodec.read(bytes.inputStream()) { source, record ->
        records.getOrPut(source) { mutableListOf() }.add(record)
    }
    return DecodedBackup(manifest, records)
}

internal fun DecodedBackup.titles(): Map<String, String> = records.mapValues { (_, rows) -> rows.filterIsInstance<Book>().single().name }

internal fun DecodedBackup.toLedgers(): List<BackupLedger> = records.values.map { rows ->
    BackupLedger(
        ledger = rows.filterIsInstance<Book>().single(),
        accounts = rows.filterIsInstance<Account>().asSequence(),
        categories = rows.filterIsInstance<Category>().asSequence(),
        counterparties = rows.filterIsInstance<Party>().asSequence(),
        debts = rows.filterIsInstance<Debt>().asSequence(),
        events = rows.filterIsInstance<Event>().asSequence(),
    )
}

internal fun stageBackup(
    db: LedgerDatabase,
    bytes: ByteArray,
    attempt: UUID,
    user: String,
    started: Long,
    names: Map<String, String>,
): ImportStage {
    val stage = ImportStage(db, attempt, user, started, names)
    db.runInTransaction(
        Runnable {
            BackupCodec.read(bytes.inputStream()) { source, record -> stage.accept(source, record) }
            stage.verify {}
        },
    )
    return stage
}

internal fun newDatabase(app: Application): LedgerDatabase = Room.inMemoryDatabaseBuilder(app, LedgerDatabase::class.java).allowMainThreadQueries().build()

internal data class EventContent(
    val event: EventRow,
    val cash: List<CashRow>,
    val allocations: List<AllocationRow>,
    val claims: List<ClaimRow>,
)

internal data class BookContent(
    val book: BookRow?,
    val accounts: List<AccountRow>,
    val categories: List<CategoryRow>,
    val parties: List<PartyRow>,
    val debts: List<DebtRow>,
    val events: List<EventContent>,
)

private fun Revision.withoutSyncStamp() = copy(syncedSeconds = null, syncedNanos = null)

internal fun LedgerDatabase.contentOf(book: UUID): BookContent {
    val dao = dao()
    return BookContent(
        book = dao.book(book)?.let { it.copy(revision = it.revision.withoutSyncStamp()) },
        accounts = dao.accounts(book).map { it.copy(revision = it.revision.withoutSyncStamp()) }.sortedBy { it.id },
        categories = dao.categories(book).map { it.copy(revision = it.revision.withoutSyncStamp()) }.sortedBy { it.id },
        parties = dao.parties(book).map { it.copy(revision = it.revision.withoutSyncStamp()) }.sortedBy { it.id },
        debts = dao.debtRows(book).map { it.copy(revision = it.revision.withoutSyncStamp()) }.sortedBy { it.id },
        events = dao.firstPage(book, Int.MAX_VALUE).map { row ->
            EventContent(
                row.copy(revision = row.revision.withoutSyncStamp()),
                dao.cash(book, row.id).sortedBy { it.id },
                dao.allocation(book, row.id).sortedBy { it.id },
                dao.claim(book, row.id).sortedBy { it.id },
            )
        }.sortedBy { it.event.id },
    )
}

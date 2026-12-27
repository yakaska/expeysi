package com.expeysi.app.data.ledger

import android.app.Application
import com.expeysi.core.backup.BackupCodec
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.LedgerSync
import com.expeysi.sync.Record
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupImportTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var family: SyntheticBackupFamily
    private val databases = mutableListOf<LedgerDatabase>()

    @Before
    fun prepare() = runBlocking {
        family = SyntheticBackupFamily(app)
        family.build()
    }

    @After
    fun close() {
        databases.forEach { it.close() }
        family.close()
    }

    private fun newDb(): LedgerDatabase = newDatabase(app).also { databases += it }

    private suspend fun exportFamily(): ByteArray {
        val db = newDb()
        val sync = LedgerSync(RoomReplica(db, "reader"), family.cloud)
        sync.refresh(null)
        val out = ByteArrayOutputStream()
        LedgerSnapshot(db, sync).write(out, "0.3.0")
        return out.toByteArray()
    }

    private fun newId(attempt: UUID, source: UUID, kind: String, id: String): UUID = UUID.nameUUIDFromBytes("$attempt/$source/$kind/$id".toByteArray())

    private fun rawCount(db: LedgerDatabase, table: String): Int = db.query("SELECT COUNT(*) FROM $table", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    @Test
    fun b05ImportGetsNewIdsKeepsLinksAndFinancialResults() = runBlocking {
        val bytes = exportFamily()
        val decoded = decodeBackup(bytes)
        val attempt = UUID.randomUUID()
        val started = family.tick()
        val names = decoded.titles().mapValues { (_, title) -> "$title (копия)" }
        val db = newDb()
        val stage = stageBackup(db, bytes, attempt, "importer", started, names)

        assertEquals(2, stage.books.size)
        assertEquals(setOf(false, true), stage.books.map { it.archived }.toSet())
        for (sourceBook in listOf(family.activeBook, family.archivedBook)) {
            val sourceKey = sourceBook.toString()
            val mappedBook = newId(attempt, sourceBook, "book", sourceKey)
            assertNotEquals(sourceBook, mappedBook)
            val sourceRow = requireNotNull(family.dao.book(sourceBook))
            val importedRow = requireNotNull(db.dao().book(mappedBook))
            assertEquals(names.getValue(sourceKey), importedRow.name)
            assertEquals(sourceRow.archived, importedRow.archived)
            assertEquals(sourceRow.iconKey, importedRow.iconKey)
            assertEquals(sourceRow.colorKey, importedRow.colorKey)
            assertEquals("importer", importedRow.revision.updatedBy)
            assertEquals(started, importedRow.revision.updatedAt)
            assertEquals(sourceRow.revision.createdAt, importedRow.revision.createdAt)
            assertEquals(sourceRow.revision.createdBy, importedRow.revision.createdBy)
            assertFalse(importedRow.revision.deleted)
            assertFalse(importedRow.revision.pendingSync)
            assertEquals(
                newId(attempt, sourceBook, "version", mappedBook.toString()),
                importedRow.revision.mutationId,
            )
            assertNotNull(family.dao.book(sourceBook))

            val oldAccounts = family.dao.accounts(sourceBook)
            val newAccounts = db.dao().accounts(mappedBook)
            assertEquals(oldAccounts.size, newAccounts.size)
            assertTrue(newAccounts.map { it.id }.intersect(oldAccounts.map { it.id }.toSet()).isEmpty())
            for (old in oldAccounts) {
                val imported = requireNotNull(db.dao().account(mappedBook, newId(attempt, sourceBook, "account", old.id.toString())))
                assertEquals(old.name, imported.name)
                assertEquals(old.currency, imported.currency)
                assertEquals(old.iconKey, imported.iconKey)
                assertEquals(old.colorKey, imported.colorKey)
                assertEquals(old.archived, imported.archived)
                assertEquals(old.revision.createdAt, imported.revision.createdAt)
                assertEquals(old.revision.createdBy, imported.revision.createdBy)
                assertEquals(started, imported.revision.updatedAt)
                assertEquals("importer", imported.revision.updatedBy)
                assertEquals(
                    family.dao.balance(sourceBook, old.id),
                    db.dao().balance(mappedBook, imported.id),
                )
            }

            val oldCategories = family.dao.categories(sourceBook)
            val newCategories = db.dao().categories(mappedBook)
            assertEquals(oldCategories.size, newCategories.size)
            assertTrue(newCategories.map { it.id }.intersect(oldCategories.map { it.id }.toSet()).isEmpty())
            for (old in oldCategories) {
                val imported = requireNotNull(db.dao().category(mappedBook, newId(attempt, sourceBook, "category", old.id.toString())))
                assertEquals(old.name, imported.name)
                assertEquals(old.direction, imported.direction)
                assertEquals(old.role, imported.role)
                assertEquals(old.iconKey, imported.iconKey)
                assertEquals(old.colorKey, imported.colorKey)
                assertEquals(old.archived, imported.archived)
            }
            val oldParties = family.dao.parties(sourceBook)
            val newParties = db.dao().parties(mappedBook)
            assertEquals(oldParties.size, newParties.size)
            assertTrue(newParties.map { it.id }.intersect(oldParties.map { it.id }.toSet()).isEmpty())
            for (old in oldParties) {
                val imported = requireNotNull(db.dao().party(mappedBook, newId(attempt, sourceBook, "party", old.id.toString())))
                assertEquals(old.name, imported.name)
                assertEquals(old.type, imported.type)
                assertEquals(old.note, imported.note)
                assertEquals(old.archived, imported.archived)
            }
            val oldDebts = family.dao.debtRows(sourceBook)
            val newDebts = db.dao().debtRows(mappedBook)
            assertEquals(oldDebts.size, newDebts.size)
            assertTrue(newDebts.map { it.id }.intersect(oldDebts.map { it.id }.toSet()).isEmpty())
            for (old in oldDebts) {
                val imported = requireNotNull(db.dao().debt(mappedBook, newId(attempt, sourceBook, "debt", old.id.toString())))
                assertEquals(old.title, imported.title)
                assertEquals(old.currency, imported.currency)
                assertEquals(old.side, imported.side)
                assertEquals(old.dueDay, imported.dueDay)
                assertEquals(old.note, imported.note)
                assertEquals(newId(attempt, sourceBook, "party", old.partyId.toString()), imported.partyId)
                assertEquals(family.dao.outstanding(sourceBook, old.id), db.dao().outstanding(mappedBook, imported.id))
            }

            val oldEvents = family.dao.firstPage(sourceBook, Int.MAX_VALUE)
            val newEvents = db.dao().firstPage(mappedBook, Int.MAX_VALUE)
            assertEquals(oldEvents.size, newEvents.size)
            assertTrue(newEvents.map { it.id }.intersect(oldEvents.map { it.id }.toSet()).isEmpty())
            for (old in oldEvents) {
                val importedId = newId(attempt, sourceBook, "event", old.id.toString())
                val imported = requireNotNull(db.dao().event(mappedBook, importedId))
                assertEquals(old.type, imported.type)
                assertEquals(old.date, imported.date)
                assertEquals(old.note, imported.note)
                assertEquals(old.revision.createdAt, imported.revision.createdAt)
                assertEquals(old.revision.createdBy, imported.revision.createdBy)
                assertEquals(started, imported.revision.updatedAt)
                assertEquals("importer", imported.revision.updatedBy)
                assertFalse(imported.revision.pendingSync)

                val expectedCash = family.dao.cash(sourceBook, old.id).map {
                    listOf(
                        newId(attempt, sourceBook, "cash", it.id.toString()),
                        newId(attempt, sourceBook, "account", it.accountId.toString()),
                        it.amount,
                        it.currency,
                    )
                }.toSet()
                val actualCash = db.dao().cash(mappedBook, importedId).map {
                    listOf(it.id, it.accountId, it.amount, it.currency)
                }.toSet()
                assertEquals(expectedCash, actualCash)

                val expectedParts = family.dao.allocation(sourceBook, old.id).map {
                    listOf(
                        newId(attempt, sourceBook, "allocation", it.id.toString()),
                        newId(attempt, sourceBook, "category", it.categoryId.toString()),
                        it.amount,
                        it.currency,
                        it.direction,
                        it.role,
                    )
                }.toSet()
                val actualParts = db.dao().allocation(mappedBook, importedId).map {
                    listOf(it.id, it.categoryId, it.amount, it.currency, it.direction, it.role)
                }.toSet()
                assertEquals(expectedParts, actualParts)

                val expectedClaims = family.dao.claim(sourceBook, old.id).map {
                    listOf(
                        newId(attempt, sourceBook, "claim", it.id.toString()),
                        newId(attempt, sourceBook, "debt", it.debtId.toString()),
                        it.amount,
                        it.currency,
                    )
                }.toSet()
                val actualClaims = db.dao().claim(mappedBook, importedId).map {
                    listOf(it.id, it.debtId, it.amount, it.currency)
                }.toSet()
                assertEquals(expectedClaims, actualClaims)
            }

            val expectedTotals = family.dao.totals(sourceBook).associate { it.currency to it.total }
            val actualTotals = db.dao().totals(mappedBook).associate { it.currency to it.total }
            assertEquals(expectedTotals, actualTotals)
            val expectedAllocations = family.dao.allocations(sourceBook, Long.MIN_VALUE, Long.MAX_VALUE).associate {
                Triple(newId(attempt, sourceBook, "category", it.categoryId.toString()), it.direction, it.currency) to it.total
            }
            val actualAllocations = db.dao().allocations(mappedBook, Long.MIN_VALUE, Long.MAX_VALUE).associate {
                Triple(it.categoryId, it.direction, it.currency) to it.total
            }
            assertEquals(expectedAllocations, actualAllocations)
        }

        // Два разных «Ивана» остаются разными людьми и после импорта.
        val importedParties = db.dao().parties(newId(attempt, family.activeBook, "book", family.activeBook.toString()))
        assertEquals(2, importedParties.count { it.name == "Иван" })
        assertEquals(
            setOf("first", "second"),
            importedParties.filter { it.name == "Иван" }.map { it.note }.toSet(),
        )
        // Суммы и будущие даты сохранены.
        val importedBook = newId(attempt, family.activeBook, "book", family.activeBook.toString())
        val future = db.dao().firstPage(importedBook, Int.MAX_VALUE).single { it.note == "future expense" }
        assertEquals(newId(attempt, family.activeBook, "event", family.futureEvent.toString()), future.id)
        assertEquals(
            LocalDate.of(2027, 1, 15).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(),
            future.date,
        )
        assertEquals(family.dao.categories(family.activeBook).count { it.role != CategoryRole.NONE }, 3)
        assertEquals(db.dao().categories(importedBook).count { it.role != CategoryRole.NONE }, 3)
    }

    @Test
    fun b04InvalidLastBookRollsBackWholeStageWithoutPublishing() = runBlocking {
        val decoded = decodeBackup(exportFamily())
        val ledgers = decoded.toLedgers().map { ledger ->
            if (ledger.ledger.archived) {
                val events = ledger.events.toList()
                val broken = events.first { it.allocations.isNotEmpty() }.let { event ->
                    event.copy(
                        allocations = event.allocations.mapIndexed { index, part ->
                            if (index == 0) part.copy(amount = part.amount + 1) else part
                        },
                    )
                }
                ledger.copy(events = events.map { if (it.revision.id == broken.revision.id) broken else it }.asSequence())
            } else {
                ledger
            }
        }
        val out = ByteArrayOutputStream()
        val brokenManifest = BackupCodec.write(out, 1, "test", ledgers.asSequence())
        assertNotNull(brokenManifest)
        val db = newDb()
        val error = runCatching {
            stageBackup(db, out.toByteArray(), UUID.randomUUID(), "importer", family.tick(), decoded.titles())
        }.exceptionOrNull()
        assertNotNull("Повреждённая последняя книга должна отклоняться", error)
        for (table in listOf("BookRow", "AccountRow", "CategoryRow", "PartyRow", "DebtRow", "EventRow", "CashRow", "ClaimRow", "AllocationRow")) {
            assertEquals("Таблица $table должна быть пуста после отката", 0, rawCount(db, table))
        }
    }

    @Test
    fun b05AndB08ImportIntoNonEmptyFamilyLeavesExistingBooksUnchanged() = runBlocking {
        val bytes = exportFamily()
        val attempt = UUID.randomUUID()
        val started = family.tick()
        val targetUser = "target-user"
        val targetCloud = MemoryCloud()
        val targetDb = newDb()
        val targetBook = UUID.randomUUID()
        val targetStore = LedgerStore(targetDb, targetBook)
        check(
            targetStore.create(
                "Семейные финансы",
                targetUser,
                family.tick(),
                seedTemplates(app),
                "RUB",
                listOf("Наличные", "Карта"),
            ),
        )
        val targetCash = targetDb.dao().accounts(targetBook).single { it.name == "Наличные" }.id
        val targetSalary = targetDb.dao().categories(targetBook)
            .first { it.role == CategoryRole.NONE && it.direction == Direction.INCOME }.id
        val targetIvan = UUID.randomUUID()
        targetStore.createParty(targetIvan, "Иван", "person", "existing", targetUser, family.tick())
        val targetDebt = targetStore.createDebt(
            targetIvan, null, "RUB", DebtSide.RECEIVABLE, "Старый долг", null, "",
            LedgerMoney.parse("5000", "RUB"), null, null, LocalDate.of(2026, 2, 1), targetUser, family.tick(),
        ).debtId
        targetStore.saveIncome(
            null,
            targetCash,
            LedgerMoney.parse("7000", "RUB"),
            targetSalary,
            LocalDate.of(2026, 3, 1),
            "late edit",
            targetUser,
            family.tick(),
        )
        val existingArchive = UUID.randomUUID()
        val existingArchiveStore = LedgerStore(targetDb, existingArchive)
        check(
            existingArchiveStore.create(
                "Архивная книга",
                targetUser,
                family.tick(),
                seedTemplates(app),
                "RUB",
                emptyList(),
            ),
        )
        val targetSync = LedgerSync(RoomReplica(targetDb, targetUser), targetCloud)
        targetSync.refresh(null)
        existingArchiveStore.archiveBook(targetUser, family.tick())
        targetSync.refresh(null)
        val beforeTarget = targetDb.contentOf(targetBook)
        val beforeArchive = targetDb.contentOf(existingArchive)
        val beforeSourceActive = family.db.contentOf(family.activeBook)
        val beforeSourceArchived = family.db.contentOf(family.archivedBook)

        val names = mapOf(
            family.activeBook.toString() to "Семейные финансы (копия)",
            family.archivedBook.toString() to "Архивная книга (копия)",
        )
        val stageDb = newDb()
        val stage = stageBackup(stageDb, bytes, attempt, targetUser, started, names)
        val stageActive = stage.books.single { !it.archived }
        val stageArchived = stage.books.single { it.archived }
        val importedActiveContent = stageDb.contentOf(stageActive.id)
        val importedArchivedContent = stageDb.contentOf(stageArchived.id)
        publish(stage.batches().flatten().toList(), targetCloud)
        publish(stage.books.map { it.wire() }, targetCloud)

        // Исходные книги обеих семей не меняются ни в Room, ни в их облаке.
        assertEquals(beforeTarget, targetDb.contentOf(targetBook))
        assertEquals(beforeArchive, targetDb.contentOf(existingArchive))
        assertEquals(beforeSourceActive, family.db.contentOf(family.activeBook))
        assertEquals(beforeSourceArchived, family.db.contentOf(family.archivedBook))

        val recipient = newDb()
        val recipientSync = LedgerSync(RoomReplica(recipient, "recipient"), targetCloud)
        recipientSync.refresh(null)
        val active = recipient.dao().books()
        val archived = recipient.dao().books(archived = true)
        assertEquals(2, active.size)
        assertEquals(2, archived.size)
        val importedActive = active.single { it.name == names.getValue(family.activeBook.toString()) }
        val importedArchived = archived.single { it.name == names.getValue(family.archivedBook.toString()) }
        assertNotEquals(family.activeBook, importedActive.id)
        assertNotEquals(family.archivedBook, importedArchived.id)
        assertNotEquals(targetBook, importedActive.id)
        assertNotEquals(existingArchive, importedArchived.id)
        for (book in active + archived) recipientSync.refresh(book.id)

        assertEquals(beforeTarget, recipient.contentOf(targetBook))
        assertEquals(beforeArchive, recipient.contentOf(existingArchive))
        assertEquals(importedActiveContent, recipient.contentOf(importedActive.id))
        assertEquals(importedArchivedContent, recipient.contentOf(importedArchived.id))
        assertEquals(1, recipient.dao().parties(targetBook).count { it.name == "Иван" })
        assertEquals(
            LedgerMoney.parse("5000", "RUB").amountMinor,
            recipient.dao().outstanding(targetBook, targetDebt),
        )
        assertEquals(2, recipient.dao().parties(importedActive.id).count { it.name == "Иван" })
        assertEquals(3, recipient.dao().debtRows(importedActive.id).size)
        assertEquals(0, recipient.dao().parties(importedArchived.id).size)
    }

    @Test
    fun longBookNameExportedByAppCanBeImportedBack() = runBlocking {
        val longName = "Я".repeat(3000)
        val sourceDb = newDb()
        val cloud = MemoryCloud()
        val sourceUser = "long-name-user"
        val book = UUID.randomUUID()
        check(LedgerStore(sourceDb, book).create(longName, sourceUser, family.tick(), seedTemplates(app), "RUB", emptyList()))
        val sourceSync = LedgerSync(RoomReplica(sourceDb, sourceUser), cloud)
        sourceSync.refresh(null)
        val out = ByteArrayOutputStream()
        LedgerSnapshot(sourceDb, sourceSync).write(out, "0.3.0")
        assertEquals(longName, decodeBackup(out.toByteArray()).titles().getValue(book.toString()))

        val stageDb = newDb()
        val stage = stageBackup(
            stageDb,
            out.toByteArray(),
            UUID.randomUUID(),
            "importer",
            family.tick(),
            mapOf(book.toString() to longName),
        )
        assertEquals(longName, requireNotNull(stageDb.dao().book(stage.books.single().id)).name)
    }

    @Test
    fun b06ExplicitRepeatGetsNewAttemptIdsAndSameAttemptIsDeterministic() = runBlocking {
        val bytes = exportFamily()
        val decoded = decodeBackup(bytes)
        val names = decoded.titles()
        val firstAttempt = UUID.randomUUID()
        val started = family.tick()
        val first = stageBackup(newDb(), bytes, firstAttempt, "device-a", started, names)
        val repeated = stageBackup(newDb(), bytes, UUID.randomUUID(), "device-a", started, names)
        val resumed = stageBackup(newDb(), bytes, firstAttempt, "device-b", started, names)

        val firstIds = first.batches().flatten().map { it.stream to it.id }.toSet()
        val repeatedIds = repeated.batches().flatten().map { it.stream to it.id }.toSet()
        val resumedIds = resumed.batches().flatten().map { it.stream to it.id }.toSet()
        assertTrue(firstIds.isNotEmpty())
        assertTrue(firstIds.intersect(repeatedIds).isEmpty())
        assertEquals(firstIds, resumedIds)
        assertEquals(
            first.books.map { it.id },
            resumed.books.map { it.id },
        )
        assertTrue(first.books.map { it.id }.intersect(repeated.books.map { it.id }).isEmpty())
        assertEquals(
            first.batches().flatten().map { it.stream to it.id }.toList(),
            resumed.batches().flatten().map { it.stream to it.id }.toList(),
        )
    }

    @Test
    fun b07AndB09PartialPublishResumesSameAttemptWithoutDuplicates() = runBlocking {
        val bytes = exportFamily()
        val decoded = decodeBackup(bytes)
        val names = decoded.titles()
        val attempt = UUID.randomUUID()
        val started = family.tick()
        val deviceA = stageBackup(newDb(), bytes, attempt, "device-a", started, names)
        val deviceB = stageBackup(newDb(), bytes, attempt, "device-b", started, names)
        val batchesA = deviceA.batches().toList()
        val batchesB = deviceB.batches().toList()
        assertTrue("Для обрыва нужно минимум два пакета", batchesA.size >= 2)
        assertEquals(
            batchesA.map { batch -> batch.map { it.stream to it.id } },
            batchesB.map { batch -> batch.map { it.stream to it.id } },
        )
        val firstSize = batchesA.first().size

        // Первое устройство успело опубликовать только первый пакет и оборвалось.
        val cloud = MemoryCloud()
        publish(batchesA.take(1).flatten(), cloud)
        val target = newDb()
        val sync = LedgerSync(RoomReplica(target, "recipient"), cloud)
        sync.refresh(null)
        assertTrue(target.dao().books().isEmpty() && target.dao().books(archived = true).isEmpty())

        // Второе устройство продолжает ту же попытку с прежней позиции; заголовки появляются в конце.
        var offset = 0
        for (batch in batchesB) {
            val start = offset
            val end = start + batch.size
            offset = end
            if (end <= firstSize) continue
            publish(if (start < firstSize) batch.drop(firstSize - start) else batch, cloud, "device-b")
        }
        publish(deviceB.books.map { it.wire() }, cloud, "device-b")
        sync.refresh(null)
        val live = target.dao().books()
        val archived = target.dao().books(archived = true)
        assertEquals(1, live.size)
        assertEquals(1, archived.size)
        for (book in live + archived) sync.refresh(book.id)
        assertEquals(
            family.dao.accounts(family.activeBook).size,
            target.dao().accounts(live.single().id).size,
        )
        assertEquals(
            family.dao.firstPage(family.activeBook, Int.MAX_VALUE).size,
            target.dao().firstPage(live.single().id, Int.MAX_VALUE).size,
        )
        assertEquals(
            family.dao.totals(family.activeBook).associate { it.currency to it.total },
            target.dao().totals(live.single().id).associate { it.currency to it.total },
        )

        // Тот же файл, две одновременные публикации одной попытки: документы те же, дублей нет.
        val concurrent = newDb()
        publish(batchesA.flatten() + deviceA.books.map { it.wire() }, cloud, "device-a")
        publish(batchesB.flatten() + deviceB.books.map { it.wire() }, cloud, "device-b")
        val sync2 = LedgerSync(RoomReplica(concurrent, "recipient-2"), cloud)
        sync2.refresh(null)
        val seenActive = concurrent.dao().books()
        val seenArchived = concurrent.dao().books(archived = true)
        assertEquals(1, seenActive.size)
        assertEquals(1, seenArchived.size)
        for (book in seenActive + seenArchived) sync2.refresh(book.id)
        assertEquals(
            family.dao.accounts(family.activeBook).size,
            concurrent.dao().accounts(seenActive.single().id).size,
        )
        assertEquals(
            family.dao.firstPage(family.activeBook, Int.MAX_VALUE).size,
            concurrent.dao().firstPage(seenActive.single().id, Int.MAX_VALUE).size,
        )
        val allRecords = (batchesA.flatten() + deviceA.books.map { it.wire() })
        assertEquals(allRecords.size, allRecords.map { it.stream to it.id }.toSet().size)
        for ((stream, id) in allRecords.map { it.stream to it.id } + (batchesB.flatten() + deviceB.books.map { it.wire() }).map { it.stream to it.id }) {
            assertEquals(1, cloud.rowsFor(stream).count { it.id == id })
        }
    }

    private suspend fun publish(records: List<Record>, cloud: MemoryCloud, author: String? = null) {
        if (records.isEmpty()) return
        cloud.publish(
            records.map { record ->
                if (author == null) record else record.copy(data = record.data + ("updatedBy" to author))
            },
            0,
            1,
        )
    }
}

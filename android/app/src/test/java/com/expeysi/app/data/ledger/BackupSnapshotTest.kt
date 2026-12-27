package com.expeysi.app.data.ledger

import android.app.Application
import com.expeysi.core.backup.Account
import com.expeysi.core.backup.BackupCodec
import com.expeysi.core.backup.Category
import com.expeysi.core.backup.Debt
import com.expeysi.core.backup.Event
import com.expeysi.core.backup.Party
import com.expeysi.core.backup.PasswordBackupCodec
import com.expeysi.sync.Kind
import com.expeysi.sync.LedgerSync
import com.expeysi.sync.Stream
import com.expeysi.sync.Temporary
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupSnapshotTest {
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

    private fun newDatabase(): LedgerDatabase = newDatabase(app).also { databases += it }

    /** Второе устройство получает только каталог: книги ещё ни разу не открывались. */
    private suspend fun catalogOnly(): Pair<LedgerDatabase, LedgerSync> {
        val db = newDatabase()
        val sync = LedgerSync(RoomReplica(db, "reader"), family.cloud)
        sync.refresh(null)
        assertTrue(db.dao().accounts(family.activeBook).isEmpty())
        assertTrue(db.dao().accounts(family.archivedBook).isEmpty())
        return db to sync
    }

    private suspend fun export(db: LedgerDatabase, sync: LedgerSync): ByteArray {
        val out = ByteArrayOutputStream()
        LedgerSnapshot(db, sync).write(out, "0.3.0")
        return out.toByteArray()
    }

    @Test
    fun b01ExportsActiveAndArchivedBooksIncludingNeverOpenedAndExcludesTrashAndDeleted() = runBlocking {
        val (db, sync) = catalogOnly()
        val bytes = export(db, sync)
        val decoded = decodeBackup(bytes)
        val activeKey = family.activeBook.toString()
        val archivedKey = family.archivedBook.toString()

        assertEquals(setOf(activeKey, archivedKey), decoded.manifest.ledgers.map { it.sourceLedgerId }.toSet())
        assertEquals(setOf(activeKey, archivedKey), decoded.records.keys)
        assertFalse(decoded.records.containsKey(family.trashedBook.toString()))
        assertEquals(listOf(false, true), decoded.manifest.ledgers.map { it.archived }.sorted())
        assertTrue(decoded.manifest.ledgers.single { it.sourceLedgerId == archivedKey }.archived)

        val active = decoded.records.getValue(activeKey)
        assertTrue(active.any { it is Account && it.name == "Старая карта" && it.archived })
        assertTrue(active.any { it is Category && it.name == "Старая категория" && it.archived })
        assertTrue(active.any { it is Party && it.name == "Олег" && it.archived })
        assertTrue(active.any { it is Event && it.revision.id == family.transferEvent.toString() })
        assertTrue(active.any { it is Event && it.revision.id == family.futureEvent.toString() && it.date > System.currentTimeMillis() })
        assertTrue(active.any { it is Debt && it.dueDay == LocalDate.of(2027, 1, 10).toEpochDay() })

        // Мягко удалённые объекты и события в снимок не попадают.
        val ids = active.map { it.revision.id }.toSet()
        assertFalse(family.deletedAccount.toString() in ids)
        assertFalse(family.deletedCategory.toString() in ids)
        assertFalse(family.deletedParty.toString() in ids)
        assertFalse(family.deletedEvent.toString() in ids)
        // У удалённого события остались дочерние строки в Room, но они не сериализуются.
        assertTrue(active.filterIsInstance<Event>().single { it.revision.id == family.futureEvent.toString() }.cash.isNotEmpty())
        assertEquals(0, active.filterIsInstance<Event>().count { it.revision.id == family.deletedEvent.toString() })
        assertEquals(
            setOf(family.debtIvan.toString(), family.debtPetr.toString(), family.debtOleg.toString()),
            active.filterIsInstance<Debt>().map { it.revision.id }.toSet(),
        )

        // Записи снимка совпадают с живыми строками источника, включая архивную книгу.
        val dao = db.dao()
        assertEquals(dao.accounts(family.activeBook).size, active.count { it is Account })
        assertEquals(dao.categories(family.activeBook).size, active.count { it is Category })
        assertEquals(dao.parties(family.activeBook).size, active.count { it is Party })
        assertEquals(dao.debtRows(family.activeBook).size, active.count { it is Debt })
        assertEquals(dao.firstPage(family.activeBook, Int.MAX_VALUE).size, active.count { it is Event })
        assertEquals(
            dao.accounts(family.archivedBook).size,
            decoded.records.getValue(archivedKey).count { it is Account },
        )
        assertEquals(
            dao.firstPage(family.archivedBook, Int.MAX_VALUE).size,
            decoded.records.getValue(archivedKey).count { it is Event },
        )
        for (summary in decoded.manifest.ledgers) {
            val rows = decoded.records.getValue(summary.sourceLedgerId)
            assertEquals(6, summary.entries.size)
            assertEquals(
                listOf(
                    rows.count { it is com.expeysi.core.backup.Book },
                    rows.count { it is Account },
                    rows.count { it is Category },
                    rows.count { it is Party },
                    rows.count { it is Debt },
                    rows.count { it is Event },
                ),
                summary.entries.map { it.count },
            )
        }
    }

    @Test
    fun b02OfflineIncompleteFamilyDoesNotProduceSnapshotOrMutateCloud() = runBlocking {
        val (db, sync) = catalogOnly()
        val before = export(db, sync)
        val snapshotRows = decodeBackup(before).records
        assertNotNull(snapshotRows)

        val (offlineDb, offlineSync) = catalogOnly()
        family.cloud.offline = true
        val eventStream = Stream(Kind.EVENT, family.activeBook)
        val eventId = family.futureEvent
        val cloudBefore = family.cloud.record(eventStream, eventId)
        val out = ByteArrayOutputStream()
        val error = try {
            LedgerSnapshot(offlineDb, offlineSync).write(out, "0.3.0")
            null
        } catch (e: Throwable) {
            e
        }
        assertTrue("Ожидалась Temporary, получено $error", error is Temporary)
        assertEquals(0, out.size())
        assertTrue(offlineDb.dao().accounts(family.activeBook).isEmpty())
        assertEquals(cloudBefore, family.cloud.record(eventStream, eventId))
    }

    @Test
    fun b03PasswordProtectedSnapshotHasSameRecordsCountsAndLinks() = runBlocking {
        val (plainDb, plainSync) = catalogOnly()
        val plain = decodeBackup(export(plainDb, plainSync))

        val codec = PasswordBackupCodec(requireNotNull(java.security.Security.getProvider("SunJCE")))
        val password = "Тестовый🔑пароль".toCharArray()
        val (secureDb, secureSync) = catalogOnly()
        val out = ByteArrayOutputStream()
        val manifest = codec.writeSnapshot(out, password, password) { output ->
            LedgerSnapshot(secureDb, secureSync).write(output, "0.3.0")
        }
        val protectedBytes = out.toByteArray()
        assertEquals(com.expeysi.core.backup.BackupProtection.PASSWORD, PasswordBackupCodec.detect(protectedBytes.inputStream().buffered()))

        val records = linkedMapOf<String, MutableList<com.expeysi.core.backup.BackupRecord>>()
        val restored = codec.read(protectedBytes.inputStream(), password) { source, record ->
            records.getOrPut(source) { mutableListOf() }.add(record)
        }
        assertEquals(manifest, restored)
        assertEquals(plain.manifest.ledgers, restored.ledgers)
        assertEquals(plain.records.mapValues { it.value.toList() }, records.mapValues { it.value.toList() })

        // Неверный пароль, повреждённый шифротекст и неподдерживаемая версия отклоняются.
        val wrong = try {
            codec.read(protectedBytes.inputStream(), "неверный пароль".toCharArray())
            null
        } catch (e: Throwable) {
            e
        }
        assertTrue("Ожидалась ошибка пароля, получено $wrong", wrong is GeneralSecurityException)
        val damaged = protectedBytes.clone().also { it[it.lastIndex] = (it.last() + 1).toByte() }
        val damagedError = try {
            codec.read(damaged.inputStream(), password)
            null
        } catch (e: Throwable) {
            e
        }
        assertTrue("Ожидалась ошибка целостности, получено $damagedError", damagedError is IOException)
        val plainBytes = export(plainDb, plainSync)
        assertTrue(runCatching { BackupCodec.read(plainBytes.dropLast(1).toByteArray().inputStream()) }.isFailure)
        val unsupported = plainBytes.clone().also {
            it[7] = 2 // версия контейнера — big-endian Int32 после EXPY
        }
        val unsupportedError = try {
            BackupCodec.read(unsupported.inputStream())
            null
        } catch (e: Throwable) {
            e
        }
        assertTrue("Ожидалась неподдерживаемая версия, получено $unsupportedError", unsupportedError is IllegalArgumentException)
    }
}

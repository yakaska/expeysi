package com.expeysi.core.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID

class BackupCodecTest {
    private fun id() = UUID.randomUUID().toString()

    private fun revision() = Revision(id(), 10, "a", 12, "b")

    private val book = Book(revision(), "Семья", "book", "blue", false)
    private val account = Account(revision(), "Карта", "RUB", "card", "red", true)
    private val category = Category(revision(), "Еда", "EXPENSE", "NONE", "food", "red", false)
    private val party = Party(revision(), "А", "person", "", true)
    private val debt = Debt(revision(), party.revision.id, "RUB", "RECEIVABLE", "Долг", null, "")
    private val event = Event(
        revision(),
        "EXPENSE",
        4000000000000,
        "🍎\n🍐",
        listOf(Movement(id(), account.revision.id, -9007199254740993L, "RUB")),
        listOf(Allocation(id(), category.revision.id, 9007199254740993L, "RUB", "EXPENSE", "REGULAR")),
        emptyList(),
    )
    private val ledger = BackupLedger(book, sequenceOf(account), sequenceOf(category), sequenceOf(party), sequenceOf(debt), sequenceOf(event))

    private fun file(data: BackupLedger = ledger): ByteArray {
        val output = ByteArrayOutputStream()
        BackupCodec.write(output, 100, "test", sequenceOf(data))
        return output.toByteArray()
    }

    @Test
    fun roundTrip() {
        val output = ByteArrayOutputStream()
        val archive = book.copy(revision = revision(), archived = true)
        val opening = Event(
            revision(),
            "DEBT_OPENING",
            11,
            "",
            emptyList(),
            emptyList(),
            listOf(Movement(id(), debt.revision.id, 100, "RUB")),
        )
        val books = sequenceOf(ledger.copy(events = sequenceOf(opening, event)), BackupLedger(archive))
        val expected = BackupCodec.write(output, 100, "test", books)
        val records = mutableListOf<BackupRecord>()
        val manifest = BackupCodec.read(output.toByteArray().inputStream()) { source, row ->
            assertEquals(if (row == archive) archive.revision.id else book.revision.id, source)
            records += row
        }
        assertEquals(expected, manifest)
        assertEquals(listOf(book, account, category, party, debt, opening, event, archive), records)
        assertEquals(listOf(1, 1, 1, 1, 1, 2), manifest.ledgers.first().entries.map { it.count })
        assertNotEquals(manifest.backupId, BackupCodec.read(file().inputStream()).backupId)
    }

    @Test
    fun rejectsInvalidFrames() {
        val bytes = file()
        assertThrows(EOFException::class.java) { BackupCodec.read(bytes.dropLast(1).toByteArray().inputStream()) }
        for (invalid in listOf(
            bytes + 0.toByte(),
            bytes.clone().apply { this[7] = 2 },
            bytes.clone().apply { this[lastIndex]++ },
            bytes.clone().apply { ByteBuffer.wrap(this).putInt(9, Int.MAX_VALUE) },
        )) {
            assertThrows(IllegalArgumentException::class.java) { BackupCodec.read(invalid.inputStream()) }
        }
    }

    @Test
    fun rejectsInconsistentManifestEvenWithValidDigest() {
        val payload = file().dropLast(32).toByteArray().decodeToStringForTest()
        for ((key, replacement) in mapOf("moneyScale\":10000" to "moneyScale\":10001", "events.json" to "../bad.json", "schemaVersion\":1" to "schemaVersion\":2")) {
            val changed = payload.replace(key, replacement).toByteArray(Charsets.ISO_8859_1)
            assertNotEquals(payload, changed.decodeToStringForTest())
            val bytes = changed + MessageDigest.getInstance("SHA-256").digest(changed)
            assertThrows(IllegalArgumentException::class.java) { BackupCodec.read(bytes.inputStream()) }
        }
    }

    private fun ByteArray.decodeToStringForTest() = toString(Charsets.ISO_8859_1)

    @Test
    fun rejectsDuplicatesMissingReferencesAndUnknownTypes() {
        for (invalid in listOf(
            ledger.copy(accounts = emptySequence()),
            ledger.copy(counterparties = emptySequence()),
            ledger.copy(categories = emptySequence()),
            ledger.copy(events = sequenceOf(event, event)),
            ledger.copy(events = sequenceOf(event.copy(type = "UNKNOWN"))),
            ledger.copy(events = sequenceOf(event.copy(cash = event.cash + event.cash))),
        )) {
            assertThrows(IllegalArgumentException::class.java) { file(invalid) }
        }
    }

    @Test
    fun streamsSinglePassJournal() {
        val output = ByteArrayOutputStream()
        val events = sequence {
            repeat(10_000) {
                val before = output.size()
                yield(event.copy(revision = revision(), cash = listOf(event.cash.single().copy(id = id())), allocations = listOf(event.allocations.single().copy(id = id()))))
                require(output.size() > before)
            }
        }.constrainOnce()
        BackupCodec.write(output, 100, "test", sequenceOf(ledger.copy(events = events)))
        val manifest = BackupCodec.read(output.toByteArray().inputStream())
        assertEquals(10_000, manifest.ledgers.single().entries.last().count)
    }

    @Test
    fun manifestFingerprintCoversHashesAndIsStable() {
        val output = ByteArrayOutputStream()
        val manifest = BackupCodec.write(output, 100, "test", sequenceOf(ledger))
        assertEquals(manifest.fingerprint(), manifest.copy().fingerprint())
        val changed = manifest.copy(
            ledgers = manifest.ledgers.map { summary ->
                summary.copy(entries = summary.entries.map { it.copy(sha256 = "0".repeat(64)) })
            },
        )
        assertNotEquals(manifest.fingerprint(), changed.fingerprint())
    }
}

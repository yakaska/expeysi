package com.expeysi.core.backup

import kotlinx.serialization.json.Json
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.DigestInputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID

object BackupCodec {
    private const val MAGIC = 0x45585059
    private const val VERSION = 1
    private const val SCALE = 10_000
    private const val MAX_RECORD = 1_048_576
    private const val MAX_BOOKS = 128

    fun write(
        output: OutputStream,
        createdAt: Long,
        appVersion: String,
        ledgers: Sequence<BackupLedger>,
    ): BackupManifest {
        val digest = sha256()
        val hashing = DigestOutputStream(output, digest)
        val out = DataOutputStream(hashing)
        out.writeInt(MAGIC)
        out.writeInt(VERSION)
        val books = linkedMapOf<String, LedgerSummary>()
        val budget = Budget()
        for (ledger in ledgers) {
            require(books.size < MAX_BOOKS)
            out.writeByte(1)
            val summary = Sections(budget, output = out).process(ledger)
            require(books.put(summary.sourceLedgerId, summary) == null)
        }
        out.writeByte(0)
        val manifest = BackupManifest(VERSION, UUID.randomUUID().toString(), createdAt, appVersion, SCALE, books.values.toList())
        validate(manifest, books)
        out.frame(encode(manifest))
        hashing.on(false)
        out.write(digest.digest())
        out.flush()
        return manifest
    }

    // До возврата манифеста записи непроверенные. Допустима только временная изолированная область.
    fun read(
        input: InputStream,
        stage: (String, BackupRecord) -> Unit = { _, _ -> },
    ): BackupManifest {
        val digest = sha256()
        val hashing = DigestInputStream(input, digest)
        val source = DataInputStream(hashing)
        require(source.readInt() == MAGIC) { "Invalid backup" }
        require(source.readInt() == VERSION) { "Unsupported backup version" }
        val books = linkedMapOf<String, LedgerSummary>()
        val budget = Budget()
        while (true) {
            val tag = source.readUnsignedByte()
            if (tag == 0) break
            require(tag == 1 && books.size < MAX_BOOKS)
            val summary = Sections(budget, input = source, stage = stage).process(null)
            require(books.put(summary.sourceLedgerId, summary) == null)
        }
        val manifest = decode<BackupManifest>(requireNotNull(source.frame()))
        hashing.on(false)
        val expected = ByteArray(32)
        source.readFully(expected)
        require(source.read() == -1 && expected.contentEquals(digest.digest())) { "Invalid backup checksum or trailing bytes" }
        validate(manifest, books)
        return manifest
    }

    private fun validate(
        manifest: BackupManifest,
        books: Map<String, LedgerSummary>,
    ) {
        require(manifest.formatVersion == VERSION && manifest.moneyScale == SCALE)
        require(manifest.appVersion.isNotBlank() && uuid(manifest.backupId).version() == 4)
        require(manifest.ledgers == books.values.toList())
    }

    private class Sections(
        val budget: Budget,
        val input: DataInputStream? = null,
        val output: DataOutputStream? = null,
        val stage: (String, BackupRecord) -> Unit = { _, _ -> },
    ) {
        private val index = BackupIndex(budget)
        private val entries = mutableListOf<BackupEntry>()
        private lateinit var book: Book

        fun process(data: BackupLedger?): LedgerSummary {
            section("ledger", data?.let { sequenceOf(it.ledger) })
            section("accounts", data?.accounts)
            section("categories", data?.categories)
            section("counterparties", data?.counterparties)
            section("debts", data?.debts)
            section("events", data?.events)
            return LedgerSummary(book.revision.id, book.archived, 1, entries)
        }

        private inline fun <reified T : BackupRecord> section(
            name: String,
            records: Sequence<T>?,
        ) {
            val digest = sha256()
            var count = 0
            var length = 0L
            val iterator = records?.iterator()
            while (true) {
                val record: T
                val bytes: ByteArray
                if (iterator != null) {
                    if (!iterator.hasNext()) break
                    record = iterator.next()
                    bytes = encode(record)
                    requireNotNull(output).frame(bytes)
                } else {
                    bytes = requireNotNull(input).frame() ?: break
                    record = decode<T>(bytes)
                }
                budget.consume(bytes.size)
                if (record is Book) {
                    require(count == 0)
                    book = record
                }
                index.add(record)
                stage(book.revision.id, record)
                digest.update(bytes)
                length += bytes.size
                count++
            }
            output?.writeInt(0)
            require(name != "ledger" || count == 1)
            entries += BackupEntry("ledgers/${book.revision.id}/$name.json", count, length, digest.digest().toHexString())
        }
    }

    private fun DataInputStream.frame(): ByteArray? {
        val size = readInt()
        if (size == 0) return null
        require(size in 1..MAX_RECORD)
        return ByteArray(size).also { readFully(it) }
    }

    private fun DataOutputStream.frame(bytes: ByteArray) {
        require(bytes.size in 1..MAX_RECORD)
        writeInt(bytes.size)
        write(bytes)
    }

    private inline fun <reified T> encode(value: T) = Json.encodeToString(value).encodeToByteArray(throwOnInvalidSequence = true)

    private inline fun <reified T> decode(bytes: ByteArray): T {
        val value = Json.decodeFromString<T>(bytes.decodeToString(throwOnInvalidSequence = true))
        require(encode(value).contentEquals(bytes)) { "Non-canonical backup record" }
        return value
    }

    private fun sha256() = MessageDigest.getInstance("SHA-256")
}

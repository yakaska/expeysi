package com.expeysi.app.data.backup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupCodecTest {
    private val password = "Ключ 🔑".toCharArray()
    private val row = """[{"amountMinor":9223372036854775807,"deleted":1,"note":"Ж","dueDate":null}]"""
    private val data = BackupWriter.tables.associate { "$it.json" to row.toByteArray() } +
        ("settings.json" to """{"reminder_enabled":true}""".toByteArray())

    private fun backup(secret: CharArray? = null, source: Map<String, ByteArray> = data): ByteArray = runBlocking {
        val output = ByteArrayOutputStream()
        BackupWriter.write(output, secret) {
            source.forEach { (name, body) ->
                entry(name) { stream ->
                    stream.write(body)
                    1
                }
            }
            finish(Instant.EPOCH, 12)
        }
        output.toByteArray()
    }

    private fun read(bytes: ByteArray, secret: CharArray? = null) = BackupReader.read(bytes.inputStream(), secret)

    @Test
    fun roundTrip() {
        for (secret in listOf(null, password)) {
            val bytes = backup(secret)
            assertEquals(if (secret == null) "PK" else "EX", String(bytes, 0, 2))
            val result = read(bytes, secret)
            assertEquals(data.keys + "manifest.json", result.keys)
            data.forEach { (name, body) -> assertArrayEquals(body, result.getValue(name)) }
        }
    }

    @Test
    fun originalAndroidManifestWithEmptyTablesAndSettings() {
        // Исходный экспорт Android писал объект files сразу за formatVersion.
        // Фиксированные хеши исключают зависимость тестового архива от текущего writer.
        val files = listOf("currencies", "balances", "accounts", "categories", "transactions", "counterparties", "debt_adjustments")
            .associate { "$it.json" to "[]".toByteArray() } + ("settings.json" to "{}".toByteArray())
        val metadata = files.keys.joinToString(",") { name ->
            val sha = if (name == "settings.json") {
                "44136fa355b3678a1146ad16f7e8649e94fb4fc21fe77e8310c060f61caaff8a"
            } else {
                "4f53cda18c2baa0c0354bb5f9a3ecbe5ed12ab4d8e11ba873c2f11161202b945"
            }
            """"$name":{"count":0,"sha256":"$sha"}"""
        }
        val manifest = """{"formatVersion":1,"files":{$metadata},"createdAt":"2026-12-22T18:30:00.123456Z","databaseVersion":11}"""
        val archive = files + ("manifest.json" to manifest.toByteArray())
        val result = read(repack(archive))
        archive.forEach { (name, body) -> assertArrayEquals(body, result.getValue(name)) }
    }

    @Test
    fun encryptedAuthenticationAndHeader() {
        val bytes = backup(password)
        assertThrows(BackupPasswordRequiredException::class.java) { read(bytes) }
        assertThrows(BackupInvalidPasswordException::class.java) { read(bytes, "wrong".toCharArray()) }
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        assertThrows(BackupInvalidPasswordException::class.java) { read(bytes, password) }
        bytes[8] = 2
        invalid(bytes)
        bytes[8] = 1
        ByteBuffer.wrap(bytes).putInt(9, Int.MAX_VALUE)
        invalid(bytes)
    }

    @Test
    fun zipStructure() {
        val bytes = backup()
        invalid(bytes.copyOf(bytes.size - 1))
        invalid(bytes + 0.toByte())
        invalid(backup(source = data - "accounts.json"))
        invalid(backup(source = data + ("../bad" to byteArrayOf(1))))
        invalid(backup(source = data + ("accounts.json" to """[{"a":1,"a":2}]""".toByteArray())))
        invalid(backup(source = data + ("accounts.json" to "[]".toByteArray())))
    }

    @Test
    fun manifestAndSha() {
        val files = read(backup())
        val manifest = files.getValue("manifest.json").decodeToString()
        invalid(repack(files + ("accounts.json" to row.replace("Ж", "Z").toByteArray())))
        invalid(repack(files + ("manifest.json" to manifest.replace("\"formatVersion\":1", "\"formatVersion\":2").toByteArray())))
    }

    @Test
    fun sizesAreBounded() {
        val bytes = backup()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val directory = buffer.getInt(bytes.size - 6)
        buffer.putInt(directory + 24, BackupReader.MAX_TOTAL + 1)
        assertThrows(BackupTooLargeException::class.java) { read(bytes) }
        assertThrows(BackupTooLargeException::class.java) { read(ByteArray(BackupReader.MAX_INPUT + 1)) }
    }

    private fun invalid(bytes: ByteArray) {
        assertThrows(BackupFormatException::class.java) { read(bytes) }
    }

    private fun repack(files: Map<String, ByteArray>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            files.forEach { (name, body) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(body)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}

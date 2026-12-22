package com.expeysi.app.data.backup

import com.google.gson.JsonObject
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupPasswordRequiredException : IOException()

class BackupInvalidPasswordException : IOException()

class BackupTooLargeException : IOException()

class BackupFormatException(cause: Throwable? = null) : IOException("Invalid backup", cause)

internal fun valid(condition: Boolean) {
    if (!condition) throw BackupFormatException()
}

internal fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

internal object BackupCodec {
    private val magic = "EXPEISY!".toByteArray(Charsets.US_ASCII)
    private const val HEADER_SIZE = 41
    private const val ITERATIONS = 600_000

    /**
     * Без пароля файл начинается с обычного ZIP. С паролем первые 41 байт — заголовок
     * (он же целиком AAD), далее шифротекст ZIP той же длины и 16 байт тега AES-256-GCM.
     * Заголовок версии 1 по смещениям, многобайтовые числа в порядке big-endian:
     * 0..7 ASCII "EXPEISY!", 8 версия (1), 9..12 число итераций (600000),
     * 13..28 соль PBKDF2, 29..40 одноразовый вектор GCM.
     * Ключ — 32 байта PBKDF2-HMAC-SHA256 от пароля в UTF-8 без нормализации.
     * При чтении проверить версию и параметры до выработки ключа, тег — до импорта.
     */
    fun encryptedStream(target: OutputStream, password: CharArray): OutputStream {
        require(password.isNotEmpty())
        val header = ByteArray(HEADER_SIZE).also(SecureRandom()::nextBytes)
        ByteBuffer.wrap(header).put(magic).put(1.toByte()).putInt(ITERATIONS)
        val cipher = cipher(Cipher.ENCRYPT_MODE, header, password)
        target.write(header)
        // Буфер объединяет мелкие записи ZIP. Внешний use закрывает сам документ.
        return object : OutputStream() {
            override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

            override fun write(b: ByteArray, off: Int, len: Int) {
                cipher.update(b, off, len)?.let { target.write(it) }
            }

            override fun close() {
                target.write(cipher.doFinal())
            }
        }.buffered(64 * 1024)
    }

    fun decode(bytes: ByteArray, password: CharArray?): ByteArray {
        valid(bytes.size >= 4)
        if (ByteBuffer.wrap(bytes).int == 0x504b0304) return bytes
        valid(bytes.size > HEADER_SIZE + 16)
        val header = bytes.copyOf(HEADER_SIZE)
        valid(header.copyOf(8).contentEquals(magic))
        valid(header[8].toInt() == 1 && ByteBuffer.wrap(header).getInt(9) == ITERATIONS)
        if (password == null || password.isEmpty()) throw BackupPasswordRequiredException()
        val cipher = cipher(Cipher.DECRYPT_MODE, header, password)
        return try {
            cipher.doFinal(bytes, HEADER_SIZE, bytes.size - HEADER_SIZE)
        } catch (_: BadPaddingException) {
            throw BackupInvalidPasswordException()
        }
    }

    private fun cipher(mode: Int, header: ByteArray, password: CharArray): Cipher {
        val salt = header.copyOfRange(13, 29)
        val nonce = header.copyOfRange(29, HEADER_SIZE)
        val spec = PBEKeySpec(password, salt, ITERATIONS, 256)
        val key = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return try {
            Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
                updateAAD(header)
            }
        } finally {
            key.fill(0)
        }
    }
}

internal class BackupWriter private constructor(private val zip: ZipOutputStream) {
    private val files = JsonObject()

    suspend fun entry(name: String, write: suspend (OutputStream) -> Int) {
        zip.putNextEntry(ZipEntry(name))
        val digest = MessageDigest.getInstance("SHA-256")
        val count = write(DigestOutputStream(zip, digest))
        zip.closeEntry()
        files.add(name, JsonObject().apply {
            addProperty("count", count)
            addProperty("sha256", digest.digest().hex())
        })
    }

    fun finish(createdAt: Instant, databaseVersion: Int) {
        val manifest = JsonObject().apply {
            addProperty("formatVersion", 1)
            addProperty("createdAt", createdAt.toString())
            addProperty("databaseVersion", databaseVersion)
            add("files", files)
        }
        zip.putNextEntry(ZipEntry("manifest.json"))
        val bytes = manifest.toString().toByteArray()
        zip.write(bytes)
        zip.closeEntry()
    }

    companion object {
        val tables = listOf("currencies", "balances", "accounts", "categories", "transactions", "counterparties", "debt_adjustments")
        val names = tables.map { "$it.json" }.toSet() + "settings.json" + "manifest.json"

        suspend fun write(output: OutputStream, password: CharArray?, block: suspend BackupWriter.() -> Unit) {
            val payload = if (password == null) output else BackupCodec.encryptedStream(output, password)
            ZipOutputStream(payload).use { zip -> BackupWriter(zip).block() }
        }
    }
}

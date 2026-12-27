package com.expeysi.core.backup

import com.exceptionfactory.jagged.RecipientStanzaReader
import com.exceptionfactory.jagged.framework.stream.StandardDecryptingChannelFactory
import com.exceptionfactory.jagged.framework.stream.StandardEncryptingChannelFactory
import com.exceptionfactory.jagged.scrypt.ScryptRecipientStanzaReaderFactory
import com.exceptionfactory.jagged.scrypt.ScryptRecipientStanzaWriterFactory
import java.io.BufferedInputStream
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.CharBuffer
import java.nio.channels.Channels
import java.security.Provider

enum class BackupProtection { PLAIN, PASSWORD }

// На Android передавать отдельный провайдер с ChaCha20-Poly1305 без изменения глобального списка.
class PasswordBackupCodec(
    private val provider: Provider,
) {
    companion object {
        private const val WORK_FACTOR = 16
        private val ageHeader = "age-encryption.org/v1\n".toByteArray()
        private val plainHeader = "EXPY".toByteArray()

        fun detect(input: BufferedInputStream): BackupProtection {
            input.mark(ageHeader.size)
            try {
                for (i in ageHeader.indices) {
                    val byte = input.read()
                    if (i == 0 && byte == plainHeader.first().toInt()) {
                        for (j in 1 until plainHeader.size) require(input.read() == plainHeader[j].toInt())
                        return BackupProtection.PLAIN
                    }
                    require(byte == ageHeader[i].toInt()) { "Unsupported backup header" }
                }
                return BackupProtection.PASSWORD
            } finally {
                input.reset()
            }
        }
    }

    // Пароль принадлежит вызывающему коду. После вызова очистить его и подтверждение.
    fun write(
        output: OutputStream,
        password: CharArray,
        confirmation: CharArray,
        createdAt: Long,
        appVersion: String,
        ledgers: Sequence<BackupLedger>,
    ): BackupManifest = encrypt(output, password, confirmation) {
        BackupCodec.write(it, createdAt, appVersion, ledgers)
    }

    // Подготовка ключа выполняется до чтения снимка Room.
    suspend fun writeSnapshot(
        output: OutputStream,
        password: CharArray,
        confirmation: CharArray,
        snapshot: suspend (OutputStream) -> BackupManifest,
    ): BackupManifest = encrypt(output, password, confirmation) { snapshot(it) }

    private inline fun encrypt(
        output: OutputStream,
        password: CharArray,
        confirmation: CharArray,
        snapshot: (OutputStream) -> BackupManifest,
    ): BackupManifest {
        require(Character.codePointCount(password, 0, password.size) >= 8)
        require(password.contentEquals(confirmation))
        val sink = object : FilterOutputStream(output) {
            override fun close() = flush()

            override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
        }
        return withPassword(password) { bytes ->
            val writer = ScryptRecipientStanzaWriterFactory.newRecipientStanzaWriter(bytes, WORK_FACTOR, provider)
            val channel = StandardEncryptingChannelFactory(provider).newEncryptingChannel(Channels.newChannel(sink), listOf(writer))
            Channels.newOutputStream(channel).buffered().use {
                snapshot(it)
            }
        }
    }

    // Как и у BackupCodec, stage принимает только предварительные данные до успешного EOF.
    fun read(
        input: InputStream,
        password: CharArray,
        stage: (String, BackupRecord) -> Unit = { _, _ -> },
    ): BackupManifest = withPassword(password) { bytes ->
        val reader = ScryptRecipientStanzaReaderFactory.newRecipientStanzaReader(bytes, provider)
        val restricted = RecipientStanzaReader { stanzas ->
            val stanza = stanzas.single()
            require(stanza.type == "scrypt" && stanza.arguments.size == 2)
            // Ограничиваем память до вызова scrypt даже для недоверенного файла.
            require(stanza.arguments.last() == WORK_FACTOR.toString()) { "Unsupported scrypt work factor" }
            reader.getFileKey(stanzas)
        }
        val source = object : FilterInputStream(input) {
            override fun close() = Unit
        }
        val channel = StandardDecryptingChannelFactory(provider).newDecryptingChannel(Channels.newChannel(source), listOf(restricted))
        Channels.newInputStream(channel).buffered().use {
            BackupCodec.read(it, stage)
        }
    }

    private inline fun <T> withPassword(password: CharArray, block: (ByteArray) -> T): T {
        val buffer = Charsets.UTF_8.newEncoder().encode(CharBuffer.wrap(password))
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        buffer.clear()
        while (buffer.hasRemaining()) buffer.put(0)
        return try {
            block(bytes)
        } finally {
            bytes.fill(0)
        }
    }
}

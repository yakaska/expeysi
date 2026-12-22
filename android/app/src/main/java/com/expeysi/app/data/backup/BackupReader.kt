package com.expeysi.app.data.backup

import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.CancellationException
import java.util.zip.ZipInputStream

object BackupReader {
    internal const val MAX_INPUT = 16 * 1024 * 1024
    internal const val MAX_TOTAL = 32 * 1024 * 1024
    private const val MAX_MANIFEST = 16 * 1024
    private const val MANIFEST = "manifest.json"

    fun read(input: InputStream, password: CharArray?): Map<String, ByteArray> {
        val encoded = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            valid(n > 0)
            if (n > MAX_INPUT - encoded.size()) throw BackupTooLargeException()
            encoded.write(buffer, 0, n)
        }
        return try {
            val zip = BackupCodec.decode(encoded.toByteArray(), password)
            try {
                unpack(zip).also { verify(it) }
            } finally {
                zip.fill(0)
            }
        } catch (e: Exception) {
            when (e) {
                is BackupInvalidPasswordException, is BackupPasswordRequiredException,
                is BackupFormatException, is BackupTooLargeException, is CancellationException -> throw e
                else -> throw BackupFormatException(e)
            }
        }
    }

    // ZipInputStream сам по себе принимает обрезанный архив без центрального каталога.
    // У формата v1 нет ZIP64, комментариев и частей на других дисках.
    private fun unpack(bytes: ByteArray): Map<String, ByteArray> {
        val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun u16(offset: Int) = data.getShort(offset).toInt() and 0xffff
        val end = bytes.size - 22
        val names = BackupWriter.names
        valid(end > 0 && data.getInt(end) == 0x06054b50 && data.getInt(end + 4) == 0 && u16(end + 20) == 0)
        valid(u16(end + 8) == names.size && u16(end + 10) == names.size)
        val start = data.getInt(end + 16)
        valid(start in 1 until end && data.getInt(end + 12) == end - start)
        var directory = start
        var local = 0
        var remaining = MAX_TOTAL
        val result = mutableMapOf<String, ByteArray>()
        ZipInputStream(bytes.inputStream()).use { zip ->
            repeat(names.size) {
                valid(data.getInt(directory) == 0x02014b50 && data.getInt(directory + 42) == local)
                val length = u16(directory + 28)
                val name = String(bytes, directory + 46, length, Charsets.US_ASCII)
                valid(name in names && name !in result)
                val size = data.getInt(directory + 24)
                if (size > remaining) throw BackupTooLargeException()
                valid(size > 0 && (name != MANIFEST || size <= MAX_MANIFEST))
                remaining -= size
                val entry = zip.nextEntry ?: throw BackupFormatException()
                valid(entry.name == name && entry.method == u16(directory + 10))
                val body = ByteArray(size)
                var offset = 0
                while (offset < size) {
                    val n = zip.read(body, offset, size - offset)
                    valid(n > 0)
                    offset += n
                }
                valid(zip.read() == -1)
                valid(entry.crc.toInt() == data.getInt(directory + 16))
                valid(entry.compressedSize == data.getInt(directory + 20).toLong())
                result[name] = body
                val descriptor = u16(local + 6) and 8 != 0
                local += 30 + u16(local + 26) + u16(local + 28) + entry.compressedSize.toInt()
                if (descriptor) local += if (data.getInt(local) == 0x08074b50) 16 else 12
                directory += 46 + length + u16(directory + 30) + u16(directory + 32)
            }
            valid(local == start && directory == end)
        }
        return result
    }

    private fun verify(files: Map<String, ByteArray>) {
        files.getValue(MANIFEST).json { reader ->
            val fields = reader.fields { key ->
                when (key) {
                    "formatVersion" -> valid(reader.integer() == 1)
                    "databaseVersion" -> valid(reader.integer() > 0)
                    "createdAt" -> Instant.parse(reader.string())
                    "files" -> {
                        val names = reader.fields { name ->
                            valid(name != MANIFEST && name in files)
                            val body = files.getValue(name)
                            val metadata = reader.fields { attr ->
                                when (attr) {
                                    "count" -> valid(reader.integer() == count(body, name))
                                    "sha256" -> valid(reader.string() == MessageDigest.getInstance("SHA-256").digest(body).hex())
                                    else -> throw BackupFormatException()
                                }
                            }
                            valid(metadata.size == 2)
                        }
                        valid(names == files.keys - MANIFEST)
                    }
                    else -> throw BackupFormatException()
                }
            }
            valid(fields.size == 4)
        }
    }

    private fun count(bytes: ByteArray, name: String): Int = bytes.json { reader ->
        fun row() = reader.fields {
            when (reader.peek()) {
                JsonToken.STRING, JsonToken.NUMBER -> reader.nextString()
                JsonToken.BOOLEAN -> reader.nextBoolean()
                JsonToken.NULL -> reader.nextNull()
                else -> throw BackupFormatException()
            }
        }
        if (name == "settings.json") {
            row().size
        } else {
            reader.beginArray()
            var count = 0
            while (reader.hasNext()) {
                valid(row().isNotEmpty())
                count++
            }
            reader.endArray()
            count
        }
    }

    private fun JsonReader.integer(): Int {
        valid(peek() == JsonToken.NUMBER)
        return nextString().toInt()
    }

    private fun JsonReader.string(): String {
        valid(peek() == JsonToken.STRING)
        return nextString()
    }

    private inline fun JsonReader.fields(consume: (String) -> Unit): Set<String> {
        val seen = mutableSetOf<String>()
        beginObject()
        while (hasNext()) {
            val name = nextName()
            valid(seen.add(name))
            consume(name)
        }
        endObject()
        return seen
    }

    private inline fun <T> ByteArray.json(block: (JsonReader) -> T): T =
        JsonReader(java.io.InputStreamReader(inputStream(), Charsets.UTF_8.newDecoder())).use { reader ->
            reader.strictness = Strictness.STRICT
            val result = block(reader)
            valid(reader.peek() == JsonToken.END_DOCUMENT)
            result
        }
}

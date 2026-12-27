package com.expeysi.core.backup

import org.conscrypt.Conscrypt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID

class PasswordBackupCodecTest {
    private val codec = PasswordBackupCodec(Conscrypt.newProvider())
    private val password = "Тестовый🔑".toCharArray()

    @Test
    fun readsGoAgeFixture() {
        // filippo.io/age v1.2.1, SetWorkFactor(16), пустая синтетическая копия.
        val encoded = "YWdlLWVuY3J5cHRpb24ub3JnL3YxCi0+IHNjcnlwdCBoeGNWWDlzTTdaZ0hsRCsrZjRmN2V3IDE2CmNa" +
            "d2tnUXZWOEJVMS9hWk83UFJDT1RPR2JyZTRqdDNIbitHTTgrN0ZNUjAKLS0tIDA3VWVTY2lzanVPVzFI" +
            "WmVPekRUeGRPK1p0UElJSVhOYmQ2UmZZZk9LWDgKy2Z80TZk1HQLvyRQK6PaBwm/wQuAKPPKRt/iBzr2" +
            "9O30KQuSX/l/YH1Q+GC+uYJi/SNYuQD+D6zrx79As67YW57mWQ/hNIKHPjoELjhmig5AEFviNHAcN39U" +
            "Kkrtbr7B0hd9kUqcEJtH2i9SBJVJYP4usnszCzwxmoImJRB/hZfboeIYMgbNZdAOn3+uZKYOzrgUvdnF" +
            "9qFGW3w0kXs1+r4YpQLEv01thMj108cSIgxdqE3B178JQKpmbeop1/3WyEsZP5yvSFfWGkSduthDL4Uz" +
            "wsKDfXDsBA=="
        val input = Base64.getDecoder().decode(encoded).inputStream().buffered()
        assertEquals(BackupProtection.PASSWORD, PasswordBackupCodec.detect(input))
        assertEquals("go-test", codec.read(input, password).appVersion)
    }

    @Test
    fun detectsPlainWithoutConsumingHeader() {
        val out = ByteArrayOutputStream()
        val manifest = BackupCodec.write(out, 1, "test", emptySequence())
        val input = out.toByteArray().inputStream().buffered()
        assertEquals(BackupProtection.PLAIN, PasswordBackupCodec.detect(input))
        assertEquals(manifest, BackupCodec.read(input))
    }

    @Test
    fun confirmsPasswordBeforeWriting() {
        val out = ByteArrayOutputStream()
        for (invalid in listOf("short", "🔑🔑🔑🔑")) {
            val chars = invalid.toCharArray()
            assertThrows(IllegalArgumentException::class.java) {
                codec.write(out, chars, chars, 1, "test", emptySequence())
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            codec.write(out, password, "mismatch".toCharArray(), 1, "test", emptySequence())
        }
        assertEquals(0, out.size())
    }

    @Test
    fun authenticatesMultipleChunks() {
        val book = Book(Revision(UUID.randomUUID().toString(), 1, "a", 1, "a"), "Я".repeat(80000), "book", "red", true)
        val out = ByteArrayOutputStream()
        val expected = codec.write(out, password, password, 1, "test", sequenceOf(BackupLedger(book)))
        val bytes = out.toByteArray()
        val rows = mutableListOf<BackupRecord>()
        assertEquals(expected, codec.read(bytes.inputStream(), password) { _, row -> rows += row })
        assertEquals(listOf(book), rows)
        assertThrows(java.security.GeneralSecurityException::class.java) {
            codec.read(bytes.inputStream(), "incorrect".toCharArray())
        }
        for (invalid in listOf(bytes.copyOf(bytes.size - 1), bytes.clone().apply { this[lastIndex]++ })) {
            assertThrows(java.io.IOException::class.java) { codec.read(invalid.inputStream(), password) }
        }
    }
}

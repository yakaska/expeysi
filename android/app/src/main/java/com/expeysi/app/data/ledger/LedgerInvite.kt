package com.expeysi.app.data.ledger

import java.net.URLDecoder
import java.security.SecureRandom
import java.util.Base64

/**
 * Код приглашения новой семьи: ID семьи и случайный секрет. Секрет не логируется;
 * для вступления он передаётся в members/{uid} и сверяется правилами Firestore.
 */
data class LedgerInvite(
    val familyId: String,
    val secret: String,
) {
    val code: String get() = "$familyId.$secret"

    /** Ссылка для QR-кода; приложение разбирает её без публичного чтения семьи. */
    fun link(): String = "expeysi://join?code=$code"
}

object LedgerInviteCode {
    private const val SECRET_BYTES = 24
    private const val MIN_SECRET_LENGTH = 16
    private val random = SecureRandom()
    private val familyPattern = Regex("[A-Za-z0-9_-]{1,128}")
    private val secretPattern = Regex("[A-Za-z0-9_-]{$MIN_SECRET_LENGTH,128}")
    private val codeParameter = Regex("(?:[?&])code=([^&#]+)")

    fun newSecret(): String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(ByteArray(SECRET_BYTES).also(random::nextBytes))

    /** Принимает как код «семья.секрет», так и ссылку с параметром code. */
    fun parse(raw: String): LedgerInvite? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val encoded = if ("://" in trimmed || trimmed.startsWith("?")) {
            codeParameter.find(trimmed)?.groupValues?.get(1) ?: return null
        } else {
            trimmed
        }
        val value = runCatching { URLDecoder.decode(encoded, Charsets.UTF_8.name()) }.getOrNull() ?: return null
        val parts = value.split('.')
        if (parts.size != 2) return null
        val familyId = parts[0]
        val secret = parts[1]
        if (!familyPattern.matches(familyId) || !secretPattern.matches(secret)) return null
        return LedgerInvite(familyId, secret)
    }
}

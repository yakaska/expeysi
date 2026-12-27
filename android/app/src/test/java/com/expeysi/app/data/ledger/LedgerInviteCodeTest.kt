package com.expeysi.app.data.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerInviteCodeTest {
    @Test
    fun secretIsLongUrlSafeAndRandom() {
        val first = LedgerInviteCode.newSecret()
        val second = LedgerInviteCode.newSecret()
        assertTrue(first.length >= 16)
        assertTrue(first.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' })
        assertNotEquals(first, second)
    }

    @Test
    fun codeAndLinkRoundTrip() {
        val invite = LedgerInvite("AbCdEf1234567890abcd", LedgerInviteCode.newSecret())
        assertEquals("${invite.familyId}.${invite.secret}", invite.code)
        assertEquals("expeysi://join?code=${invite.familyId}.${invite.secret}", invite.link())
        assertEquals(invite, LedgerInviteCode.parse(invite.code))
        assertEquals(invite, LedgerInviteCode.parse(invite.link()))
        assertEquals(invite, LedgerInviteCode.parse("  ${invite.link()}  "))
    }

    @Test
    fun linkMayBePastedWithExtraQuery() {
        val invite = LedgerInvite("family1234567890abcd", LedgerInviteCode.newSecret())
        assertEquals(invite, LedgerInviteCode.parse("https://example.test/join?x=1&code=${invite.code}&y=2"))
    }

    @Test
    fun malformedCodesAreRejected() {
        assertNull(LedgerInviteCode.parse(""))
        assertNull(LedgerInviteCode.parse("   "))
        assertNull(LedgerInviteCode.parse("only-family-id-123456"))
        assertNull(LedgerInviteCode.parse("family.one.two"))
        assertNull(LedgerInviteCode.parse("family.short"))
        assertNull(LedgerInviteCode.parse("bad/family.${LedgerInviteCode.newSecret()}"))
        assertNull(LedgerInviteCode.parse("expeysi://join?other=value"))
        assertNull(LedgerInviteCode.parse("expeysi://join?code="))
        // Старый 20-символьный код семьи не должен приниматься как приглашение новой схемы.
        assertNull(LedgerInviteCode.parse("AbCdEf1234567890abcd"))
    }
}

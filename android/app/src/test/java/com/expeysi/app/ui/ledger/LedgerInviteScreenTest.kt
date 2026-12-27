package com.expeysi.app.ui.ledger

import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerInviteScreenTest {

    @Test
    fun `compact code keeps prefix and suffix and shortens the middle`() {
        val code = "12345678.abcdefghijklmnopqrstuvwxyz"

        assertEquals("12345678\u2026uvwxyz", compactInviteCode(code))
    }

    @Test
    fun `short code is shown unchanged`() {
        assertEquals("short.code", compactInviteCode("short.code"))
    }
}

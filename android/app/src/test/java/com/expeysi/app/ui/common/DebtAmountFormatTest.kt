package com.expeysi.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DebtAmountFormatTest {

    @Test
    fun explicitFlowWinsOverTheDeltaSign() {
        assertEquals(CashFlow.OUT, signFlow(CashFlow.OUT, minor = -10L, signFromDelta = true))
        assertEquals(CashFlow.IN, signFlow(CashFlow.IN, minor = -10L, signFromDelta = true))
    }

    @Test
    fun openingBalanceSignFollowsTheBalanceContribution() {
        assertEquals(CashFlow.IN, signFlow(null, minor = 70_000L, signFromDelta = true))
        assertEquals(CashFlow.OUT, signFlow(null, minor = -70_000L, signFromDelta = true))
        assertEquals(CashFlow.IN, signFlow(null, minor = 0L, signFromDelta = true))
    }

    @Test
    fun noSignWithoutAnExplicitFlowOrDeltaSign() {
        assertNull(signFlow(null, minor = 70_000L, signFromDelta = false))
        assertNull(signFlow(null, minor = -70_000L, signFromDelta = false))
    }
}

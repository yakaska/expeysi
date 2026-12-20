package com.expeysi.app.ui.common

import com.expeysi.app.R
import com.expeysi.app.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Test

class CashFlowTest {
    @Test
    fun everyTransactionTypeHasAnExplicitAccountDirection() {
        val expected = mapOf(
            TxType.INCOME to CashFlow.IN,
            TxType.EXPENSE to CashFlow.OUT,
            TxType.TRANSFER_IN to CashFlow.IN,
            TxType.TRANSFER_OUT to CashFlow.OUT,
            TxType.DEBT_BORROW to CashFlow.IN,
            TxType.DEBT_LEND to CashFlow.OUT,
            TxType.DEBT_REPAY_IN to CashFlow.IN,
            TxType.DEBT_REPAY_OUT to CashFlow.OUT,
        )
        assertEquals(TxType.entries.toSet(), expected.keys)
        for ((type, flow) in expected) {
            assertEquals(type.name, flow, type.cashFlow())
        }
    }

    @Test
    fun signsFollowTheAccountDirection() {
        assertEquals(R.string.debts_amount_positive, CashFlow.IN.amountRes)
        assertEquals(R.string.debts_amount_negative, CashFlow.OUT.amountRes)
    }
}

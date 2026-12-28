package com.expeysi.app.ui.ledger

import com.expeysi.app.R
import com.expeysi.core.ledger.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DebtBalancePresentationTest {

    @Test
    fun `balance label follows sides and net direction`() {
        assertEquals(R.string.debts_summary_no_debts, debtBalanceLabel(0L, 0L))
        assertEquals(R.string.debt_direction_receivable, debtBalanceLabel(100L, 0L))
        assertEquals(R.string.debt_direction_payable, debtBalanceLabel(0L, 100L))
        assertEquals(R.string.debts_summary_positive, debtBalanceLabel(200L, 100L))
        assertEquals(R.string.debts_summary_negative, debtBalanceLabel(100L, 200L))
        assertEquals(R.string.debts_summary_balanced, debtBalanceLabel(100L, 100L))
    }

    @Test
    fun `direction label is based on signed balance`() {
        assertEquals(R.string.debt_direction_receivable, debtDirectionLabel(1L))
        assertEquals(R.string.debt_direction_payable, debtDirectionLabel(-1L))
        assertEquals(R.string.debts_summary_balanced, debtDirectionLabel(0L))
    }

    @Test
    fun `debt amount has no sign in either direction`() {
        val owed = debtAmount(100_000L, "RUB")
        val owe = debtAmount(-100_000L, "RUB")
        assertEquals(owed, owe)
        assertFalse(owed.startsWith("+"))
        assertFalse(owed.startsWith("−"))
        assertFalse(owe.startsWith("+"))
        assertFalse(owe.startsWith("−"))
        assertEquals(homeMoney(0L, "RUB"), debtAmount(0L, "RUB"))
    }

    @Test
    fun `event direction for repayment is opposite to movement sign`() {
        assertEquals(500L, debtEventDirection(EventType.DEBT_REPAYMENT, -500L))
        assertEquals(-500L, debtEventDirection(EventType.DEBT_REPAYMENT, 500L))
        assertEquals(500L, debtEventDirection(EventType.DEBT_WRITE_OFF, -500L))
        assertEquals(500L, debtEventDirection(EventType.DEBT_LEND, 500L))
        assertEquals(-500L, debtEventDirection(EventType.DEBT_BORROW, -500L))
        assertEquals(R.string.debt_history_was_receivable, historicalDebtLabel(500L))
        assertEquals(R.string.debt_history_was_payable, historicalDebtLabel(-500L))
    }
}

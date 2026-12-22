package com.expeysi.app.ui.debts

import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtOperationSelectionTest {
    private fun account(id: String, balance: String) = AccountEntity(
        id = id, name = id, iconKey = "", openingBalanceMinor = 0, balanceId = balance, updatedAt = 0,
    )

    private val accounts = listOf(account("card", "other"), account("cash", "home"), account("bank", "home"))

    @Test
    fun recentPersonIsSuggestedWithoutBypassingSearch() {
        val people = listOf("Анна", "Иван", "Антон").map {
            CounterpartyEntity(id = it, name = it, type = "person", updatedAt = 0)
        }
        assertEquals(listOf("Иван", "Анна", "Антон"), personSheetRows(people, "Иван", "").map { it.id })
        assertEquals(listOf("Антон", "Анна", "Иван"), personSheetRows(people, "Антон", " АН").map { it.id })
        assertEquals(listOf("Анна"), personSheetRows(people, "Иван", " АНН ").map { it.id })
        assertTrue(personSheetRows(people, "Иван", "absent").isEmpty())
    }

    @Test
    fun currentBalanceWinsOverRecentAccount() {
        assertEquals("cash", preferredDebtAccount(accounts, "home", "card"))
        assertEquals("bank", preferredDebtAccount(accounts, "home", "bank"))
    }

    @Test
    fun onlyEligibleAccountsCanBeSelected() {
        assertEquals("bank", preferredDebtAccount(accounts, "missing", "bank"))
        assertEquals("card", preferredDebtAccount(accounts, null, "deleted"))
        assertNull(preferredDebtAccount(emptyList(), "home", "card"))
    }

    @Test
    fun repaymentLinkRequiresOppositeCashFlowAndOriginalLoan() {
        assertTrue(matchesRepayment(TxType.DEBT_LEND, TxType.DEBT_REPAY_IN))
        assertTrue(matchesRepayment(TxType.DEBT_BORROW, TxType.DEBT_REPAY_OUT))
        assertFalse(matchesRepayment(TxType.DEBT_LEND, TxType.DEBT_REPAY_OUT))
        assertFalse(matchesRepayment(TxType.DEBT_BORROW, TxType.DEBT_LEND))
        assertFalse(matchesRepayment(TxType.DEBT_REPAY_IN, TxType.DEBT_REPAY_OUT))
    }
}

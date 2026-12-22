package com.expeysi.app.ui.add

import org.junit.Assert.assertEquals
import org.junit.Test

class AddModeTest {
    @Test
    fun homeMenuModesUseExpectedRouteValues() {
        assertEquals("income", AddMode.INCOME.wire)
        assertEquals("expense", AddMode.EXPENSE.wire)
        assertEquals("transfer", AddMode.TRANSFER.wire)
    }

    @Test
    fun fromWireRestoresEveryHomeMenuMode() {
        for (mode in listOf(AddMode.INCOME, AddMode.EXPENSE, AddMode.TRANSFER)) {
            assertEquals(mode.name, mode, AddMode.fromWire(mode.wire))
        }
    }

    @Test
    fun missingOrUnknownTypeFallsBackToExpense() {
        assertEquals(AddMode.EXPENSE, AddMode.fromWire(null))
        assertEquals(AddMode.EXPENSE, AddMode.fromWire("unknown"))
    }
}

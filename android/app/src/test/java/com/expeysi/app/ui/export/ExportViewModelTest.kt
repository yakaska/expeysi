package com.expeysi.app.ui.export

import com.expeysi.app.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Сборка типов выгрузки из чекбоксов экрана экспорта: чистая функция без
 * ViewModel и потоков. Долг включается и выключается всеми четырьмя видами
 * сразу — частичные выгрузки долгов не поддерживаются.
 */
class ExportViewModelTest {

    @Test
    fun `все чекбоксы дают все типы операций`() {
        assertEquals(
            setOf(
                TxType.INCOME,
                TxType.EXPENSE,
                TxType.TRANSFER_OUT,
                TxType.TRANSFER_IN,
                TxType.DEBT_LEND,
                TxType.DEBT_BORROW,
                TxType.DEBT_REPAY_IN,
                TxType.DEBT_REPAY_OUT,
            ),
            exportTypes(includeIncome = true, includeExpense = true, includeTransfers = true, includeDebts = true),
        )
    }

    @Test
    fun `выключенные чекбоксы убирают свои типы`() {
        assertEquals(setOf(TxType.INCOME), exportTypes(true, false, false, false))
        assertEquals(setOf(TxType.EXPENSE), exportTypes(false, true, false, false))
        assertEquals(
            setOf(TxType.TRANSFER_OUT, TxType.TRANSFER_IN),
            exportTypes(false, false, true, false),
        )
        assertEquals(
            setOf(TxType.DEBT_LEND, TxType.DEBT_BORROW, TxType.DEBT_REPAY_IN, TxType.DEBT_REPAY_OUT),
            exportTypes(false, false, false, true),
        )
    }

    @Test
    fun `без чекбоксов выгрузка пуста и не запускается`() {
        assertEquals(emptySet<TxType>(), exportTypes(false, false, false, false))
    }
}

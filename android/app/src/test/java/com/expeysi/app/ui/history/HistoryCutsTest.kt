package com.expeysi.app.ui.history

import com.expeysi.app.domain.AggEntry
import com.expeysi.app.domain.Aggregates
import com.expeysi.app.domain.DebtWriteOffs
import com.expeysi.app.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Суммы строк разрезок Истории на псевдо-строках списания: обе стороны
 * списания одной валюты сходятся в одну строку, и ни одна не должна теряться.
 */
class HistoryCutsTest {

    private fun writeOffEntry(type: TxType, amountMinor: Long) = AggEntry(
        categoryId = DebtWriteOffs.CATEGORY_ID,
        accountId = DebtWriteOffs.CATEGORY_ID,
        type = type,
        amountMinor = amountMinor,
    )

    /* ------------------- Две стороны списания в одном периоде ------------------- */

    @Test
    fun `плюсовое и минусовое списание периода сходятся в одну строку обеих разрезок`() {
        // Строится так же, как в HistoryViewModel: списание в статистике —
        // плюсовая запись дохода или минусовая расхода без разбивки.
        val entries = listOf(
            writeOffEntry(TxType.INCOME, 50_000),
            writeOffEntry(TxType.EXPENSE, 30_000),
        )
        val category = Aggregates.byCategory(entries).single()
        val account = Aggregates.byAccount(entries).single()

        assertEquals(50_000L, category.incomeMinor)
        assertEquals(30_000L, category.expenseMinor)
        assertEquals(50_000L, account.incomeMinor)
        assertEquals(30_000L, account.expenseMinor)

        // Обе разрезки показывают непустую сторону; при обеих непустых —
        // расход, одинаково в категориях и счетах.
        assertEquals(
            writeOffRowAmountMinor(false, category.incomeMinor, category.expenseMinor),
            writeOffRowAmountMinor(false, account.incomeMinor, account.expenseMinor),
        )
        assertEquals(30_000L, writeOffRowAmountMinor(false, 50_000L, 30_000L))
    }

    @Test
    fun `только плюсовое списание - доходная сторона не теряется`() {
        // Прежнее выражение «расход, иначе доход» для псевдо-«счёта» уже
        // показывало доход; закрепляем у общей с категориями функции.
        val entries = listOf(writeOffEntry(TxType.INCOME, 50_000))
        val account = Aggregates.byAccount(entries).single()

        assertEquals(50_000L, writeOffRowAmountMinor(false, account.incomeMinor, account.expenseMinor))
    }

    @Test
    fun `фильтр доходов берёт доходную сторону списания`() {
        assertEquals(50_000L, writeOffRowAmountMinor(true, 50_000L, 30_000L))
        assertEquals(70_000L, writeOffRowAmountMinor(true, 70_000L, 0L))
    }

    @Test
    fun `пустая строка списания - ноль`() {
        assertEquals(0L, writeOffRowAmountMinor(false, 0L, 0L))
    }
}

package com.expeysi.app.ui.debts

import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtCurrencySummary
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CounterpartySummaryTest {

    private fun openSummary(code: String, balanceMinor: Long): DebtCurrencySummary = DebtCurrencySummary(
        currencyCode = code,
        balanceMinor = balanceMinor,
        lentMinor = 0L,
        repaidInMinor = 0L,
        borrowedMinor = 0L,
        repaidOutMinor = 0L,
        closingOp = null,
    )

    /** Закрытая валюта: сторону задаёт знак последней обнулившей остаток операции. */
    private fun settledSummary(code: String, closingKind: DebtOpKind): DebtCurrencySummary = openSummary(code, 0L).copy(
        closingOp = DebtOp(
            id = "close-$code",
            isAdjustment = false,
            date = 0L,
            updatedAt = 0L,
            currencyCode = code,
            kind = closingKind,
            deltaMinor = when (closingKind) {
                DebtOpKind.REPAY_IN -> -100L
                DebtOpKind.REPAY_OUT -> 100L
                else -> error("unexpected closing kind: $closingKind")
            },
            note = "",
        ),
    )

    /* ----------------------------- Группы по направлениям ---------------------------- */

    @Test
    fun `пустая сводка не даёт карточек`() {
        assertTrue(debtSummaryGroups(emptyList()).isEmpty())
    }

    @Test
    fun `одна валюта одного направления - одна карточка`() {
        val groups = debtSummaryGroups(listOf(openSummary("RUB", 100_000L)))

        assertEquals(1, groups.size)
        val group = groups.single()
        assertTrue(group.owedToMe)
        assertEquals(listOf("RUB"), group.open.map { it.currencyCode })
        assertTrue(group.settled.isEmpty())
    }

    @Test
    fun `несколько валют одного направления остаются в одной карточке`() {
        val summaries = listOf(
            openSummary("RUB", 100_000L),
            openSummary("USD", 500L),
            openSummary("VND", 50_000L),
        )

        val groups = debtSummaryGroups(summaries)

        assertEquals(1, groups.size)
        val group = groups.single()
        assertTrue(group.owedToMe)
        assertEquals(listOf("RUB", "USD", "VND"), group.open.map { it.currencyCode })
        assertTrue(group.settled.isEmpty())
    }

    @Test
    fun `взаимные долги дают две карточки - я должен и мне должны`() {
        val summaries = listOf(
            openSummary("USD", -990L),
            openSummary("RUB", 100_000L),
        )

        val groups = debtSummaryGroups(summaries)

        assertEquals(2, groups.size)
        assertFalse(groups[0].owedToMe)
        assertEquals(listOf("USD"), groups[0].open.map { it.currencyCode })
        assertTrue(groups[1].owedToMe)
        assertEquals(listOf("RUB"), groups[1].open.map { it.currencyCode })
    }

    @Test
    fun `закрытые валюты раскладываются по направлению закрытия`() {
        // RUB закрыт полученным погашением (долг был передо мной), VND —
        // отправленным (долг был мой).
        val summaries = listOf(
            settledSummary("VND", DebtOpKind.REPAY_OUT),
            settledSummary("RUB", DebtOpKind.REPAY_IN),
        )

        val groups = debtSummaryGroups(summaries)

        assertEquals(2, groups.size)
        assertFalse(groups[0].owedToMe)
        assertEquals(listOf("VND"), groups[0].settled.map { it.currencyCode })
        assertTrue(groups[1].owedToMe)
        assertEquals(listOf("RUB"), groups[1].settled.map { it.currencyCode })
    }

    @Test
    fun `закрытые списанием валюты раскладываются по знаку закрывающей дельты`() {
        // Списание с отрицательной дельтой закрывало положительный остаток
        // («мне должны»), с положительной — отрицательный («я должен»).
        fun writtenOff(code: String, delta: Long) = openSummary(code, 0L).copy(
            closingOp = DebtOp(
                id = "write-off-$code",
                isAdjustment = true,
                date = 0L,
                updatedAt = 0L,
                currencyCode = code,
                kind = DebtOpKind.WRITE_OFF,
                deltaMinor = delta,
                note = "",
            ),
        )
        val groups = debtSummaryGroups(
            listOf(
                writtenOff("RUB", -100L),
                writtenOff("VND", 100L),
            ),
        )

        assertEquals(2, groups.size)
        assertFalse(groups[0].owedToMe)
        assertEquals(listOf("VND"), groups[0].settled.map { it.currencyCode })
        assertTrue(groups[1].owedToMe)
        assertEquals(listOf("RUB"), groups[1].settled.map { it.currencyCode })
    }

    @Test
    fun `карточки с открытым долгом идут раньше закрытых`() {
        val summaries = listOf(
            settledSummary("VND", DebtOpKind.REPAY_OUT),
            openSummary("RUB", 100_000L),
        )

        val groups = debtSummaryGroups(summaries)

        assertEquals(2, groups.size)
        assertTrue(groups[0].owedToMe)
        assertEquals(listOf("RUB"), groups[0].open.map { it.currencyCode })
        assertTrue(groups[0].settled.isEmpty())
        assertFalse(groups[1].owedToMe)
        assertTrue(groups[1].open.isEmpty())
        assertEquals(listOf("VND"), groups[1].settled.map { it.currencyCode })
    }

    @Test
    fun `смешанные открытые и закрытые валюты остаются в своих карточках`() {
        val summaries = listOf(
            openSummary("RUB", 100_000L),
            settledSummary("EUR", DebtOpKind.REPAY_IN),
            openSummary("USD", -990L),
            settledSummary("VND", DebtOpKind.REPAY_OUT),
        )

        val groups = debtSummaryGroups(summaries)

        assertEquals(2, groups.size)
        assertFalse(groups[0].owedToMe)
        assertEquals(listOf("USD"), groups[0].open.map { it.currencyCode })
        assertEquals(listOf("VND"), groups[0].settled.map { it.currencyCode })
        assertTrue(groups[1].owedToMe)
        assertEquals(listOf("RUB"), groups[1].open.map { it.currencyCode })
        assertEquals(listOf("EUR"), groups[1].settled.map { it.currencyCode })
    }

    /* ------------------------------- Срочность срока ------------------------------- */

    @Test
    fun `срочность срока - сегодня завтра просрочен обычный`() {
        val today = LocalDate.of(2026, 12, 22)

        assertEquals(DueUrgency.Overdue, dueUrgency(today.minusDays(1), today))
        assertEquals(DueUrgency.Today, dueUrgency(today, today))
        assertEquals(DueUrgency.Tomorrow, dueUrgency(today.plusDays(1), today))
        assertEquals(DueUrgency.Normal, dueUrgency(today.plusDays(2), today))
    }
}

package com.expeysi.app.ui.debts

import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.common.CashFlow
import com.expeysi.app.ui.common.cashFlow
import com.expeysi.app.ui.common.debtSecondaryMagnitude
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtCurrencySummary
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtDueStatus
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtPairDue
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.closedDaysDelta
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.dueStatus
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.fold
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.repayProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CounterpartyDebtHistoryTest {

    private val zone = ZoneId.of("Europe/Moscow")

    /** «Сегодня» свёртки: 2026-11-17. */
    private val today: LocalDate = LocalDate.of(2026, 11, 17)

    /** Дата в millis: «день N от 2026-11-17 (минус — раньше) в час:минуту». */
    private fun at(day: Long, hour: Int = 12, minute: Int = 0): Long = today.plusDays(day).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    /** Локальная дата операции из millis — так статус срока получает дату из записи. */
    private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    private fun op(
        id: String,
        date: Long,
        kind: DebtOpKind,
        deltaMinor: Long,
        currency: String = "RUB",
        dueDate: Long? = null,
    ) = DebtOp(
        id = id,
        isAdjustment = kind == DebtOpKind.WRITE_OFF || kind == DebtOpKind.OPENING_BALANCE,
        date = date,
        updatedAt = date,
        currencyCode = currency,
        kind = kind,
        deltaMinor = deltaMinor,
        note = "",
        dueDate = dueDate,
    )

    @Test
    fun `денежные операции сохраняют тип и направление потока по счёту`() {
        val cases = listOf(
            Triple(DebtOpKind.LEND, TxType.DEBT_LEND, CashFlow.OUT),
            Triple(DebtOpKind.BORROW, TxType.DEBT_BORROW, CashFlow.IN),
            Triple(DebtOpKind.REPAY_IN, TxType.DEBT_REPAY_IN, CashFlow.IN),
            Triple(DebtOpKind.REPAY_OUT, TxType.DEBT_REPAY_OUT, CashFlow.OUT),
        )
        for ((kind, type, flow) in cases) {
            assertEquals(kind, CounterpartyDebtHistory.debtKindOf(type))
            assertEquals(type, kind.transactionType)
            assertEquals(flow, kind.transactionType?.cashFlow())
        }
    }

    @Test
    fun `списание и начальный остаток не двигают деньги`() {
        assertNull(DebtOpKind.WRITE_OFF.transactionType)
        assertNull(DebtOpKind.OPENING_BALANCE.transactionType)
    }

    /* ----------------------------- Ход погашения ----------------------------- */

    @Test
    fun `погашений нет - прогресс скрыт`() {
        val foldResult = fold(
            listOf(op("lend", at(0), DebtOpKind.LEND, 100_000)),
            today,
            zone,
        )
        assertNull(repayProgress(foldResult.summaries.single()))
    }

    @Test
    fun `мне должны - прогресс по полученным погашениям`() {
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -30_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        assertEquals(0.3f, repayProgress(foldResult.summaries.single())!!, 1e-6f)
    }

    @Test
    fun `я должен - прогресс по отправленным погашениям`() {
        val foldResult = fold(
            listOf(
                op("repay-out", at(1), DebtOpKind.REPAY_OUT, 40_000),
                op("borrow", at(0), DebtOpKind.BORROW, -100_000),
            ),
            today,
            zone,
        )
        assertEquals(0.4f, repayProgress(foldResult.summaries.single())!!, 1e-6f)
    }

    @Test
    fun `списание не идёт в зачёт прогресса`() {
        val foldResult = fold(
            listOf(
                op("write-off", at(1), DebtOpKind.WRITE_OFF, 40_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        // Остаток ещё открыт, а погашений деньгами не было: бара нет.
        assertNull(repayProgress(foldResult.summaries.single()))
    }

    @Test
    fun `начальный остаток без погашений - прогресс скрыт`() {
        val foldResult = fold(
            listOf(op("opening", at(0), DebtOpKind.OPENING_BALANCE, -80_000)),
            today,
            zone,
        )
        assertNull(repayProgress(foldResult.summaries.single()))
    }

    @Test
    fun `переплата переносит сторону - прогресс считается по новой стороне`() {
        // Должны мне 50 000, вернули 70 000: остаток — 20 000 моего долга,
        // погашений «от меня» не было — бара нет.
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -70_000),
                op("lend", at(0), DebtOpKind.LEND, 50_000),
            ),
            today,
            zone,
        )
        assertEquals(-20_000L, foldResult.summaries.single().balanceMinor)
        assertNull(repayProgress(foldResult.summaries.single()))
    }

    @Test
    fun `закрытая пара - прогресс скрыт`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -100_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        assertNull(repayProgress(foldResult.summaries.single()))
    }

    @Test
    fun `доля укладывается в ноль-единицу на непропорциональной сводке`() {
        // Вручную собранная сводка с переплатой относительно остатка:
        // доля всё равно остаётся в 0..1.
        val summary = DebtCurrencySummary(
            currencyCode = "RUB",
            balanceMinor = 1L,
            lentMinor = 0L,
            repaidInMinor = 100L,
            borrowedMinor = 0L,
            repaidOutMinor = 0L,
            closingOp = null,
        )
        assertEquals(100f / 101f, repayProgress(summary)!!, 1e-6f)
    }

    /* --------------------------- Ближайший срок пары -------------------------- */

    @Test
    fun `ближайший срок пары - самое раннее открытое`() {
        val foldResult = fold(
            listOf(
                op("lend-2", at(0), DebtOpKind.LEND, 30_000, dueDate = at(10, 0, 0)),
                op("lend-1", at(-2), DebtOpKind.LEND, 70_000, dueDate = at(5, 0, 0)),
                op("repay", at(1), DebtOpKind.REPAY_IN, -10_000),
            ),
            today,
            zone,
        )
        assertEquals(
            DebtPairDue(dueDate = at(5, 0, 0), overdueDays = 0),
            foldResult.summaries.single().pairDue,
        )
    }

    @Test
    fun `просроченный срок несёт число дней просрочки`() {
        val foldResult = fold(
            listOf(op("lend", at(-6), DebtOpKind.LEND, 100_000, dueDate = at(-4, 0, 0))),
            today,
            zone,
        )
        assertEquals(
            DebtPairDue(dueDate = at(-4, 0, 0), overdueDays = 4),
            foldResult.summaries.single().pairDue,
        )
    }

    @Test
    fun `сроков нет - в сводке его нет`() {
        val foldResult = fold(
            listOf(op("lend", at(0), DebtOpKind.LEND, 100_000)),
            today,
            zone,
        )
        assertNull(foldResult.summaries.single().pairDue)
    }

    @Test
    fun `закрытая пара - срока в сводке нет`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -100_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000, dueDate = at(5, 0, 0)),
            ),
            today,
            zone,
        )
        assertNull(foldResult.summaries.single().pairDue)
    }

    @Test
    fun `сроки погашений в пару не попадают`() {
        // Срок стоит только у выданного и взятого долга: погашение
        // даже с датой срока пару не выдвигает.
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -10_000, dueDate = at(-1, 0, 0)),
                op("lend", at(0), DebtOpKind.LEND, 50_000),
            ),
            today,
            zone,
        )
        assertNull(foldResult.summaries.single().pairDue)
    }

    @Test
    fun `закрытие долга сбрасывает срок прошлого цикла`() {
        // Старый долг закрыт, новый открыт без срока: дата прошлого цикла
        // не должна переходить на новый долг.
        val foldResult = fold(
            listOf(
                op("lend-old", at(-10), DebtOpKind.LEND, 100_000, dueDate = at(-5, 0, 0)),
                op("repay-old", at(-4), DebtOpKind.REPAY_IN, -100_000),
                op("borrow-new", at(-1), DebtOpKind.BORROW, -50_000),
            ),
            today,
            zone,
        )
        val summary = foldResult.summaries.single()
        assertEquals(-50_000L, summary.balanceMinor)
        assertNull(summary.pairDue)
    }

    @Test
    fun `новый цикл показывает только свой срок`() {
        // Старый срок был бы более ранним и просроченным; новый срок — свежий.
        val foldResult = fold(
            listOf(
                op("lend-old", at(-10), DebtOpKind.LEND, 100_000, dueDate = at(-8, 0, 0)),
                op("repay-old", at(-9), DebtOpKind.REPAY_IN, -100_000),
                op("lend-new", at(-1), DebtOpKind.LEND, 50_000, dueDate = at(7, 0, 0)),
            ),
            today,
            zone,
        )
        assertEquals(
            DebtPairDue(dueDate = at(7, 0, 0), overdueDays = 0),
            foldResult.summaries.single().pairDue,
        )
    }

    @Test
    fun `в новом цикле берётся самый ранний срок`() {
        val foldResult = fold(
            listOf(
                op("lend-old", at(-10), DebtOpKind.LEND, 100_000, dueDate = at(-8, 0, 0)),
                op("repay-old", at(-9), DebtOpKind.REPAY_IN, -100_000),
                op("borrow-new-1", at(-2), DebtOpKind.BORROW, -30_000, dueDate = at(6, 0, 0)),
                op("borrow-new-2", at(-1), DebtOpKind.BORROW, -20_000, dueDate = at(3, 0, 0)),
            ),
            today,
            zone,
        )
        assertEquals(
            DebtPairDue(dueDate = at(3, 0, 0), overdueDays = 0),
            foldResult.summaries.single().pairDue,
        )
    }

    @Test
    fun `перепогашение сбрасывает срок прежнего направления`() {
        // Долг закрыт переплатой без прохождения через ноль: старый срок
        // не должен оставаться у нового остатка в обратную сторону.
        val foldResult = fold(
            listOf(
                op("lend-old", at(-10), DebtOpKind.LEND, 100_000, dueDate = at(-5, 0, 0)),
                op("repay-over", at(-4), DebtOpKind.REPAY_IN, -150_000),
            ),
            today,
            zone,
        )
        val summary = foldResult.summaries.single()
        assertEquals(-50_000L, summary.balanceMinor)
        assertNull(summary.pairDue)
    }

    @Test
    fun `срок операции, перевернувшей остаток, становится сроком нового направления`() {
        val foldResult = fold(
            listOf(
                op("lend-old", at(-10), DebtOpKind.LEND, 100_000, dueDate = at(-5, 0, 0)),
                op("borrow-new", at(-1), DebtOpKind.BORROW, -150_000, dueDate = at(4, 0, 0)),
            ),
            today,
            zone,
        )
        assertEquals(
            DebtPairDue(dueDate = at(4, 0, 0), overdueDays = 0),
            foldResult.summaries.single().pairDue,
        )
    }

    @Test
    fun `встречная операция без смены знака не задаёт срок чужой стороне`() {
        // Остаток остаётся отрицательным («я должен»), поэтому срок выданного
        // встречного займа к текущему долгу не применяется.
        val foldResult = fold(
            listOf(
                op("borrow", at(-2), DebtOpKind.BORROW, -100_000, dueDate = at(5, 0, 0)),
                op("lend", at(-1), DebtOpKind.LEND, 30_000, dueDate = at(2, 0, 0)),
            ),
            today,
            zone,
        )
        assertEquals(-70_000L, foldResult.summaries.single().balanceMinor)
        assertEquals(
            DebtPairDue(dueDate = at(5, 0, 0), overdueDays = 0),
            foldResult.summaries.single().pairDue,
        )
    }

    @Test
    fun `полное списание закрывает срок`() {
        val foldResult = fold(
            listOf(
                op("lend", at(-2), DebtOpKind.LEND, 100_000, dueDate = at(5, 0, 0)),
                op("write-off", at(-1), DebtOpKind.WRITE_OFF, -100_000),
            ),
            today,
            zone,
        )
        assertNull(foldResult.summaries.single().pairDue)
    }

    @Test
    fun `история закрытого цикла берёт дату закрытия своего цикла`() {
        val foldResult = fold(
            listOf(
                op("lend-1", at(-10), DebtOpKind.LEND, 100_000, dueDate = at(-4, 0, 0)),
                op("repay-1", at(-6), DebtOpKind.REPAY_IN, -100_000),
                op("lend-2", at(-5), DebtOpKind.LEND, 100_000, dueDate = at(-3, 0, 0)),
                op("repay-2", at(-1), DebtOpKind.REPAY_IN, -100_000),
            ),
            today,
            zone,
        )
        val statusByOp = foldResult.rows.associate { it.op.id to it.dueStatus }

        // Цикл 1 закрыт на 2 дня раньше срока, цикл 2 — на 2 дня позже;
        // последняя дата закрытия не должна переписывать статус старого цикла.
        assertEquals(DebtDueStatus.Closed(-2), statusByOp["lend-1"])
        assertEquals(DebtDueStatus.Closed(2), statusByOp["lend-2"])
    }

    @Test
    fun `частичное погашение нового цикла сохраняет его срок`() {
        val foldResult = fold(
            listOf(
                op("lend-old", at(-10), DebtOpKind.LEND, 100_000, dueDate = at(-8, 0, 0)),
                op("repay-old", at(-9), DebtOpKind.REPAY_IN, -100_000),
                op("lend-new", at(-2), DebtOpKind.LEND, 100_000, dueDate = at(4, 0, 0)),
                op("repay-part", at(-1), DebtOpKind.REPAY_IN, -40_000),
            ),
            today,
            zone,
        )
        assertEquals(
            DebtPairDue(dueDate = at(4, 0, 0), overdueDays = 0),
            foldResult.summaries.single().pairDue,
        )
    }

    /* ----------------------------- Бегущий остаток ---------------------------- */

    @Test
    fun `бегущий остаток складывается по хронологии и показывается от нового к старому`() {
        // 100 000 -> 50 000 -> 0 в хронологии, в списке наоборот.
        val foldResult = fold(
            listOf(
                op("repay-2", at(0, 18), DebtOpKind.REPAY_IN, -50_000),
                op("repay-1", at(0, 10), DebtOpKind.REPAY_IN, -50_000),
                op("lend", at(-1), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        assertEquals(listOf("repay-2", "repay-1", "lend"), foldResult.rows.map { it.op.id })
        assertEquals(listOf(0L, 50_000L, 100_000L), foldResult.rows.map { it.runningBalanceMinor })
    }

    @Test
    fun `частичное и полное погашение двух займов не меняет долг в другой валюте`() {
        val loans = listOf(
            op("rub-first", at(-4), DebtOpKind.BORROW, -10_000),
            op("vnd", at(-3), DebtOpKind.BORROW, -150_000, currency = "VND"),
            op("rub-second", at(-2), DebtOpKind.BORROW, -5_000),
        )
        val partial = loans + op("partial", at(-1), DebtOpKind.REPAY_OUT, 12_000)
        val full = partial + op("full", at(0), DebtOpKind.REPAY_OUT, 3_000)

        fun balances(ops: List<DebtOp>) = fold(ops, today, zone).summaries.associate { it.currencyCode to it.balanceMinor }

        assertEquals(mapOf("RUB" to -15_000L, "VND" to -150_000L), balances(loans))
        assertEquals(mapOf("RUB" to -3_000L, "VND" to -150_000L), balances(partial))
        assertEquals(mapOf("RUB" to 0L, "VND" to -150_000L), balances(full))
    }

    @Test
    fun `бегущий остаток ведётся по каждой валюте отдельно`() {
        val foldResult = fold(
            listOf(
                op("lend-rub", at(-2), DebtOpKind.LEND, 100_000, currency = "RUB"),
                op("lend-usd", at(-1), DebtOpKind.LEND, 5_000, currency = "USD"),
                op("repay-usd", at(0), DebtOpKind.REPAY_IN, -3_000, currency = "USD"),
            ),
            today,
            zone,
        )

        assertEquals(
            mapOf(
                "repay-usd" to 2_000L,
                "lend-usd" to 5_000L,
                "lend-rub" to 100_000L,
            ),
            foldResult.rows.associate { it.op.id to it.runningBalanceMinor },
        )
    }

    @Test
    fun `начальный остаток задаёт остаток, списание уменьшает`() {
        val foldResult = fold(
            listOf(
                op("write-off", at(0), DebtOpKind.WRITE_OFF, 70_000),
                op("borrow", at(-1), DebtOpKind.BORROW, -20_000),
                op("opening", at(-3), DebtOpKind.OPENING_BALANCE, -50_000),
            ),
            today,
            zone,
        )

        // Хронология: -50 000 -> -70 000 -> 0 (долг мой, списание его закрывает).
        assertEquals(
            listOf(0L, -70_000L, -50_000L),
            foldResult.rows.map { it.runningBalanceMinor },
        )
    }

    /* ------------------------- Линия бегущего остатка ------------------------- */

    @Test
    fun `остаток выдачи положительный без плюса при исходящем потоке`() {
        val row = fold(listOf(op("lend", at(0), DebtOpKind.LEND, 50_000)), today, zone).rows.single()
        assertEquals(CashFlow.OUT, row.op.kind.transactionType?.cashFlow())
        assertEquals(50_000L, row.runningBalanceMinor)
        assertEquals("500\u00A0VND", debtSecondaryMagnitude(row.runningBalanceMinor, "VND", "₫"))
    }

    @Test
    fun `погашение обнуляет долг и сохраняет знаки обоих потоков`() {
        val result = fold(
            listOf(
                op("borrow", at(-1), DebtOpKind.BORROW, -50_000),
                op("repay", at(0), DebtOpKind.REPAY_OUT, 50_000),
            ),
            today,
            zone,
        )
        val rows = result.rows.associateBy { it.op.id }
        val borrow = rows.getValue("borrow")
        val repay = rows.getValue("repay")
        assertEquals(CashFlow.IN, borrow.op.kind.transactionType?.cashFlow())
        assertEquals(-50_000L, borrow.runningBalanceMinor)
        assertEquals("500\u00A0₽", debtSecondaryMagnitude(borrow.runningBalanceMinor, "RUB", "₽"))
        assertEquals(CashFlow.OUT, repay.op.kind.transactionType?.cashFlow())
        assertEquals(0L, repay.runningBalanceMinor)
        assertEquals("0\u00A0₽", debtSecondaryMagnitude(repay.runningBalanceMinor, "RUB", "₽"))
    }

    /* ------------------------------ Дата закрытия ----------------------------- */

    @Test
    fun `операции с одним моментом выстраиваются детерминированно`() {
        // Порядок свёртки закреплён (дата, updatedAt, id): как бы операции
        // ни въехали из синка в разном порядке, история и бегущий остаток
        // получаются одни. Здесь updatedAt различает, кто был раньше.
        val sameMoment = at(0, 12)
        val opening = op("opening", sameMoment, DebtOpKind.OPENING_BALANCE, 50_000)
        val writeOff = op("write-off", sameMoment, DebtOpKind.WRITE_OFF, -20_000)
            .copy(updatedAt = sameMoment + 1)

        assertEquals(
            fold(listOf(writeOff, opening), today, zone).rows.map { it.op.id },
            fold(listOf(opening, writeOff), today, zone).rows.map { it.op.id },
        )
        // От нового к старому: списание (позже по updatedAt) — первым.
        val rows = fold(listOf(writeOff, opening), today, zone).rows
        assertEquals(listOf("write-off", "opening"), rows.map { it.op.id })
        assertEquals(listOf(30_000L, 50_000L), rows.map { it.runningBalanceMinor })
    }

    @Test
    fun `при равном времени и равном updatedAt порядок решает id`() {
        // Одна и та же дата и метка правки: запасной ключ — идентификатор.
        val sameMoment = at(1, 9)
        val first = op("adjust-a", sameMoment, DebtOpKind.WRITE_OFF, 30_000)
        val second = op("adjust-b", sameMoment, DebtOpKind.WRITE_OFF, 10_000)

        assertEquals(
            fold(listOf(second, first), today, zone).rows.map { it.op.id },
            fold(listOf(first, second), today, zone).rows.map { it.op.id },
        )
        assertEquals(listOf("adjust-b", "adjust-a"), fold(listOf(second, first), today, zone).rows.map { it.op.id })
    }

    @Test
    fun `полное погашение задаёт дату закрытия`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -100_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        val summary = foldResult.summaries.single()
        assertEquals(0L, summary.balanceMinor)
        assertEquals(at(2), summary.closingDate)
        assertEquals("repay", summary.closingOp?.id)
        assertEquals(at(2), foldResult.closingDate)
        assertEquals(at(0), foldResult.firstDate)
        assertEquals(100_000L, summary.lentMinor)
        assertEquals(100_000L, summary.repaidInMinor)
        assertEquals(0L, summary.borrowedMinor)
        assertEquals(0L, summary.repaidOutMinor)
    }

    @Test
    fun `частичное погашение не задаёт дату закрытия`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -50_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        val summary = foldResult.summaries.single()
        assertEquals(50_000L, summary.balanceMinor)
        assertNull(summary.closingOp)
        assertNull(summary.closingDate)
        assertNull(foldResult.closingDate)
    }

    @Test
    fun `повторное закрытие берёт последнюю обнулившую операцию`() {
        val foldResult = fold(
            listOf(
                // Я должен: погашение отправлено — деньги ушли, вклад в остаток плюс.
                op("settle-2", at(4), DebtOpKind.REPAY_OUT, 10_000),
                op("borrow", at(3), DebtOpKind.BORROW, -10_000),
                // Мне должны: полученное погашение — деньги пришли, вклад минус.
                op("settle-1", at(2), DebtOpKind.REPAY_IN, -50_000),
                op("lend", at(0), DebtOpKind.LEND, 50_000),
            ),
            today,
            zone,
        )

        assertEquals(0L, foldResult.summaries.single().balanceMinor)
        assertEquals("settle-2", foldResult.summaries.single().closingOp?.id)
        assertEquals(at(4), foldResult.summaries.single().closingDate)
    }

    @Test
    fun `начальный остаток и списание тоже бывают закрывающей парой`() {
        val foldResult = fold(
            listOf(
                op("write-off", at(1), DebtOpKind.WRITE_OFF, 70_000),
                op("opening", at(0, 9), DebtOpKind.OPENING_BALANCE, -70_000),
            ),
            today,
            zone,
        )

        val summary = foldResult.summaries.single()
        assertEquals(0L, summary.balanceMinor)
        assertEquals("write-off", summary.closingOp?.id)
        assertEquals(at(1), summary.closingDate)
    }

    @Test
    fun `сводки по валютам сортируются по модулю остатка`() {
        val foldResult = fold(
            listOf(
                op("lend-usd", at(-1), DebtOpKind.LEND, 5_000, currency = "USD"),
                op("lend-rub", at(0), DebtOpKind.LEND, 100_000, currency = "RUB"),
            ),
            today,
            zone,
        )

        assertEquals(listOf("RUB", "USD"), foldResult.summaries.map { it.currencyCode })
        assertEquals(listOf(100_000L, 5_000L), foldResult.summaries.map { it.balanceMinor })
    }

    /* ---------------------------- Раньше или позже ---------------------------- */

    @Test
    fun `закрытие в день срока - ноль дней`() {
        val due = LocalDate.of(2026, 11, 10)
        assertEquals(0, closedDaysDelta(closingDate = LocalDate.of(2026, 11, 10), dueDate = due))
    }

    @Test
    fun `закрытие после срока - дни опоздания`() {
        val due = LocalDate.of(2026, 11, 10)
        assertEquals(3, closedDaysDelta(closingDate = LocalDate.of(2026, 11, 13), dueDate = due))
    }

    @Test
    fun `закрытие раньше срока - дни с минусом`() {
        val due = LocalDate.of(2026, 11, 10)
        assertEquals(-5, closedDaysDelta(closingDate = LocalDate.of(2026, 11, 5), dueDate = due))
    }

    @Test
    fun `статус срока закрытого долга берёт дату закрытия`() {
        val status = dueStatus(
            dueDate = LocalDate.of(2026, 11, 10),
            closingDate = LocalDate.of(2026, 11, 13),
            today = today,
        )
        assertEquals(DebtDueStatus.Closed(3), status)
    }

    @Test
    fun `статус срока открытого долга с просрочкой`() {
        val status = dueStatus(
            dueDate = dateOf(at(-4, 0, 0)),
            closingDate = null,
            today = today,
        )
        assertEquals(DebtDueStatus.Open(overdueDays = 4), status)
    }

    @Test
    fun `статус срока открытого долга без просрочки`() {
        val status = dueStatus(
            dueDate = dateOf(at(4, 0, 0)),
            closingDate = null,
            today = today,
        )
        assertEquals(DebtDueStatus.Open(overdueDays = 0), status)
    }

    @Test
    fun `полное закрытие нескольких валют берёт последнее обнуление`() {
        val foldResult = fold(
            listOf(
                op("lend-usd", at(-1), DebtOpKind.LEND, 5_000, currency = "USD"),
                op("repay-usd", at(1), DebtOpKind.REPAY_IN, -5_000, currency = "USD"),
                op("lend-rub", at(0), DebtOpKind.LEND, 100_000, currency = "RUB"),
                op("repay-rub", at(2), DebtOpKind.REPAY_IN, -100_000, currency = "RUB"),
            ),
            today,
            zone,
        )

        assertEquals(at(2), foldResult.closingDate)
        assertEquals(at(-1), foldResult.firstDate)
    }
}

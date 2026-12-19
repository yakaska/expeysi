package com.expeysi.app.ui.debts

import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtDueStatus
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryRow
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistorySign
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtHistoryTone
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtLoanGroup
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOp
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.DebtOpKind
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.closedDaysDelta
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.debtRowSemantics
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.dueStatus
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.fold
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.groupLoans
import com.expeysi.app.ui.debts.CounterpartyDebtHistory.repaymentCovers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
    ) = DebtOp(
        id = id,
        isAdjustment = kind == DebtOpKind.WRITE_OFF || kind == DebtOpKind.OPENING_BALANCE,
        date = date,
        updatedAt = date,
        currencyCode = currency,
        kind = kind,
        deltaMinor = deltaMinor,
        note = "",
    )

    /* ------------------------------- Тон и знак ------------------------------- */

    @Test
    fun `выданный долг - деньги ушли - минус и красный`() {
        val semantics = debtRowSemantics(DebtOpKind.LEND, 50_000)
        assertEquals(DebtHistoryTone.NEGATIVE, semantics.tone)
        assertEquals(DebtHistorySign.MINUS, semantics.sign)
    }

    @Test
    fun `отправленное погашение - деньги ушли - минус и красный`() {
        val semantics = debtRowSemantics(DebtOpKind.REPAY_OUT, 30_000)
        assertEquals(DebtHistoryTone.NEGATIVE, semantics.tone)
        assertEquals(DebtHistorySign.MINUS, semantics.sign)
    }

    @Test
    fun `взятый долг - деньги пришли - плюс и зелёный`() {
        val semantics = debtRowSemantics(DebtOpKind.BORROW, -50_000)
        assertEquals(DebtHistoryTone.POSITIVE, semantics.tone)
        assertEquals(DebtHistorySign.PLUS, semantics.sign)
    }

    @Test
    fun `полученное погашение - деньги пришли - плюс и зелёный`() {
        val semantics = debtRowSemantics(DebtOpKind.REPAY_IN, -30_000)
        assertEquals(DebtHistoryTone.POSITIVE, semantics.tone)
        assertEquals(DebtHistorySign.PLUS, semantics.sign)
    }

    @Test
    fun `списание - наличных нет - нейтрально и без знака`() {
        val semantics = debtRowSemantics(DebtOpKind.WRITE_OFF, 50_000)
        assertEquals(DebtHistoryTone.NEUTRAL, semantics.tone)
        assertNull(semantics.sign)
    }

    @Test
    fun `начальный остаток - наличных нет - нейтрально, знак по вкладу`() {
        assertEquals(
            DebtHistorySign.PLUS,
            debtRowSemantics(DebtOpKind.OPENING_BALANCE, 50_000).sign,
        )
        assertEquals(
            DebtHistorySign.MINUS,
            debtRowSemantics(DebtOpKind.OPENING_BALANCE, -50_000).sign,
        )
        assertEquals(
            DebtHistoryTone.NEUTRAL,
            debtRowSemantics(DebtOpKind.OPENING_BALANCE, 50_000).tone,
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

    /* ------------------------- Остаток операции (FIFO) ------------------------- */

    @Test
    fun `остаток операции после частичного погашения попадает в строку`() {
        // Строки от нового к старому: у погашения остатка нет, у долга — 50 000.
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -50_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        assertEquals(listOf(null, 50_000L), foldResult.rows.map { it.remainingMinor })
        assertEquals(50_000L, foldResult.summaries.single().balanceMinor)
    }

    @Test
    fun `погашение распределяется от старой операции к свежей`() {
        // 80 000 погашения: старому долгу остался 20 000, свежий целый.
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -80_000),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        assertEquals(listOf(null, 50_000L, 20_000L), foldResult.rows.map { it.remainingMinor })
    }

    @Test
    fun `полное погашение обнуляет остаток строки долга`() {
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -100_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        assertEquals(listOf(null, 0L), foldResult.rows.map { it.remainingMinor })
    }

    @Test
    fun `остаток операции аллоцируется по валютам отдельно`() {
        // Погашение 60 000 в рублях не гасит долларовый долг.
        val foldResult = fold(
            listOf(
                op("lend-usd", at(1), DebtOpKind.LEND, 5_000, currency = "USD"),
                op("repay-rub", at(1), DebtOpKind.REPAY_IN, -60_000),
                op("lend-rub", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        assertEquals(
            listOf(null, 5_000L, 40_000L),
            foldResult.rows.map { it.remainingMinor },
        )
    }

    @Test
    fun `погашение со строки гасит строку цели, а не самый старый долг`() {
        // Цель — свежий долг: его «Осталось» уменьшилось, старый целый.
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -30_000).copy(targetId = "lend-2"),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        assertEquals(listOf(null, 20_000L, 100_000L), foldResult.rows.map { it.remainingMinor })
    }

    @Test
    fun `цель без привязки в погашении не трогает строки иначе fifo`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -30_000),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        assertEquals(listOf(null, 50_000L, 70_000L), foldResult.rows.map { it.remainingMinor })
    }

    /* --------------------- Два погашения в одну минуту --------------------- */

    /**
     * Выдали 200 (20 000 коп.) в 12:00, через минуту вернули двумя частями
     * по 100 (10 000 коп.) — обе в одной и той же минуте. Порядок операций
     * с равным временем держат updatedAt и id, поэтому свёртка детерминирована;
     * остаток выдачи обязан свестись к нулю при любом сочетании целей у
     * погашений.
     */

    @Test
    fun `два обычных погашения в одну минуту гасят выдачу - срок закрыт`() {
        val foldResult = fold(
            listOf(
                op("lend", at(0, 12, 0), DebtOpKind.LEND, 20_000).copy(dueDate = at(0, 18, 0)),
                op("repay-1", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
                op("repay-2", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
            ),
            today,
            zone,
        )

        assertEquals(listOf("repay-2", "repay-1", "lend"), foldResult.rows.map { it.op.id })
        assertEquals(listOf(null, null, 0L), foldResult.rows.map { it.remainingMinor })
        assertEquals(listOf(0L, 10_000L, 20_000L), foldResult.rows.map { it.runningBalanceMinor })

        // Статус срока строки выдачи: погашен, закрытие день в день.
        assertEquals(DebtDueStatus.Closed(0), foldResult.rows.last().dueStatus)

        val summary = foldResult.summaries.single()
        assertEquals(0L, summary.balanceMinor)
        assertTrue(summary.isSettled)
        assertEquals("repay-2", summary.closingOp?.id)
        assertEquals(at(0, 12, 1), summary.closingDate)
        assertEquals(at(0, 12, 1), foldResult.closingDate)
        assertEquals(20_000L, summary.lentMinor)
        assertEquals(20_000L, summary.repaidInMinor)
    }

    @Test
    fun `оба погашения с одной целью гасят выдачу до нуля`() {
        val foldResult = fold(
            listOf(
                op("lend", at(0, 12, 0), DebtOpKind.LEND, 20_000),
                op("repay-1", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000).copy(targetId = "lend"),
                op("repay-2", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000).copy(targetId = "lend"),
            ),
            today,
            zone,
        )

        // Пара деньгами закрыта: +20 000 и два по -10 000.
        val summary = foldResult.summaries.single()
        assertEquals(0L, summary.balanceMinor)
        assertTrue(summary.isSettled)
        // Обе возвратные строки ведут к одной выдаче — у неё остался ноль.
        assertEquals(listOf(null, null, 0L), foldResult.rows.map { it.remainingMinor })
    }

    @Test
    fun `смешанные погашения - цель раньше fifo - тоже гасят выдачу`() {
        val foldResult = fold(
            listOf(
                op("lend", at(0, 12, 0), DebtOpKind.LEND, 20_000),
                op("repay-1", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000).copy(targetId = "lend"),
                op("repay-2", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
            ),
            today,
            zone,
        )

        val summary = foldResult.summaries.single()
        assertEquals(0L, summary.balanceMinor)
        assertTrue(summary.isSettled)
        assertEquals(listOf(null, null, 0L), foldResult.rows.map { it.remainingMinor })
    }

    @Test
    fun `смешанные погашения - fifo раньше цели - гасят выдачу`() {
        val foldResult = fold(
            listOf(
                op("lend", at(0, 12, 0), DebtOpKind.LEND, 20_000),
                op("repay-1", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
                op("repay-2", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000).copy(targetId = "lend"),
            ),
            today,
            zone,
        )

        val summary = foldResult.summaries.single()
        assertEquals(0L, summary.balanceMinor)
        assertTrue(summary.isSettled)
        assertEquals(listOf(null, null, 0L), foldResult.rows.map { it.remainingMinor })
    }

    @Test
    fun `обратный порядок ввода даёт ту же историю и аллокацию`() {
        val lend = op("lend", at(0, 12, 0), DebtOpKind.LEND, 20_000)
        val repay1 = op("repay-1", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000)
        val repay2 = op("repay-2", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000)

        val chronological = fold(listOf(lend, repay1, repay2), today, zone)
        val reversedInput = fold(listOf(repay2, repay1, lend), today, zone)

        assertEquals(chronological.rows.map { it.op.id }, reversedInput.rows.map { it.op.id })
        assertEquals(
            chronological.rows.map { it.runningBalanceMinor },
            reversedInput.rows.map { it.runningBalanceMinor },
        )
        assertEquals(chronological.rows.map { it.remainingMinor }, reversedInput.rows.map { it.remainingMinor })
        assertEquals(chronological.summaries, reversedInput.summaries)

        assertEquals(listOf("repay-2", "repay-1", "lend"), reversedInput.rows.map { it.op.id })
        assertEquals(listOf(null, null, 0L), reversedInput.rows.map { it.remainingMinor })
    }

    @Test
    fun `параллельно закрытый долг в другой валюте аллоцируется независимо`() {
        val foldResult = fold(
            listOf(
                op("repay-usd", at(0, 12, 1), DebtOpKind.REPAY_IN, -5_000, currency = "USD"),
                op("lend-usd", at(0, 12, 0), DebtOpKind.LEND, 5_000, currency = "USD"),
                op("repay-rub-2", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
                op("repay-rub-1", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
                op("lend-rub", at(0, 12, 0), DebtOpKind.LEND, 20_000),
            ),
            today,
            zone,
        )

        val remainings = foldResult.rows.associate { it.op.id to it.remainingMinor }
        assertEquals(0L, remainings["lend-rub"])
        assertEquals(0L, remainings["lend-usd"])

        val byCurrency = foldResult.summaries.associateBy { it.currencyCode }
        assertTrue(byCurrency.getValue("RUB").isSettled)
        assertTrue(byCurrency.getValue("USD").isSettled)
        assertEquals("repay-rub-2", byCurrency.getValue("RUB").closingOp?.id)
        assertEquals("repay-usd", byCurrency.getValue("USD").closingOp?.id)
        assertEquals(at(0, 12, 1), foldResult.closingDate)
    }

    @Test
    fun `ранний долг обратной стороны не забирает погашение выдачи`() {
        val foldResult = fold(
            listOf(
                op("borrow", at(-1), DebtOpKind.BORROW, -10_000),
                op("lend", at(0, 12, 0), DebtOpKind.LEND, 20_000),
                op("repay-1", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
                op("repay-2", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
            ),
            today,
            zone,
        )

        val remainings = foldResult.rows.associate { it.op.id to it.remainingMinor }
        assertEquals(0L, remainings["lend"])
        // Погашения идут на выдачу: мой заём с прошлой недели целый.
        assertEquals(10_000L, remainings["borrow"])

        val summary = foldResult.summaries.single()
        assertEquals(-10_000L, summary.balanceMinor)
        assertFalse(summary.isSettled)
        assertNull(summary.closingOp)
        assertEquals(20_000L, summary.lentMinor)
        assertEquals(20_000L, summary.repaidInMinor)
        assertEquals(10_000L, summary.borrowedMinor)
    }

    @Test
    fun `перепогашение двумя частями не уводит остаток выдачи в минус`() {
        val foldResult = fold(
            listOf(
                op("lend", at(0, 12, 0), DebtOpKind.LEND, 20_000),
                op("repay-1", at(0, 12, 1), DebtOpKind.REPAY_IN, -15_000),
                op("repay-2", at(0, 12, 1), DebtOpKind.REPAY_IN, -10_000),
            ),
            today,
            zone,
        )

        // Вернули 25 000 за долг в 20 000: остаток строки в нуле, излишек не в минус.
        val remainings = foldResult.rows.associate { it.op.id to it.remainingMinor }
        assertEquals(0L, remainings["lend"])

        val summary = foldResult.summaries.single()
        assertEquals(-5_000L, summary.balanceMinor)
        assertFalse(summary.isSettled)
        assertEquals(20_000L, summary.lentMinor)
        assertEquals(25_000L, summary.repaidInMinor)
    }

    /* ------------------------- Карточки долгов ------------------------- */

    /** Строка истории из операции: для прямых проверок карточек без свёртки. */
    private fun row(
        op: DebtOp,
        remaining: Long?,
    ): DebtHistoryRow = DebtHistoryRow(
        op = op,
        runningBalanceMinor = 0L,
        dueStatus = null,
        remainingMinor = remaining,
    )

    @Test
    fun `выдача с частичным погашением - открытая карточка с долей погашения`() {
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -60_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val group = result.open.single()
        assertEquals("lend", group.loan.op.id)
        assertEquals(100_000L, group.principalMinor)
        assertEquals(40_000L, group.outstandingMinor)
        assertEquals(0.6, group.progress.toDouble(), 0.0001)
        val entry = group.entries.single()
        assertEquals("repay", entry.row.op.id)
        assertEquals(60_000L, entry.allocatedMinor)
        // Остаток карточки совпадает с остатком строки свёртки: карточки
        // не пересчитывают учёт, а аллоцируют его же правилами.
        assertEquals(foldResult.rows.last().remainingMinor, group.outstandingMinor)
        assertTrue(result.settled.isEmpty())
        assertTrue(result.unmatched.isEmpty())
    }

    @Test
    fun `погашение с целью пристраивается к указанному долгу`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -30_000).copy(targetId = "lend-2"),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val byLoan = result.open.associateBy { it.loan.op.id }
        val target = byLoan.getValue("lend-2")
        assertEquals(20_000L, target.outstandingMinor)
        assertEquals("repay", target.entries.single().row.op.id)
        assertEquals(30_000L, target.entries.single().allocatedMinor)
        // Старый долг цель не тронула: без записей и без долей.
        val other = byLoan.getValue("lend-1")
        assertEquals(100_000L, other.outstandingMinor)
        assertTrue(other.entries.isEmpty())
    }

    @Test
    fun `fifo делит погашение между долгами точными долями`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -120_000),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        // Старый долг закрыт целиком и уходит во вторую секцию.
        val settled = result.settled.single()
        assertEquals("lend-1", settled.loan.op.id)
        assertEquals(100_000L, settled.entries.single().allocatedMinor)
        val open = result.open.single()
        assertEquals("lend-2", open.loan.op.id)
        assertEquals(30_000L, open.outstandingMinor)
        assertEquals(20_000L, open.entries.single().allocatedMinor)
        // Доли сходятся с суммой погашения: ничего не потеряно и не двоится.
        assertEquals(
            120_000L,
            settled.entries.sumOf { it.allocatedMinor } + open.entries.sumOf { it.allocatedMinor },
        )
    }

    @Test
    fun `полностью погашенный долг падает в свёрнутую секцию`() {
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -20_000),
                op("lend", at(0), DebtOpKind.LEND, 20_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val settled = result.settled.single()
        assertEquals("lend", settled.loan.op.id)
        assertTrue(settled.isSettled)
        assertEquals(1f, settled.progress, 0.0001f)
        assertEquals(20_000L, settled.entries.single().allocatedMinor)
        assertTrue(result.open.isEmpty())
        assertTrue(result.unmatched.isEmpty())
    }

    @Test
    fun `перепогашение не двоит сумму и не уводит карточку в минус`() {
        val foldResult = fold(
            listOf(
                op("repay-2", at(1, 12), DebtOpKind.REPAY_IN, -10_000),
                op("repay-1", at(1, 10), DebtOpKind.REPAY_IN, -15_000),
                op("lend", at(0), DebtOpKind.LEND, 20_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val group = result.settled.single()
        assertEquals(0L, group.outstandingMinor)
        // Доли в сумме дают ровно principal — излишек в карточке не дублируется.
        assertEquals(20_000L, group.entries.sumOf { it.allocatedMinor })
        // От свежих к старым: как весь список.
        assertEquals(listOf("repay-2", "repay-1"), group.entries.map { it.row.op.id })
        assertEquals(listOf(5_000L, 15_000L), group.entries.map { it.allocatedMinor })
        assertTrue(result.unmatched.isEmpty())
    }

    @Test
    fun `погашение без доли в долги остаётся строкой вне карточек`() {
        val foldResult = fold(
            listOf(
                // Излишек после полного закрытия выдачи: доли в долги нет.
                op("repay-late", at(2), DebtOpKind.REPAY_IN, -5_000),
                op("repay", at(1), DebtOpKind.REPAY_IN, -20_000),
                op("lend", at(0), DebtOpKind.LEND, 20_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        assertEquals("lend", result.settled.single().loan.op.id)
        assertTrue(result.open.isEmpty())
        assertEquals("repay-late", result.unmatched.single().op.id)
    }

    @Test
    fun `начальный остаток вне карточек, а погашение ему не гасит долги`() {
        val foldResult = fold(
            listOf(
                op("repay", at(0), DebtOpKind.REPAY_IN, -20_000),
                op("opening", at(-3), DebtOpKind.OPENING_BALANCE, 50_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        assertTrue(result.open.isEmpty())
        assertTrue(result.settled.isEmpty())
        // Обе строки видимы, порядок входных строк сохранён.
        assertEquals(listOf("repay", "opening"), result.unmatched.map { it.op.id })
    }

    @Test
    fun `списание пристраивается к долгу и отличимо от погашения`() {
        val foldResult = fold(
            listOf(
                op("write-off", at(1), DebtOpKind.WRITE_OFF, -70_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val group = result.open.single()
        assertEquals(30_000L, group.outstandingMinor)
        val entry = group.entries.single()
        assertEquals(DebtOpKind.WRITE_OFF, entry.row.op.kind)
        assertEquals(70_000L, entry.allocatedMinor)
    }

    @Test
    fun `долг закрыт списанием - карточка в закрытых со списанием`() {
        val foldResult = fold(
            listOf(
                op("write-off", at(1), DebtOpKind.WRITE_OFF, -50_000),
                op("lend", at(0), DebtOpKind.LEND, 50_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        // Долг закрыт списанием, денег за возврат нет: единственная запись —
        // списание. Эта форма отличает пометку «Списано» от зелёного «Погашено».
        val settled = result.settled.single()
        assertEquals("lend", settled.loan.op.id)
        assertTrue(settled.isSettled)
        assertEquals(0L, settled.outstandingMinor)
        val entry = settled.entries.single()
        assertEquals(DebtOpKind.WRITE_OFF, entry.row.op.kind)
        assertEquals(50_000L, entry.allocatedMinor)
        assertEquals(50_000L, settled.principalMinor)
        assertTrue(result.open.isEmpty())
        assertTrue(result.unmatched.isEmpty())
    }

    @Test
    fun `погашение и списание вместе закрывают долг без двойного счёта`() {
        val foldResult = fold(
            listOf(
                op("write-off", at(2), DebtOpKind.WRITE_OFF, -70_000),
                op("repay", at(1), DebtOpKind.REPAY_IN, -30_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val settled = result.settled.single()
        assertEquals("lend", settled.loan.op.id)
        assertTrue(settled.isSettled)
        assertEquals(0L, settled.outstandingMinor)
        // Доли двух записей дают ровно principal: списание не дублирует
        // погашение, излишков и повторов нет.
        assertEquals(listOf("write-off", "repay"), settled.entries.map { it.row.op.id })
        assertEquals(listOf(70_000L, 30_000L), settled.entries.map { it.allocatedMinor })
        assertEquals(100_000L, settled.entries.sumOf { it.allocatedMinor })
        assertTrue(result.unmatched.isEmpty())
    }

    @Test
    fun `заём гасится отправленными погашениями своей стороны`() {
        val foldResult = fold(
            listOf(
                op("repay-out", at(1), DebtOpKind.REPAY_OUT, 30_000),
                op("borrow", at(0), DebtOpKind.BORROW, -50_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val group = result.open.single()
        assertEquals("borrow", group.loan.op.id)
        assertEquals(20_000L, group.outstandingMinor)
        assertEquals(30_000L, group.entries.single().allocatedMinor)
    }

    @Test
    fun `долги разных валют не смешиваются в долях`() {
        val foldResult = fold(
            listOf(
                op("repay-rub", at(2), DebtOpKind.REPAY_IN, -60_000),
                op("lend-usd", at(1), DebtOpKind.LEND, 5_000, currency = "USD"),
                op("lend-rub", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val byLoan = result.open.associateBy { it.loan.op.id }
        val rub = byLoan.getValue("lend-rub")
        assertEquals(40_000L, rub.outstandingMinor)
        assertEquals(60_000L, rub.entries.single().allocatedMinor)
        // Долларовый долг аллоцируется независимо: без записей и целым.
        val usd = byLoan.getValue("lend-usd")
        assertEquals(5_000L, usd.outstandingMinor)
        assertTrue(usd.entries.isEmpty())
    }

    @Test
    fun `входной порядок строк сохраняется в открытых карточках`() {
        val foldResult = fold(
            listOf(
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        assertEquals(foldResult.rows.map { it.op.id }, result.open.map { it.loan.op.id })
        assertEquals(listOf("lend-2", "lend-1"), result.open.map { it.loan.op.id })
    }

    @Test
    fun `прогресс считает погашенную долю и не выходит за пределы`() {
        val lend = op("lend", at(0), DebtOpKind.LEND, 100_000)

        assertEquals(
            0.6,
            DebtLoanGroup(
                loan = row(lend, remaining = 40_000L),
                principalMinor = 100_000L,
                outstandingMinor = 40_000L,
                entries = emptyList(),
            ).progress.toDouble(),
            0.0001,
        )
        // Погашенный целиком и пустая сумма — ровно единица.
        val full = DebtLoanGroup(
            loan = row(lend, null),
            principalMinor = 100_000L,
            outstandingMinor = 0L,
            entries = emptyList(),
        )
        assertTrue(full.progress == 1f)
        val emptyPrincipal = DebtLoanGroup(
            loan = row(lend, null),
            principalMinor = 0L,
            outstandingMinor = 0L,
            entries = emptyList(),
        )
        assertTrue(emptyPrincipal.progress == 1f)
        // Защита: остаток больше principal не уводит прогресс ниже нуля.
        val inverted = DebtLoanGroup(
            loan = row(lend, null),
            principalMinor = 10L,
            outstandingMinor = 50L,
            entries = emptyList(),
        )
        assertTrue(inverted.progress == 0f)
    }

    /* -------------- Нераспределённые излишки (residuals) -------------- */

    /**
     * Излишек — часть погашения или списания, которой не досталось ни одному
     * долгу пары «контрагент × валюта», включая начальные остатки. Договор:
     * каждый излишек виден ровно один раз — у записи без карточных долей вся
     * сумма и так в unmatched, у записи с долями излишек попадает в residuals
     * с точной суммой; доли с излишком всегда сходятся с суммой записи.
     */

    @Test
    fun `точное закрытие не оставляет излишка`() {
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -100_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val settled = result.settled.single()
        assertEquals(100_000L, settled.entries.single().allocatedMinor)
        assertTrue(result.residuals.isEmpty())
        assertTrue(result.unmatched.isEmpty())
        assertTrue(settled.isSettled)
        assertEquals(0L, foldResult.summaries.single().balanceMinor)
    }

    @Test
    fun `переплата внутри закрывшего платежа видна излишком`() {
        // Долг 10 000, платёж 10 025: карточка закрыта долей 10 000,
        // излишек 25 — единственный и с точной суммой.
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -10_025),
                op("lend", at(0), DebtOpKind.LEND, 10_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val residual = result.residuals.single()
        assertEquals("repay", residual.row.op.id)
        assertEquals(25L, residual.unallocatedMinor)
        // Доля внутри карточки и излишек сходятся с суммой платежа.
        assertEquals(10_000L, result.settled.single().entries.single().allocatedMinor)
        assertEquals(
            10_025L,
            result.settled.single().entries.sumOf { it.allocatedMinor } + residual.unallocatedMinor,
        )
        // Нетто-остаток пары прослеживается: платёж перелил через закрытие.
        assertEquals(-25L, foldResult.summaries.single().balanceMinor)
    }

    @Test
    fun `разделённый между долгами платёж с излишком виден ровно один раз`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -160_000),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        // Доли: FIFO от старых долгов — старый закрыт долей 100 000,
        // свежий — долей 50 000, оба идут в settled: излишек не оставляет
        // открытой карточки, потому что гасит долги раньше себя.
        val settledById = result.settled.associateBy { it.loan.op.id }
        assertEquals(setOf("lend-1", "lend-2"), settledById.keys)
        assertTrue(result.open.isEmpty())
        assertEquals(100_000L, settledById.getValue("lend-1").entries.single().allocatedMinor)
        assertEquals(50_000L, settledById.getValue("lend-2").entries.single().allocatedMinor)
        // Излишек 10 000 — один на весь платёж: ни один не потерян и не двоится.
        val residual = result.residuals.single()
        assertEquals("repay", residual.row.op.id)
        assertEquals(10_000L, residual.unallocatedMinor)
        // Доли с излишком дают ровно сумму платежа.
        assertEquals(
            160_000L,
            settledById.values.sumOf { card -> card.entries.sumOf { it.allocatedMinor } } +
                residual.unallocatedMinor,
        )
        assertTrue(result.unmatched.isEmpty())
    }

    @Test
    fun `излишек платежа поверх начального остатка не двоит долю начального`() {
        // Начальный остаток 50 000 гасится первым, долг 100 000 — остатком
        // суммы, излишек 10 000: доля на начальный остаток не попадает в
        // карточки и не становится излишком.
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -160_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
                op("opening", at(-1), DebtOpKind.OPENING_BALANCE, 50_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        assertEquals(listOf("opening"), result.unmatched.map { it.op.id })
        val lendEntry = result.settled.single().entries.single()
        assertEquals(100_000L, lendEntry.allocatedMinor)
        val residual = result.residuals.single()
        assertEquals("repay", residual.row.op.id)
        assertEquals(10_000L, residual.unallocatedMinor)
        // Прослеживается до копейки: 50 000 + 100 000 + 10 000 = платёж.
        assertEquals(
            160_000L,
            50_000L + lendEntry.allocatedMinor + residual.unallocatedMinor,
        )
    }

    @Test
    fun `излишек отправленного погашения виден, полученное без излишка`() {
        // Мне должны 100 000, я должен 50 000. Вернул мне 60 000 — целиком в
        // выдачу, без излишка; отправил 70 000 против долга 50 000 — излишек
        // 20 000 остаётся видимым.
        val foldResult = fold(
            listOf(
                op("repay-out", at(3), DebtOpKind.REPAY_OUT, 70_000),
                op("repay-in", at(2), DebtOpKind.REPAY_IN, -60_000),
                op("borrow", at(1), DebtOpKind.BORROW, -50_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val residual = result.residuals.single()
        assertEquals("repay-out", residual.row.op.id)
        assertEquals(20_000L, residual.unallocatedMinor)

        val lendGroup = result.open.single()
        assertEquals("lend", lendGroup.loan.op.id)
        assertEquals(40_000L, lendGroup.outstandingMinor)
        assertEquals(60_000L, lendGroup.entries.single().allocatedMinor)
        val borrowGroup = result.settled.single()
        assertEquals(50_000L, borrowGroup.entries.single().allocatedMinor)
        assertTrue(result.unmatched.isEmpty())
        // Оба платежа сходятся: 60 000 + 50 000 долей + 20 000 излишка.
        assertEquals(
            130_000L,
            60_000L + 50_000L + residual.unallocatedMinor,
        )
        // Нетто-остаток: 40 000 долга + 20 000 излишка.
        assertEquals(60_000L, foldResult.summaries.single().balanceMinor)
    }

    @Test
    fun `излишки изолируются по валютам`() {
        // В рублях переплата 5 000 поверх долга 20 000, в долларах — точное
        // закрытие: долларового излишка нет, рублёвый его не задевает.
        val foldResult = fold(
            listOf(
                op("repay-usd", at(2), DebtOpKind.REPAY_IN, -1_000, currency = "USD"),
                op("lend-usd", at(1), DebtOpKind.LEND, 1_000, currency = "USD"),
                op("repay-rub", at(2), DebtOpKind.REPAY_IN, -25_000),
                op("lend-rub", at(0), DebtOpKind.LEND, 20_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val residual = result.residuals.single()
        assertEquals("repay-rub", residual.row.op.id)
        assertEquals("RUB", residual.row.op.currencyCode)
        assertEquals(5_000L, residual.unallocatedMinor)
        assertEquals(
            listOf("lend-rub", "lend-usd"),
            result.settled.map { it.loan.op.id }.sorted(),
        )
        assertTrue(result.open.isEmpty())
        // Балансы по валютам раздельны: рубли — излишек, доллары — ноль.
        val byCurrency = foldResult.summaries.associateBy { it.currencyCode }
        assertEquals(-5_000L, byCurrency.getValue("RUB").balanceMinor)
        assertEquals(0L, byCurrency.getValue("USD").balanceMinor)
    }

    @Test
    fun `повторная свёртка и обратный порядок входа дают тот же излишек`() {
        val ops = listOf(
            op("repay-2", at(1, 18), DebtOpKind.REPAY_IN, -10_025),
            op("repay-1", at(1, 10), DebtOpKind.REPAY_IN, -10_000),
            op("lend", at(0), DebtOpKind.LEND, 15_000),
        )
        val first = groupLoans(fold(ops, today, zone).rows)
        // Обновление истории (синк, правка) пересворачивает вход: излишки одни.
        val refreshed = groupLoans(fold(ops.asReversed(), today, zone).rows)
        val again = groupLoans(fold(ops, today, zone).rows)

        assertEquals(listOf("repay-2" to 5_025L), first.residuals.map { it.row.op.id to it.unallocatedMinor })
        assertEquals(first.residuals, refreshed.residuals)
        assertEquals(first.residuals, again.residuals)

        val card = again.settled.single()
        assertEquals(listOf("repay-2", "repay-1"), card.entries.map { it.row.op.id })
        assertEquals(listOf(5_000L, 10_000L), card.entries.map { it.allocatedMinor })
        assertEquals(5_025L, again.residuals.single().unallocatedMinor)
        // Доли и излишек дают сумму обоих платежей без двоения.
        assertEquals(
            20_025L,
            card.entries.sumOf { it.allocatedMinor } + again.residuals.single().unallocatedMinor,
        )
        assertTrue(again.unmatched.isEmpty())
    }

    @Test
    fun `частичное списание уходит в долг без излишка`() {
        val foldResult = fold(
            listOf(
                op("write-off", at(1), DebtOpKind.WRITE_OFF, -70_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        // Корректировка прослеживается доля в карточке: ровно сумма, излишка нет.
        assertTrue(result.residuals.isEmpty())
        assertEquals(70_000L, result.open.single().entries.single().allocatedMinor)
        assertEquals(30_000L, result.open.single().outstandingMinor)
    }

    @Test
    fun `списание сверх остатка пары остаётся видимым излишком`() {
        // Аномалия данных (синк, правки задним числом): списание 120 000 при
        // долге 100 000 — доля 100 000, излишек 20 000 не пропадает.
        val foldResult = fold(
            listOf(
                op("write-off", at(1), DebtOpKind.WRITE_OFF, -120_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )
        val result = groupLoans(foldResult.rows)

        val residual = result.residuals.single()
        assertEquals("write-off", residual.row.op.id)
        assertEquals(20_000L, residual.unallocatedMinor)
        assertEquals(100_000L, result.settled.single().entries.single().allocatedMinor)
        assertEquals(120_000L, 100_000L + residual.unallocatedMinor)
        // Учёт не изменился: излишек виден, остаток пары честно минусовой.
        assertEquals(-20_000L, foldResult.summaries.single().balanceMinor)
    }

    /* ------------------- Событие сохранённого погашения ------------------- */

    @Test
    fun `частичное погашение предлагает отмену сохранения`() {
        assertEquals(
            DebtUndoEvent.RepaymentSaved("a", "op", 15L),
            savedRepaymentUndoEvent(
                TxType.DEBT_REPAY_IN, "a", "op", actionUpdatedAt = 15L, pairBalanceMinorAfter = 50L,
                paymentAmountMinor = 30L, currencyCode = "RUB",
            ),
        )
    }

    @Test
    fun `обнувшее погашение классифицируется закрытием`() {
        assertEquals(
            DebtUndoEvent.Closed(
                "a", "op", isAdjustment = false, actionUpdatedAt = 15L,
                amountMinor = 30L, currencyCode = "RUB",
            ),
            savedRepaymentUndoEvent(
                TxType.DEBT_REPAY_OUT, "a", "op", actionUpdatedAt = 15L, pairBalanceMinorAfter = 0L,
                paymentAmountMinor = 30L, currencyCode = "RUB",
            ),
        )
    }

    @Test
    fun `не погашение события сохранения не создаёт`() {
        assertNull(
            savedRepaymentUndoEvent(
                TxType.DEBT_LEND, "a", "op", 15L, pairBalanceMinorAfter = 0L,
                paymentAmountMinor = 30L, currencyCode = "RUB",
            ),
        )
        assertNull(
            savedRepaymentUndoEvent(
                TxType.DEBT_BORROW, "a", "op", 15L, pairBalanceMinorAfter = 10L,
                paymentAmountMinor = 30L, currencyCode = "RUB",
            ),
        )
    }

    /* ------------- Раздел погашения для подтверждения отмены ------------- */

    @Test
    fun `раздел погашения называет все долги с их долями`() {
        val covers = repaymentCovers(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -120_000),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            repaymentId = "repay",
        )

        // FIFO: старый долг закрыт целиком, свежему достался остаток суммы.
        assertEquals(listOf("lend-1", "lend-2"), covers.map { it.debt.id })
        assertEquals(listOf(100_000L, 20_000L), covers.map { it.coveredMinor })
    }

    @Test
    fun `раздел погашения с целью сначала называет цель`() {
        val covers = repaymentCovers(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -60_000).copy(targetId = "lend-2"),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            repaymentId = "repay",
        )

        // Цель гасится первой, остаток суммы продолжает общий FIFO.
        assertEquals(listOf("lend-2", "lend-1"), covers.map { it.debt.id })
        assertEquals(listOf(50_000L, 10_000L), covers.map { it.coveredMinor })
    }

    @Test
    fun `раздел погашения включает долю в начальный остаток`() {
        val covers = repaymentCovers(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -70_000),
                op("opening", at(-1), DebtOpKind.OPENING_BALANCE, 50_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            repaymentId = "repay",
        )

        // Начальный остаток — первый в очереди: его доля тоже в разделе,
        // хотя карточки долю в начальный остаток не приписывают.
        assertEquals(listOf("opening", "lend"), covers.map { it.debt.id })
        assertEquals(listOf(50_000L, 20_000L), covers.map { it.coveredMinor })
    }

    @Test
    fun `раздел отправленного погашения ведёт к заёмам`() {
        val covers = repaymentCovers(
            listOf(
                op("repay-out", at(1), DebtOpKind.REPAY_OUT, 30_000),
                op("borrow", at(0), DebtOpKind.BORROW, -50_000),
            ),
            repaymentId = "repay-out",
        )

        assertEquals(listOf("borrow"), covers.map { it.debt.id })
        assertEquals(30_000L, covers.single().coveredMinor)
    }

    @Test
    fun `раздел погашения не смешивает валюты`() {
        val covers = repaymentCovers(
            listOf(
                op("repay-rub", at(2), DebtOpKind.REPAY_IN, -60_000),
                op("lend-usd", at(1), DebtOpKind.LEND, 5_000, currency = "USD"),
                op("lend-rub", at(0), DebtOpKind.LEND, 100_000),
            ),
            repaymentId = "repay-rub",
        )

        // Долларовый долг в разделе рублёвого платежа не участвует.
        assertEquals(listOf("lend-rub"), covers.map { it.debt.id })
        assertEquals(60_000L, covers.single().coveredMinor)
    }

    @Test
    fun `раздел считается только у погашения и только живой записи`() {
        val ops = listOf(
            op("lend", at(1), DebtOpKind.LEND, 100_000),
            op("write-off", at(0), DebtOpKind.WRITE_OFF, -30_000),
        )

        // Ленд и списание раздела не имеют, неизвестная запись тоже.
        assertTrue(repaymentCovers(ops, repaymentId = "lend").isEmpty())
        assertTrue(repaymentCovers(ops, repaymentId = "write-off").isEmpty())
        assertTrue(repaymentCovers(ops, repaymentId = "none").isEmpty())
    }

    /* -------------- Цели явной привязки погашения (контракт для записи) -------------- */

    /**
     * Список долгов, которым погашение может быть привязано явно
     * ([eligibleDebtTargets]): открытые долги своей стороны и валюты, чья
     * привязка реально меняет аллокацию. Голова очереди FIFO целью не
     * становится: платёж и так идёт ей первым, привязка ничего не меняет.
     * Долг, датированный ПОЗЖЕ платежа, тоже кандидат — и именно он
     * принимает нераспределённый излишек: аллокация откладывает его сверх
     * старых долгов и гасит будущую цель при открытии, не выше суммы долга.
     * Без излишка будущему долгу откладывать нечего.
     */

    @Test
    fun `цели - открытые долги своей стороны и валюты, кроме головы fifo`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -60_000),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
                op("borrow", at(0), DebtOpKind.BORROW, -30_000),
                op("lend-usd", at(0), DebtOpKind.LEND, 5_000, currency = "USD"),
            ),
            today,
            zone,
        )

        // FIFO: lend-1 старше — 60 000 и так идут ему первыми, привязка не
        // меняет раскладку; lend-2 привязкой получает свою долю раньше.
        // Чужая сторона (borrow) и чужая валюта целями не бывают.
        assertEquals(
            listOf("lend-2"),
            eligibleDebtTargets(foldResult.rows, repaymentId = "repay").map { it.op.id },
        )
        assertEquals(50_000L, foldResult.rows.associate { it.op.id to it.remainingMinor }.getValue("lend-2"))
    }

    @Test
    fun `цели идут от старых долгов к свежим`() {
        val foldResult = fold(
            listOf(
                op("repay", at(3), DebtOpKind.REPAY_IN, -60_000),
                op("lend-3", at(2), DebtOpKind.LEND, 20_000),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        // Голова очереди не цель; остальные два — в хронологическом порядке.
        assertEquals(
            listOf("lend-2", "lend-3"),
            eligibleDebtTargets(foldResult.rows, repaymentId = "repay").map { it.op.id },
        )
    }

    @Test
    fun `погашенный долг, чужая сторона и чужая валюта целями не становятся`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -50_000),
                op("borrow", at(1), DebtOpKind.BORROW, -30_000),
                op("lend-usd", at(0), DebtOpKind.LEND, 5_000, currency = "USD"),
                op("lend", at(0), DebtOpKind.LEND, 50_000),
            ),
            today,
            zone,
        )

        // У ленда остатка нет, заём не его сторона, доллар не его валюта.
        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "repay").isEmpty())
    }

    @Test
    fun `у погашения с уже заданной целью новых целей нет`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -60_000).copy(targetId = "lend-2"),
                op("lend-2", at(1), DebtOpKind.LEND, 50_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        // Существующая привязка не перевязывается и не снимается.
        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "repay").isEmpty())
    }

    @Test
    fun `не погашение и неизвестная запись целей не имеют`() {
        val foldResult = fold(
            listOf(
                op("lend", at(1), DebtOpKind.LEND, 100_000),
                op("write-off", at(0), DebtOpKind.WRITE_OFF, -30_000),
            ),
            today,
            zone,
        )

        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "lend").isEmpty())
        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "write-off").isEmpty())
        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "none").isEmpty())
    }

    @Test
    fun `единственный открытый долг головой очереди целью не становится`() {
        val foldResult = fold(
            listOf(
                op("repay", at(1), DebtOpKind.REPAY_IN, -80_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        // Привязка к первому в очереди долгу раскладку не меняет: платёж и
        // так идёт ему первым. Осмысленных целей нет.
        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "repay").isEmpty())
    }

    @Test
    fun `отправленное погашение целями имеет только заёмы`() {
        val foldResult = fold(
            listOf(
                op("repay-out", at(2), DebtOpKind.REPAY_OUT, 30_000),
                op("borrow-2", at(1), DebtOpKind.BORROW, -30_000),
                op("borrow-1", at(0), DebtOpKind.BORROW, -50_000),
                op("lend", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        // Голова очереди моих заёмов не цель, долг контрагента — не моя сторона.
        assertEquals(
            listOf("borrow-2"),
            eligibleDebtTargets(foldResult.rows, repaymentId = "repay-out").map { it.op.id },
        )
    }

    @Test
    fun `начальный остаток целью привязки не бывает`() {
        val foldResult = fold(
            listOf(
                op("repay", at(2), DebtOpKind.REPAY_IN, -60_000),
                op("lend", at(1), DebtOpKind.LEND, 100_000),
                op("opening", at(0), DebtOpKind.OPENING_BALANCE, 50_000),
            ),
            today,
            zone,
        )

        // Погашение гасит первым начальный остаток — по FIFO; привязка к
        // ленду сдвигает долю. Начальный остаток целью не становится.
        assertEquals(
            listOf("lend"),
            eligibleDebtTargets(foldResult.rows, repaymentId = "repay").map { it.op.id },
        )
    }

    @Test
    fun `излишек без открытых долгов целей не имеет`() {
        val foldResult = fold(
            listOf(
                // Платёж сверх уже закрытого долга: излишек, долей в карточках нет.
                op("repay-late", at(2), DebtOpKind.REPAY_IN, -5_000),
                op("repay", at(1), DebtOpKind.REPAY_IN, -20_000),
                op("lend", at(0), DebtOpKind.LEND, 20_000),
            ),
            today,
            zone,
        )

        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "repay-late").isEmpty())
        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "repay").isEmpty())
    }

    @Test
    fun `привязка к долгу задним числом гасит его при открытии, учёт не меняется`() {
        val repayment = op("repay", at(0, 12), DebtOpKind.REPAY_IN, -80_000)
        val lend = op("lend", at(1, 12), DebtOpKind.LEND, 100_000)

        val plain = fold(listOf(repayment, lend), today, zone)
        // Осознанная привязка к будущему долгу: излишек платежа сверх старых
        // долгов откладывается и гасит долг при его открытии.
        val deliberate = fold(listOf(repayment.copy(targetId = "lend"), lend), today, zone)

        // Наличные и нетто-остатки пары не меняются: аллокация только видна.
        assertEquals(plain.summaries, deliberate.summaries)
        assertEquals(
            plain.rows.map { it.op.id to it.runningBalanceMinor },
            deliberate.rows.map { it.op.id to it.runningBalanceMinor },
        )
        // Раскладка меняется: долг открыт уже с отложенной долей платежа
        // 80 000, а не целиком остатком 20 000.
        assertEquals(100_000L, plain.rows.first { it.op.id == "lend" }.remainingMinor)
        assertEquals(20_000L, deliberate.rows.first { it.op.id == "lend" }.remainingMinor)
        // Платёж, уже носящий такую привязку, новых целей не имеет.
        assertTrue(eligibleDebtTargets(deliberate.rows, repaymentId = "repay").isEmpty())
    }

    @Test
    fun `долг задним числом попадает в список целей при излишке`() {
        val foldResult = fold(
            listOf(
                // Долг открыт ПОСЛЕ платежа: излишек платежа сверх старых
                // долгов откладывается к нему — кандидат в списке целей.
                op("lend", at(1), DebtOpKind.LEND, 100_000),
                op("repay", at(0), DebtOpKind.REPAY_IN, -80_000),
            ),
            today,
            zone,
        )

        assertEquals(
            listOf("lend"),
            eligibleDebtTargets(foldResult.rows, repaymentId = "repay").map { it.op.id },
        )
    }

    @Test
    fun `будущий долг без излишка у платежа целью не становится`() {
        val foldResult = fold(
            listOf(
                // Платёж целиком ушёл в старый долг: излишка нет, будущему
                // долгу откладывать нечего — раскладка привязкой не меняется.
                op("lend-2", at(2), DebtOpKind.LEND, 50_000),
                op("repay", at(1), DebtOpKind.REPAY_IN, -100_000),
                op("lend-1", at(0), DebtOpKind.LEND, 100_000),
            ),
            today,
            zone,
        )

        assertTrue(eligibleDebtTargets(foldResult.rows, repaymentId = "repay").isEmpty())
    }

    @Test
    fun `излишек элигибелен, применяется к будущему долгу и оставляет частичный остаток`() {
        val ops = listOf(
            op("lend-late", at(2, 12), DebtOpKind.LEND, 70_000),
            op("repay", at(1, 12), DebtOpKind.REPAY_IN, -130_000),
            op("lend-early", at(0, 12), DebtOpKind.LEND, 30_000),
        )

        // До применения: платёж гасит старый долг 30 000, излишек 100 000 —
        // карточка излишка видна, будущий долг открыт целиком и элигибелен.
        val plainFold = fold(ops, today, zone)
        val plain = groupLoans(plainFold.rows)
        assertEquals(
            listOf("repay" to 100_000L),
            plain.residuals.map { it.row.op.id to it.unallocatedMinor },
        )
        assertEquals(
            listOf("lend-late"),
            eligibleDebtTargets(plainFold.rows, repaymentId = "repay").map { it.op.id },
        )

        // Применение: в записи появляется цель — ровно то, что пишет
        // [CounterpartyViewModel.applyToDebt]; суммы и даты не меняются.
        val appliedOps = listOf(
            op("lend-late", at(2, 12), DebtOpKind.LEND, 70_000),
            ops.first { it.id == "repay" }.copy(targetId = "lend-late"),
            op("lend-early", at(0, 12), DebtOpKind.LEND, 30_000),
        )
        val appliedFold = fold(appliedOps, today, zone)
        val applied = groupLoans(appliedFold.rows)

        // Наличные и нетто-остаток пары без изменений: аллокация только видна.
        assertEquals(plainFold.summaries, appliedFold.summaries)
        assertEquals(
            plainFold.rows.map { it.op.id to it.runningBalanceMinor },
            appliedFold.rows.map { it.op.id to it.runningBalanceMinor },
        )
        // Отложенная доля пришла к будущему долгу: карточка закрыта и видит
        // платёж своей записью; старый долг закрыл FIFO-долей 30 000.
        val lateGroup = applied.settled.first { it.loan.op.id == "lend-late" }
        val earlyGroup = applied.settled.first { it.loan.op.id == "lend-early" }
        assertEquals(70_000L, lateGroup.entries.single().allocatedMinor)
        assertEquals("repay", lateGroup.entries.single().row.op.id)
        assertEquals(30_000L, earlyGroup.entries.single().allocatedMinor)
        // Частичный излишек остаётся видимым: 100 000 переноса не помещаются
        // в долг 70 000, остаток 30 000 — снова карточка излишка.
        assertEquals(
            listOf("repay" to 30_000L),
            applied.residuals.map { it.row.op.id to it.unallocatedMinor },
        )
        // Доли с излишком сходятся с суммой платежа.
        assertEquals(
            130_000L,
            lateGroup.entries.single().allocatedMinor +
                earlyGroup.entries.single().allocatedMinor +
                applied.residuals.single().unallocatedMinor,
        )
        // Раздел погашения называет цель первой, старый долг — следом.
        val covers = repaymentCovers(appliedOps, repaymentId = "repay")
        assertEquals(listOf("lend-late", "lend-early"), covers.map { it.debt.id })
        assertEquals(listOf(70_000L, 30_000L), covers.map { it.coveredMinor })
        // Уже применённый платёж новых целей не имеет.
        assertTrue(eligibleDebtTargets(appliedFold.rows, repaymentId = "repay").isEmpty())
    }
}

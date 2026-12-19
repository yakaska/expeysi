package com.expeysi.app.domain

import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.domain.DebtAdjustmentKind.OPENING_BALANCE
import com.expeysi.app.domain.DebtAdjustmentKind.WRITE_OFF
import com.expeysi.app.domain.DebtCalculator.Balance
import com.expeysi.app.domain.DebtCalculator.Delta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtCalculatorTest {

    private fun tx(
        type: TxType,
        counterpartyId: String = "c1",
        accountId: String = "acc",
        amountMinor: Long = 10_000L,
        date: Long = 0L,
    ) = TransactionEntity(
        id = "$type-$counterpartyId-$accountId-$amountMinor-$date",
        type = type.wire,
        amountMinor = amountMinor,
        accountId = accountId,
        categoryId = "",
        date = date,
        counterpartyId = counterpartyId,
        updatedAt = 0L,
    )

    private fun adjustment(
        counterpartyId: String = "c1",
        amountMinor: Long,
        currencyCode: String = "RUB",
        kind: DebtAdjustmentKind = OPENING_BALANCE,
    ) = DebtAdjustmentEntity(
        id = "$kind-$counterpartyId-$amountMinor-$currencyCode",
        counterpartyId = counterpartyId,
        kind = kind.wire,
        amountMinor = amountMinor,
        currencyCode = currencyCode,
        date = 0L,
        updatedAt = 0L,
    )

    /** Вклады из истории контрагента: валюта резолвится по счёту операции. */
    private fun deltas(
        transactions: List<TransactionEntity> = emptyList(),
        adjustments: List<DebtAdjustmentEntity> = emptyList(),
        currencies: Map<String, String> = mapOf("acc" to "RUB", "usd-acc" to "USD"),
    ): List<Delta> = DebtCalculator.transactionDeltas(transactions, currencies::getValue) +
        DebtCalculator.adjustmentDeltas(adjustments)

    @Test
    fun `выданный долг увеличивает остаток контрагента`() {
        val rows = deltas(transactions = listOf(tx(TxType.DEBT_LEND, amountMinor = 250_000L)))

        assertEquals(250_000L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
    }

    @Test
    fun `взятый долг уменьшает остаток контрагента`() {
        val rows = deltas(transactions = listOf(tx(TxType.DEBT_BORROW, amountMinor = 150_000L)))

        assertEquals(-150_000L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
    }

    @Test
    fun `частичное погашение уменьшает модуль остатка`() {
        // Контрагент должен 250 000, вернул 100 000 — должен 150 000.
        val rows = deltas(
            transactions = listOf(
                tx(TxType.DEBT_LEND, amountMinor = 250_000L),
                tx(TxType.DEBT_REPAY_IN, amountMinor = 100_000L),
            ),
        )

        assertEquals(150_000L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
    }

    @Test
    fun `перепогашение меняет знак в минус`() {
        // Должен был 100 000, вернул 130 000 — теперь вы должны ему 30 000.
        val rows = deltas(
            transactions = listOf(
                tx(TxType.DEBT_LEND, amountMinor = 100_000L),
                tx(TxType.DEBT_REPAY_IN, amountMinor = 130_000L),
            ),
        )

        assertEquals(-30_000L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
    }

    @Test
    fun `погашение своего долга возвращает остаток к нулю`() {
        // Должны 200 000, отдали 200 000 — закрыт.
        val rows = deltas(
            transactions = listOf(
                tx(TxType.DEBT_BORROW, amountMinor = 200_000L),
                tx(TxType.DEBT_REPAY_OUT, amountMinor = 200_000L),
            ),
        )

        val balance = DebtCalculator.balances(rows).single()
        assertEquals(0L, balance.balanceMinor)
        assertTrue(balance.isSettled)
    }

    @Test
    fun `полное списание через корректировку закрывает остаток`() {
        // Должен 300 000, списали 300 000.
        val rows = deltas(
            transactions = listOf(tx(TxType.DEBT_LEND, amountMinor = 300_000L)),
            adjustments = listOf(adjustment(amountMinor = DebtCalculator.writeOffDelta(300_000L, 300_000L), kind = WRITE_OFF)),
        )

        assertEquals(0L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
    }

    @Test
    fun `частичное списание уменьшает модуль остатка`() {
        // Должны 100 000, списали 30 000 — осталиcь должны 70 000.
        val rows = deltas(
            transactions = listOf(tx(TxType.DEBT_BORROW, amountMinor = 100_000L)),
            adjustments = listOf(adjustment(amountMinor = DebtCalculator.writeOffDelta(-100_000L, 30_000L), kind = WRITE_OFF)),
        )

        assertEquals(-70_000L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
    }

    @Test
    fun `долг, закрытый списанием, помечается в ленте`() {
        val writeOff = adjustment(amountMinor = -300_000L, kind = WRITE_OFF)
        val rows = deltas(
            transactions = listOf(tx(TxType.DEBT_LEND, amountMinor = 300_000L)),
            adjustments = listOf(writeOff),
        )

        assertEquals(setOf("c1" to "RUB"), DebtCalculator.pairsClosedByWriteOff(rows, listOf(writeOff)))
    }

    @Test
    fun `долг, закрытый деньгами с участием списания, тоже помечается`() {
        // Вернули 60 000 деньгами, остальные 40 000 списали — в закрытии
        // участвовала корректировка, помечаем.
        val writeOff = adjustment(amountMinor = -40_000L, kind = WRITE_OFF)
        val rows = deltas(
            transactions = listOf(
                tx(TxType.DEBT_LEND, amountMinor = 100_000L),
                tx(TxType.DEBT_REPAY_IN, amountMinor = 60_000L),
            ),
            adjustments = listOf(writeOff),
        )

        assertEquals(setOf("c1" to "RUB"), DebtCalculator.pairsClosedByWriteOff(rows, listOf(writeOff)))
    }

    @Test
    fun `пара, закрытая деньгами без списаний, пометки не получает`() {
        val rows = deltas(
            transactions = listOf(
                tx(TxType.DEBT_LEND, amountMinor = 200_000L),
                tx(TxType.DEBT_REPAY_IN, amountMinor = 200_000L),
            ),
        )

        assertEquals(emptySet<Pair<String, String>>(), DebtCalculator.pairsClosedByWriteOff(rows, emptyList()))
    }

    @Test
    fun `переоткрытый после списания долг пометки не получает`() {
        // Списание закрыло 100 000, но затем выдали ещё 50 000 — долг открыт.
        val writeOff = adjustment(amountMinor = -100_000L, kind = WRITE_OFF)
        val rows = deltas(
            transactions = listOf(
                tx(TxType.DEBT_LEND, amountMinor = 100_000L),
                tx(TxType.DEBT_LEND, amountMinor = 50_000L, date = 1L),
            ),
            adjustments = listOf(writeOff),
        )

        assertEquals(emptySet<Pair<String, String>>(), DebtCalculator.pairsClosedByWriteOff(rows, listOf(writeOff)))
    }

    @Test
    fun `удалённое списание пометки не даёт`() {
        val adjustments = listOf(adjustment(amountMinor = -100_000L, kind = WRITE_OFF).copy(deleted = true))
        val rows = deltas(
            transactions = listOf(tx(TxType.DEBT_LEND, amountMinor = 100_000L)),
            adjustments = adjustments,
        )

        assertEquals(emptySet<Pair<String, String>>(), DebtCalculator.pairsClosedByWriteOff(rows, adjustments))
    }

    @Test
    fun `знак дельты списания противоположен остатку`() {
        assertEquals(-30_000L, DebtCalculator.writeOffDelta(30_000L, 30_000L))
        assertEquals(50_000L, DebtCalculator.writeOffDelta(-50_000L, 50_000L))
    }

    @Test
    fun `списание при нулевом остатке ничего не меняет`() {
        // Ноль без списания «перевернулся» бы в долг обратной стороны.
        assertEquals(0L, DebtCalculator.writeOffDelta(0L, 30_000L))
    }

    @Test
    fun `правка без смены направления хранит исходный kind`() {
        // Частично погашенный долг не «переименовывается» в выданный долг
        // из-за изменившегося знака остатка: направление денег не менялось.
        assertEquals(
            TxType.DEBT_BORROW,
            DebtCalculator.editKind(
                originalType = TxType.DEBT_BORROW,
                directionChanged = false,
                outgoing = true,
                balanceMinor = -10_000L,
            ),
        )
        assertEquals(
            TxType.DEBT_REPAY_IN,
            DebtCalculator.editKind(
                originalType = TxType.DEBT_REPAY_IN,
                directionChanged = false,
                outgoing = false,
                balanceMinor = 0L,
            ),
        )
    }

    @Test
    fun `правка со сменой направления выводит kind заново`() {
        assertEquals(
            TxType.DEBT_REPAY_OUT,
            DebtCalculator.editKind(
                originalType = TxType.DEBT_LEND,
                directionChanged = true,
                outgoing = true,
                balanceMinor = -100_00L,
            ),
        )
        assertEquals(
            TxType.DEBT_BORROW,
            DebtCalculator.editKind(
                originalType = TxType.DEBT_REPAY_IN,
                directionChanged = true,
                outgoing = false,
                balanceMinor = -100_00L,
            ),
        )
    }

    @Test
    fun `удалённая транзакция в остатки не попадает`() {
        val rows = deltas(
            transactions = listOf(tx(TxType.DEBT_LEND, amountMinor = 100_000L).copy(deleted = true)),
        )

        assertTrue(DebtCalculator.balances(rows).isEmpty())
    }

    @Test
    fun `начальный остаток задаёт базу до операций`() {
        val rows = deltas(
            adjustments = listOf(adjustment(amountMinor = 500_000L)),
            transactions = listOf(tx(TxType.DEBT_LEND, amountMinor = 100_000L)),
        )

        assertEquals(600_000L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
    }

    @Test
    fun `отрицательный начальный остаток означает мой долг`() {
        val rows = deltas(adjustments = listOf(adjustment(amountMinor = -200_000L)))

        assertEquals(-200_000L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
        assertFalse(DebtCalculator.balances(rows).single().theyOwe)
    }

    @Test
    fun `валюты одного контрагента считаются раздельно`() {
        val rows = deltas(
            transactions = listOf(
                tx(TxType.DEBT_LEND, amountMinor = 100_000L),
                tx(TxType.DEBT_BORROW, accountId = "usd-acc", amountMinor = 5_000L),
            ),
        )

        val balances = DebtCalculator.balances(rows)
        assertEquals(2, balances.size)
        assertEquals(100_000L, DebtCalculator.balanceOf(rows, "c1", "RUB"))
        assertEquals(-5_000L, DebtCalculator.balanceOf(rows, "c1", "USD"))
    }

    @Test
    fun `kind выводится из направления и знака остатка`() {
        // Деньги из счёта: положительный остаток — новый долг, минус — погашение.
        assertEquals(TxType.DEBT_LEND, DebtCalculator.kindFor(outgoing = true, balanceMinor = 100_00L))
        assertEquals(TxType.DEBT_REPAY_OUT, DebtCalculator.kindFor(outgoing = true, balanceMinor = -100_00L))
        // Деньги на счёт: остаток в вашу пользу — полученное погашение, иначе — новый долг.
        assertEquals(TxType.DEBT_REPAY_IN, DebtCalculator.kindFor(outgoing = false, balanceMinor = 100_00L))
        assertEquals(TxType.DEBT_BORROW, DebtCalculator.kindFor(outgoing = false, balanceMinor = 0L))
        assertEquals(TxType.DEBT_BORROW, DebtCalculator.kindFor(outgoing = false, balanceMinor = -100_00L))
    }

    @Test
    fun `направление денег совпадает с kind`() {
        assertTrue(DebtCalculator.isOutgoing(TxType.DEBT_LEND))
        assertTrue(DebtCalculator.isOutgoing(TxType.DEBT_REPAY_OUT))
        assertFalse(DebtCalculator.isOutgoing(TxType.DEBT_BORROW))
        assertFalse(DebtCalculator.isOutgoing(TxType.DEBT_REPAY_IN))
    }

    @Test
    fun `префил погашения — модуль остатка`() {
        assertEquals(120_000L, DebtCalculator.repaymentAmount(120_000L))
        assertEquals(80_000L, DebtCalculator.repaymentAmount(-80_000L))
        assertEquals(0L, DebtCalculator.repaymentAmount(0L))
    }

    @Test
    fun `смена знака видна только в перепогашении`() {
        // Гасил долг: минус к нулю — закрытие, а не смена знака.
        assertFalse(DebtCalculator.flipsSign(before = -100_00L, after = 0L))
        assertTrue(DebtCalculator.flipsSign(before = -100_00L, after = 30_00L))
        // Гасили его долг: плюс через ноль в минус.
        assertTrue(DebtCalculator.flipsSign(before = 100_00L, after = -30_00L))
        assertFalse(DebtCalculator.flipsSign(before = 0L, after = -30_00L))
    }

    @Test
    fun `срок просрочен только после вчерашнего дня`() {
        val todayStart = 1_000_000L
        assertTrue(DebtCalculator.isOverdue(dueDate = 999_999L, todayStartMillis = todayStart))
        // День, назначенный на сегодня, ещё не просрочен.
        assertFalse(DebtCalculator.isOverdue(dueDate = 1_000_000L, todayStartMillis = todayStart))
    }

    @Test
    fun `не-долговые операции в остатки долга не попадают`() {
        val rows = deltas(
            transactions = listOf(
                tx(TxType.EXPENSE, amountMinor = 500L),
                tx(TxType.INCOME, amountMinor = 700L),
                tx(TxType.TRANSFER_OUT, amountMinor = 900L),
            ),
        )

        assertTrue(DebtCalculator.balances(rows).isEmpty())
    }

    @Test
    fun `транзакция без контрагента пропускается`() {
        val rows = deltas(transactions = listOf(tx(TxType.DEBT_LEND, counterpartyId = "")))

        assertTrue(DebtCalculator.balances(rows).isEmpty())
    }

    @Test
    fun `удалённая корректировка в остатки не попадает`() {
        val deleted = adjustment(amountMinor = 100_000L).copy(deleted = true)

        assertTrue(DebtCalculator.adjustmentDeltas(listOf(deleted)).isEmpty())
    }

    @Test
    fun `остатки группируются по контрагентам`() {
        val rows = deltas(
            transactions = listOf(
                tx(TxType.DEBT_LEND, counterpartyId = "c1", amountMinor = 100_000L),
                tx(TxType.DEBT_BORROW, counterpartyId = "c2", amountMinor = 40_000L),
            ),
        )

        val balances = DebtCalculator.balances(rows)
        assertEquals(
            listOf(
                Balance("c1", "RUB", 100_000L),
                Balance("c2", "RUB", -40_000L),
            ),
            balances,
        )
    }

    /* ------------------------- FIFO-аллокация (отображение) ------------------------- */

    private fun entry(
        id: String,
        deltaMinor: Long,
        role: DebtCalculator.AllocationRole,
        targetId: String? = null,
    ) = DebtCalculator.AllocationEntry(id, deltaMinor, role, targetId)

    @Test
    fun `полное погашение обнуляет остаток операции`() {
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -100_000L, DebtCalculator.AllocationRole.REDUCE_THEIR),
            ),
        )

        assertEquals(mapOf("lend" to 0L), remaining)
    }

    @Test
    fun `частичное погашение сначала гасит старый долг`() {
        // 80 000 погашения: старый долг остался должен 20 000, свежий — весь.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend-1", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("lend-2", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -80_000L, DebtCalculator.AllocationRole.REDUCE_THEIR),
            ),
        )

        assertEquals(
            mapOf("lend-1" to 20_000L, "lend-2" to 50_000L),
            remaining,
        )
    }

    @Test
    fun `погашение гасит только свою сторону`() {
        // Мне должны и я должен в одной валюте: отправленное погашение гасит
        // мой заём, излишек — исчезает, выданный долг не трогается.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("borrow", -30_000L, DebtCalculator.AllocationRole.OPEN_MINE),
                entry("repay-out", 80_000L, DebtCalculator.AllocationRole.REDUCE_MINE),
            ),
        )

        assertEquals(
            mapOf("lend" to 100_000L, "borrow" to 0L),
            remaining,
        )
    }

    @Test
    fun `списание гасит открытый долг своей стороны`() {
        // Минус списания — гасит долги контрагента, плюс — мои.
        val their = DebtCalculator.allocation(
            listOf(
                entry("lend", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("write-off", -40_000L, DebtCalculator.AllocationRole.REDUCE_THEIR),
            ),
        )
        val mine = DebtCalculator.allocation(
            listOf(
                entry("borrow", -50_000L, DebtCalculator.AllocationRole.OPEN_MINE),
                entry("write-off", 30_000L, DebtCalculator.AllocationRole.REDUCE_MINE),
            ),
        )

        assertEquals(mapOf("lend" to 60_000L), their)
        assertEquals(mapOf("borrow" to 20_000L), mine)
    }

    @Test
    fun `переплата не уводит остаток операции в минус`() {
        // Должен был 50 000, вернул 80 000: долг закрыт, излишек пропадает.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -80_000L, DebtCalculator.AllocationRole.REDUCE_THEIR),
            ),
        )

        assertEquals(mapOf("lend" to 0L), remaining)
    }

    @Test
    fun `начальный остаток поглощает погашение раньше поздних долгов`() {
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("opening", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("lend", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -100_000L, DebtCalculator.AllocationRole.REDUCE_THEIR),
            ),
        )

        assertEquals(
            mapOf("opening" to 0L, "lend" to 50_000L),
            remaining,
        )
    }

    @Test
    fun `погашение с целью гасит целевой долг раньше старого`() {
        // Привязка к свежему долгу: FIFO не задаёт порядок, гасится цель.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend-1", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("lend-2", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -30_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "lend-2"),
            ),
        )

        assertEquals(
            mapOf("lend-1" to 100_000L, "lend-2" to 20_000L),
            remaining,
        )
    }

    @Test
    fun `излишек после закрытия цели продолжает fifo`() {
        // Цель 50 000, погашение 80 000: цель закрыта, остаток гасит следующий долг.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend-1", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("lend-2", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -80_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "lend-2"),
            ),
        )

        assertEquals(
            mapOf("lend-1" to 70_000L, "lend-2" to 0L),
            remaining,
        )
    }

    @Test
    fun `несуществующая цель игнорируется, работает обычный fifo`() {
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -30_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "gone"),
            ),
        )

        assertEquals(mapOf("lend" to 70_000L), remaining)
    }

    @Test
    fun `цель чужой стороны не перехватывает погашение`() {
        // Цель с другой стороны пары гасить нельзя: работает обычный FIFO.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("borrow", -50_000L, DebtCalculator.AllocationRole.OPEN_MINE),
                entry("repay", -30_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "borrow"),
            ),
        )

        assertEquals(
            mapOf("lend" to 70_000L, "borrow" to 50_000L),
            remaining,
        )
    }

    @Test
    fun `частично погашенная цель сохраняет своё место в очереди`() {
        // Цель lend-2 (не первая в очереди) погашена частично и остаётся на
        // своей позиции: следующее погашение без цели идёт lend-1 → lend-2 →
        // lend-3, а не перепрыгивает частично погашенную цель.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("lend-1", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("lend-2", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("lend-3", 40_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay-1", -30_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "lend-2"),
                entry("repay-2", -140_000L, DebtCalculator.AllocationRole.REDUCE_THEIR),
            ),
        )

        assertEquals(
            mapOf("lend-1" to 0L, "lend-2" to 0L, "lend-3" to 20_000L),
            remaining,
        )
    }

    @Test
    fun `частично погашенная цель моей стороны тоже ждёт своей очереди`() {
        // Зеркало: REDUCE_MINE гасит мои долги по тем же правилам очереди.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("borrow-1", -100_000L, DebtCalculator.AllocationRole.OPEN_MINE),
                entry("borrow-2", -50_000L, DebtCalculator.AllocationRole.OPEN_MINE),
                entry("borrow-3", -40_000L, DebtCalculator.AllocationRole.OPEN_MINE),
                entry("repay-1", 30_000L, DebtCalculator.AllocationRole.REDUCE_MINE, targetId = "borrow-2"),
                entry("repay-2", 140_000L, DebtCalculator.AllocationRole.REDUCE_MINE),
            ),
        )

        assertEquals(
            mapOf("borrow-1" to 0L, "borrow-2" to 0L, "borrow-3" to 20_000L),
            remaining,
        )
    }

    /* ------------------ Отложенная цель (излишек к будущему долгу) ------------------ */

    private fun share(
        reducerId: String,
        loanId: String,
        amountMinor: Long,
        deferred: Boolean,
    ) = DebtCalculator.AllocationShare(reducerId, loanId, amountMinor, deferred)

    @Test
    fun `излишек сверх открытых долгов откладывается к будущей цели`() {
        // Платёж 80 000 гасит старый долг 50 000, излишек 30 000 ждёт будущую
        // цель: при её открытии долг стартует уже частично погашенным.
        val result = DebtCalculator.allocate(
            listOf(
                entry("lend-1", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -80_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "lend-2"),
                entry("lend-2", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
            ),
        )

        assertEquals(
            mapOf("lend-1" to 0L, "lend-2" to 20_000L),
            result.remainders,
        )
        assertEquals(
            listOf(
                share("repay", "lend-1", 50_000L, deferred = false),
                share("repay", "lend-2", 30_000L, deferred = true),
            ),
            result.shares,
        )
    }

    @Test
    fun `отложенная цель гасится не выше своего долга, излишек остаётся`() {
        // Цель 50 000, перенос 80 000: целевой долг закрыт, 30 000 сверх него
        // ни в остатки, ни в доли не попадают — видимый излишек записи.
        val result = DebtCalculator.allocate(
            listOf(
                entry("lend-1", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay", -180_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "lend-2"),
                entry("lend-2", 50_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
            ),
        )

        assertEquals(
            mapOf("lend-1" to 0L, "lend-2" to 0L),
            result.remainders,
        )
        assertEquals(
            listOf(
                share("repay", "lend-1", 100_000L, deferred = false),
                share("repay", "lend-2", 50_000L, deferred = true),
            ),
            result.shares,
        )
    }

    @Test
    fun `несколько переносов к одной цели гасятся в порядке записей`() {
        // Два платежа принесли по 60 000, цель 90 000: первый перенос гасится
        // целиком, второй — остатком, 30 000 остаются его излишком.
        val result = DebtCalculator.allocate(
            listOf(
                entry("repay-1", -60_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "lend"),
                entry("repay-2", -60_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "lend"),
                entry("lend", 90_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
            ),
        )

        assertEquals(
            mapOf("lend" to 0L),
            result.remainders,
        )
        assertEquals(
            listOf(
                share("repay-1", "lend", 60_000L, deferred = true),
                share("repay-2", "lend", 30_000L, deferred = true),
            ),
            result.shares,
        )
    }

    @Test
    fun `излишек отправленного погашения откладывается к будущему займу`() {
        // Зеркало: REDUCE_MINE гасит мои заёмы, излишек ждёт будущий заём.
        val result = DebtCalculator.allocate(
            listOf(
                entry("borrow-1", -50_000L, DebtCalculator.AllocationRole.OPEN_MINE),
                entry("repay-out", 80_000L, DebtCalculator.AllocationRole.REDUCE_MINE, targetId = "borrow-2"),
                entry("borrow-2", -50_000L, DebtCalculator.AllocationRole.OPEN_MINE),
            ),
        )

        assertEquals(
            mapOf("borrow-1" to 0L, "borrow-2" to 20_000L),
            result.remainders,
        )
        assertEquals(
            listOf(
                share("repay-out", "borrow-1", 50_000L, deferred = false),
                share("repay-out", "borrow-2", 30_000L, deferred = true),
            ),
            result.shares,
        )
    }

    @Test
    fun `уже погашенная цель излишек не откладывает`() {
        // Цель открылась раньше и закрыта до платежа: её привязка игнорируется,
        // излишек пропадает — перенос возможен только к не встречавшейся цели.
        val result = DebtCalculator.allocate(
            listOf(
                entry("lend", 100_000L, DebtCalculator.AllocationRole.OPEN_THEIR),
                entry("repay-1", -100_000L, DebtCalculator.AllocationRole.REDUCE_THEIR),
                entry("repay-2", -30_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "lend"),
            ),
        )

        assertEquals(
            mapOf("lend" to 0L),
            result.remainders,
        )
        assertEquals(
            listOf(share("repay-1", "lend", 100_000L, deferred = false)),
            result.shares,
        )
    }

    @Test
    fun `будущая цель чужой стороны излишек не получает`() {
        // Цель откроется позже на чужой стороне: перенос не случится, обычный
        // FIFO и излишек сверх долгов своей стороны — как раньше.
        val remaining = DebtCalculator.allocation(
            listOf(
                entry("repay", -80_000L, DebtCalculator.AllocationRole.REDUCE_THEIR, targetId = "borrow"),
                entry("borrow", -50_000L, DebtCalculator.AllocationRole.OPEN_MINE),
            ),
        )

        assertEquals(
            mapOf("borrow" to 50_000L),
            remaining,
        )
    }
}

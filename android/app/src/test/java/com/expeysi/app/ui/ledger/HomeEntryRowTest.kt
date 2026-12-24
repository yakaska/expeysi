package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.DebtMovementSummary
import com.expeysi.app.data.ledger.OperationMovement
import com.expeysi.core.ledger.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

class HomeEntryRowTest {

    private fun event(
        type: EventType,
        accountAmount: Long? = null,
        debtAmount: Long? = null,
    ) = DebtEventSummary(
        id = UUID.randomUUID(),
        type = type,
        date = 0L,
        note = "",
        accountMovements = accountAmount?.let {
            listOf(OperationMovement(UUID.randomUUID(), it, "RUB"))
        }.orEmpty(),
        categoryAllocations = emptyList(),
        debtMovements = debtAmount?.let {
            listOf(DebtMovementSummary(UUID.randomUUID(), it, "RUB"))
        }.orEmpty(),
        updatedAt = 0L,
    )

    @Test
    fun `borrowed and issued money use opposite directions`() {
        assertEquals(true, debtCashIncoming(event(EventType.DEBT_BORROW)))
        assertEquals(false, debtCashIncoming(event(EventType.DEBT_LEND)))
    }

    @Test
    fun `repayment direction follows account money movement`() {
        assertEquals(
            true,
            debtCashIncoming(event(EventType.DEBT_REPAYMENT, accountAmount = 100)),
        )
        assertEquals(
            false,
            debtCashIncoming(event(EventType.DEBT_REPAYMENT, accountAmount = -100)),
        )
    }

    @Test
    fun `repayment without account movement uses debt direction`() {
        assertEquals(
            true,
            debtCashIncoming(event(EventType.DEBT_REPAYMENT, debtAmount = -100)),
        )
        assertEquals(
            false,
            debtCashIncoming(event(EventType.DEBT_REPAYMENT, debtAmount = 100)),
        )
    }

    @Test
    fun `write-off and offset keep their existing presentation`() {
        assertNull(
            debtCashIncoming(
                event(
                    EventType.DEBT_WRITE_OFF,
                    debtAmount = -100,
                ),
            ),
        )
        assertNull(
            debtCashIncoming(
                event(
                    EventType.DEBT_OFFSET,
                    debtAmount = -100,
                ),
            ),
        )
        assertNull(debtCashIncoming(event(EventType.OPENING_BALANCE, accountAmount = 100)))
    }
}

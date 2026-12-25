package com.expeysi.app.ui.ledger

import com.expeysi.app.data.ledger.DebtEventSummary
import com.expeysi.app.data.ledger.OperationAllocation
import com.expeysi.app.data.ledger.OperationMovement
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import java.util.UUID

class TransfersReportModelTest {

    private val feeCategory = UUID.randomUUID()

    private fun transfer(
        source: UUID,
        target: UUID,
        debit: Long,
        credit: Long,
        sourceFee: Long = 0L,
        targetFee: Long = 0L,
        sourceCurrency: String = "RUB",
        targetCurrency: String = "RUB",
        date: LocalDate = LocalDate.of(2026, 1, 5),
    ): DebtEventSummary {
        val fees = buildList {
            if (sourceFee > 0L) {
                add(
                    OperationAllocation(
                        feeCategory,
                        sourceFee,
                        sourceCurrency,
                        Direction.EXPENSE,
                        AllocationRole.SOURCE_FEE,
                    ),
                )
            }
            if (targetFee > 0L) {
                add(
                    OperationAllocation(
                        feeCategory,
                        targetFee,
                        targetCurrency,
                        Direction.EXPENSE,
                        AllocationRole.TARGET_FEE,
                    ),
                )
            }
        }
        return DebtEventSummary(
            id = UUID.randomUUID(),
            type = EventType.TRANSFER,
            date = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            note = "",
            accountMovements = listOf(
                OperationMovement(source, -debit, sourceCurrency),
                OperationMovement(target, credit, targetCurrency),
            ),
            categoryAllocations = fees,
            debtMovements = emptyList(),
            updatedAt = 0L,
        )
    }

    @Test
    fun `directions are aggregated separately and volume excludes fees`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val records = listOf(
            transfer(a, b, debit = 210L, credit = 190L, sourceFee = 10L, targetFee = 10L),
            transfer(a, b, debit = 105L, credit = 100L, sourceFee = 5L),
            transfer(b, a, debit = 60L, credit = 55L, sourceFee = 5L),
        ).toTransferRecords()

        val analytics = buildTransferAnalytics(records, "RUB")

        assertEquals(355L, analytics.summary.volumeMinor)
        assertEquals(375L, analytics.summary.debitsMinor)
        assertEquals(345L, analytics.summary.creditsMinor)
        assertEquals(30L, analytics.summary.feesMinor)
        assertEquals(3, analytics.summary.transferCount)
        assertTrue(analytics.summary.feesReconcileWithDebits)
        assertEquals(2, analytics.flows.size)
        assertEquals(300L, analytics.flows.first { it.sourceAccountId == a && it.targetAccountId == b }.volumeMinor)
        assertEquals(2, analytics.flows.first { it.sourceAccountId == a && it.targetAccountId == b }.transferCount)
        assertEquals(25L, analytics.flows.first { it.sourceAccountId == a && it.targetAccountId == b }.feesMinor)
        assertEquals(55L, analytics.flows.first { it.sourceAccountId == b && it.targetAccountId == a }.volumeMinor)
    }

    @Test
    fun `cross-currency transfer is excluded from comparable analytics`() {
        val rubSource = UUID.randomUUID()
        val rubTarget = UUID.randomUUID()
        val usdTarget = UUID.randomUUID()
        val records = listOf(
            transfer(rubSource, rubTarget, debit = 100L, credit = 100L),
            transfer(
                rubSource,
                usdTarget,
                debit = 110L,
                credit = 100L,
                sourceFee = 10L,
                sourceCurrency = "RUB",
                targetCurrency = "USD",
            ),
        ).toTransferRecords()

        val analytics = buildTransferAnalytics(records, "RUB")

        assertEquals(1, analytics.summary.transferCount)
        assertEquals(100L, analytics.summary.volumeMinor)
        assertEquals(0L, analytics.summary.feesMinor)
        assertEquals(1, analytics.crossCurrencyCount)
        assertEquals(1, analytics.flows.size)
        assertEquals(rubSource to rubTarget, analytics.flows.single().let { it.sourceAccountId to it.targetAccountId })
        assertEquals(mapOf("RUB" to 10L), records.last().feesByCurrency())
    }

    @Test
    fun `filtering by account keeps both legs of a matching transfer`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val c = UUID.randomUUID()
        val records = listOf(
            transfer(a, b, debit = 100L, credit = 100L),
            transfer(b, c, debit = 50L, credit = 50L),
        ).toTransferRecords()

        val filtered = records.filterByAccount(b)

        assertEquals(2, filtered.size)
        assertTrue(filtered.all { it.sourceAccountId == b || it.targetAccountId == b })
        assertEquals(1, records.filterByAccount(a).size)
        assertEquals(2, records.filterByAccount(null).size)
    }

    @Test
    fun `fee percent is safe for zero debits and formats fractional share`() {
        assertEquals("9.5%", transferFeePercentOfDebited(20L, 210L, Locale.US))
        assertNull(transferFeePercentOfDebited(0L, 0L, Locale.US))
        assertNull(transferFeePercentOfDebited(10L, 0L, Locale.US))
    }

    @Test
    fun `volume excludes fees while debits include source fee`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val analytics = buildTransferAnalytics(
            listOf(
                transfer(a, b, debit = 1220L, credit = 1200L, sourceFee = 10L, targetFee = 10L),
            ).toTransferRecords(),
            "RUB",
        )
        assertEquals(1210L, analytics.summary.volumeMinor)
        assertEquals(1220L, analytics.summary.debitsMinor)
        assertEquals(1200L, analytics.summary.creditsMinor)
        assertEquals(20L, analytics.summary.feesMinor)
        assertEquals("1.6%", transferFeePercentOfDebited(20L, 1220L, Locale.US))
    }

    @Test
    fun `dynamics buckets use the requested calendar unit`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val records = listOf(
            transfer(a, b, debit = 110L, credit = 90L, sourceFee = 10L, targetFee = 10L, date = LocalDate.of(2026, 1, 5)),
            transfer(a, b, debit = 50L, credit = 50L, date = LocalDate.of(2026, 1, 20)),
        ).toTransferRecords()

        val daily = buildTransferDynamics(records, "RUB", TransferBucketSize.DAY, ZoneOffset.UTC)
        val monthly = buildTransferDynamics(records, "RUB", TransferBucketSize.MONTH, ZoneOffset.UTC)

        assertEquals(2, daily.size)
        assertEquals(110L, daily.first().debitsMinor)
        assertEquals(90L, daily.first().creditsMinor)
        assertEquals(20L, daily.first().feesMinor)
        assertEquals(2, daily.sumOf { it.count })
        assertEquals(1, monthly.size)
        assertEquals(LocalDate.of(2026, 1, 1), monthly.single().start)
        assertEquals(160L, monthly.single().debitsMinor)
        assertEquals(140L, monthly.single().creditsMinor)
    }

    @Test
    fun `sankey layout keeps nodes separate and hit-tests flows`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val c = UUID.randomUUID()
        val flows = listOf(
            TransferSankeyFlowInput("ab", a, b, 60L),
            TransferSankeyFlowInput("ac", a, c, 40L),
            TransferSankeyFlowInput("bc", b, c, 30L),
        )

        val layout = computeTransferSankeyLayout(
            flows = flows,
            width = 320f,
            height = 240f,
            labelAreaWidth = 80f,
            nodeBarWidth = 5f,
            gap = 24f,
        )

        assertEquals(2, layout.sourceNodes.size)
        assertEquals(2, layout.targetNodes.size)
        assertTrue(layout.sourceNodes.zipWithNext().all { (first, second) -> first.top + first.height <= second.top })
        assertTrue(layout.targetNodes.zipWithNext().all { (first, second) -> first.top + first.height <= second.top })
        assertEquals(a, layout.sourceNodes.first().accountId)
        val hit = hitTestTransferSankeyFlow(
            layout = layout,
            x = layout.flows.first().sourceX + 4f,
            y = (layout.flows.first().sourceTop + layout.flows.first().sourceBottom) / 2f,
            slop = 2f,
        )
        assertEquals(layout.flows.first().id, hit?.id)
        assertNull(hitTestTransferSankeyFlow(layout, x = -20f, y = -20f, slop = 2f))
    }

    @Test
    fun `empty transfers produce zero analytics and no chart`() {
        val analytics = buildTransferAnalytics(emptyList(), "RUB")
        assertEquals(0L, analytics.summary.volumeMinor)
        assertEquals(0, analytics.summary.transferCount)
        assertTrue(analytics.flows.isEmpty())
        assertFalse(analytics.summary.feesReconcileWithDebits)
        val layout = computeTransferSankeyLayout(
            flows = emptyList(),
            width = 320f,
            height = 240f,
            labelAreaWidth = 80f,
            nodeBarWidth = 5f,
            gap = 24f,
        )
        assertTrue(layout.flows.isEmpty())
    }

    @Test
    fun `sankey thickness is linear even for strongly different flows`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val c = UUID.randomUUID()
        val d = UUID.randomUUID()
        val flows = listOf(
            TransferSankeyFlowInput("large", a, b, 1010L),
            TransferSankeyFlowInput("small-1", a, c, 100L),
            TransferSankeyFlowInput("small-2", a, d, 100L),
        )
        val layout = computeTransferSankeyLayout(
            flows = flows,
            width = 320f,
            height = 260f,
            labelAreaWidth = 80f,
            nodeBarWidth = 5f,
            gap = 24f,
        )
        val byId = layout.flows.associateBy { it.id }
        val large = byId.getValue("large").thickness
        val small = byId.getValue("small-1").thickness
        assertEquals(10.1f, large / small, 0.02f)
        val source = layout.sourceNodes.single { it.accountId == a }
        assertEquals(layout.flows.sumOf { it.thickness.toDouble() }.toFloat(), source.height, 0.05f)
    }

    @Test
    fun `tiny sankey flow keeps proportion but gets enlarged hit area`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val c = UUID.randomUUID()
        val layout = computeTransferSankeyLayout(
            flows = listOf(
                TransferSankeyFlowInput("large", a, b, 10_000L),
                TransferSankeyFlowInput("tiny", a, c, 1L),
            ),
            width = 320f,
            height = 2000f,
            labelAreaWidth = 80f,
            nodeBarWidth = 5f,
            gap = 24f,
        )
        val large = layout.flows.first { it.id == "large" }
        val tiny = layout.flows.first { it.id == "tiny" }
        assertTrue(tiny.thickness > 0f)
        assertEquals(10_000f, large.thickness / tiny.thickness, 5f)
        val hit = hitTestTransferSankeyFlow(
            layout = layout,
            x = tiny.sourceX + 2f,
            y = (tiny.sourceTop + tiny.sourceBottom) / 2f,
            slop = 2f,
        )
        assertEquals("tiny", hit?.id)
    }

    @Test
    fun `opposite routes share one order and cross naturally`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val layout = computeTransferSankeyLayout(
            flows = listOf(
                TransferSankeyFlowInput("ab", a, b, 60L),
                TransferSankeyFlowInput("ba", b, a, 40L),
            ),
            width = 320f,
            height = 200f,
            labelAreaWidth = 80f,
            nodeBarWidth = 5f,
            gap = 24f,
        )
        val sourceOrder = layout.sourceNodes.map { it.accountId }
        val targetOrder = layout.targetNodes.map { it.accountId }
        assertEquals(sourceOrder, targetOrder)
        assertEquals(sourceOrder, layout.accountOrder)
        val ab = layout.flows.first { it.id == "ab" }
        val ba = layout.flows.first { it.id == "ba" }
        fun centerY(flow: TransferSankeyFlowGeometry, t: Float): Float {
            val sourceCenter = (flow.sourceTop + flow.sourceBottom) / 2f
            val targetCenter = (flow.targetTop + flow.targetBottom) / 2f
            return cubicBezier(t, sourceCenter, sourceCenter, targetCenter, targetCenter)
        }
        val leftDelta = centerY(ab, 0.25f) - centerY(ba, 0.25f)
        val rightDelta = centerY(ab, 0.75f) - centerY(ba, 0.75f)
        assertTrue(leftDelta * rightDelta < 0f)
    }

    @Test
    fun `sankey shares one stable order for two to ten accounts`() {
        listOf(2, 3, 5, 10).forEach { count ->
            val accounts = List(count) { UUID.randomUUID() }
            val pairs = linkedSetOf<Pair<Int, Int>>()
            for (i in 0 until count) {
                pairs += i to (i + 1) % count
                if (i % 2 == 0 || count == 2) pairs += (i + 1) % count to i
                if (count >= 3) {
                    pairs += i to (i + 2) % count
                    if (i % 3 == 0) pairs += (i + 2) % count to i
                }
            }
            val flows = pairs.mapIndexed { index, (from, to) ->
                TransferSankeyFlowInput(
                    id = "flow-$index",
                    sourceAccountId = accounts[from],
                    targetAccountId = accounts[to],
                    amountMinor = (index + 1) * 70L + from * 11L + to * 5L,
                )
            }
            fun compute() = computeTransferSankeyLayout(
                flows = flows,
                width = 320f,
                height = 640f,
                labelAreaWidth = 80f,
                nodeBarWidth = 5f,
                gap = 24f,
            )
            val layout = compute()
            val sourceOrder = layout.sourceNodes.map { it.accountId }
            val targetOrder = layout.targetNodes.map { it.accountId }
            assertEquals(layout.accountOrder.filter { it in sourceOrder.toSet() }, sourceOrder)
            assertEquals(layout.accountOrder.filter { it in targetOrder.toSet() }, targetOrder)
            assertEquals(
                sourceOrder.filter { it in targetOrder.toSet() },
                targetOrder.filter { it in sourceOrder.toSet() },
            )
            assertEquals(count, layout.accountOrder.size)
            val again = compute()
            assertEquals(layout.sourceNodes, again.sourceNodes)
            assertEquals(layout.targetNodes, again.targetNodes)
            assertEquals(layout.flows, again.flows)
            val ratios = layout.flows.map { it.thickness / it.amountMinor.toFloat() }
            ratios.forEach { assertEquals(ratios.first(), it, ratios.first() * 0.001f + 0.0001f) }
            layout.sourceNodes.forEach { node ->
                val slices = layout.flows
                    .filter { it.sourceAccountId == node.accountId }
                    .sortedBy { it.sourceTop }
                assertEquals(node.top, slices.first().sourceTop, 0.01f)
                assertEquals(node.top + node.height, slices.last().sourceBottom, 0.05f)
                slices.zipWithNext().forEach { (first, second) ->
                    assertEquals(first.sourceBottom, second.sourceTop, 0.01f)
                }
            }
            layout.targetNodes.forEach { node ->
                val slices = layout.flows
                    .filter { it.targetAccountId == node.accountId }
                    .sortedBy { it.targetTop }
                assertEquals(node.top, slices.first().targetTop, 0.01f)
                assertEquals(node.top + node.height, slices.last().targetBottom, 0.05f)
            }
        }
    }

    @Test
    fun `sankey labels avoid overlap and hidden ones appear when selected`() {
        val accounts = List(4) { UUID.randomUUID() }
        val flows = buildList {
            accounts.indices.forEach { from ->
                accounts.indices.forEach { to ->
                    if (from != to) {
                        add(TransferSankeyFlowInput("$from-$to", accounts[from], accounts[to], 100L))
                    }
                }
            }
        }
        val layout = computeTransferSankeyLayout(
            flows = flows,
            width = 320f,
            height = 120f,
            labelAreaWidth = 80f,
            nodeBarWidth = 5f,
            gap = 24f,
        )
        fun overlaps(
            first: TransferSankeyLabelPlacement,
            second: TransferSankeyLabelPlacement,
        ): Boolean =
            first.left < second.left + second.width &&
                second.left < first.left + first.width &&
                first.top < second.top + second.height &&
                second.top < first.top + first.height
        fun place(selectedFlowId: String? = null) = placeTransferSankeyLabels(
            layout = layout,
            labelWidth = 96f,
            labelHeight = 22f,
            horizontalPadding = 2f,
            margin = 2f,
            selectedFlowId = selectedFlowId,
        )
        val labels = place()
        assertEquals(labels, place())
        assertTrue(labels.isNotEmpty())
        assertTrue(labels.size < layout.flows.size)
        labels.forEachIndexed { index, first ->
            labels.drop(index + 1).forEach { second -> assertFalse(overlaps(first, second)) }
        }
        val hidden = layout.flows.first { flow -> labels.none { it.flowId == flow.id } }
        val selected = place(selectedFlowId = hidden.id)
        assertTrue(selected.any { it.flowId == hidden.id })
        selected.forEachIndexed { index, first ->
            selected.drop(index + 1).forEach { second -> assertFalse(overlaps(first, second)) }
        }
    }

    @Test
    fun `selected edge flow label is clamped into the chart`() {
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        val c = UUID.randomUUID()
        val d = UUID.randomUUID()
        val layout = computeTransferSankeyLayout(
            flows = listOf(
                TransferSankeyFlowInput("ab", a, b, 100L),
                TransferSankeyFlowInput("ba", b, a, 100L),
                TransferSankeyFlowInput("dc", d, c, 1L),
            ),
            width = 320f,
            height = 132f,
            labelAreaWidth = 80f,
            nodeBarWidth = 5f,
            gap = 24f,
        )
        fun place(selectedFlowId: String? = null) = placeTransferSankeyLabels(
            layout = layout,
            labelWidth = 96f,
            labelHeight = 22f,
            horizontalPadding = 2f,
            margin = 2f,
            selectedFlowId = selectedFlowId,
        )
        assertTrue(place().none { it.flowId == "dc" })
        val selected = place(selectedFlowId = "dc")
        val edge = selected.firstOrNull { it.flowId == "dc" }
        assertTrue(edge != null)
        assertTrue(edge!!.top >= 0f && edge.top + edge.height <= layout.height + 0.001f)
    }
}

package com.expeysi.app.ui.ledger

import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

internal data class TransferSankeyFlowInput(
    val id: String,
    val sourceAccountId: UUID,
    val targetAccountId: UUID,
    val amountMinor: Long,
)

internal data class TransferSankeyNode(
    val accountId: UUID,
    val top: Float,
    val height: Float,
)

internal data class TransferSankeyFlowGeometry(
    val id: String,
    val sourceAccountId: UUID,
    val targetAccountId: UUID,
    val amountMinor: Long,
    val sourceX: Float,
    val sourceTop: Float,
    val sourceBottom: Float,
    val targetX: Float,
    val targetTop: Float,
    val targetBottom: Float,
) {
    val thickness: Float get() = (sourceBottom - sourceTop).coerceAtLeast(0f)
}

internal data class TransferSankeyLayout(
    val width: Float,
    val height: Float,
    val sourceBarX: Float,
    val targetBarX: Float,
    val nodeBarWidth: Float,
    val sourceNodes: List<TransferSankeyNode>,
    val targetNodes: List<TransferSankeyNode>,
    val flows: List<TransferSankeyFlowGeometry>,
)

/**
 * Чистая геометрия двухколоночной Sankey-диаграммы. Толщина каждого потока
 * использует единый линейный коэффициент по всей диаграмме; высота узла равна
 * сумме толщин его потоков. Подписи вынесены в Compose-слой, поэтому маленькие
 * потоки не получают искусственную минимальную толщину.
 */
internal fun computeTransferSankeyLayout(
    flows: List<TransferSankeyFlowInput>,
    width: Float,
    height: Float,
    labelAreaWidth: Float,
    nodeBarWidth: Float,
    gap: Float,
    minFlowThickness: Float = 0f,
): TransferSankeyLayout {
    if (flows.isEmpty() || width <= 0f || height <= 0f) {
        return TransferSankeyLayout(
            width = width,
            height = height,
            sourceBarX = labelAreaWidth,
            targetBarX = width - labelAreaWidth - nodeBarWidth,
            nodeBarWidth = nodeBarWidth,
            sourceNodes = emptyList(),
            targetNodes = emptyList(),
            flows = emptyList(),
        )
    }
    val sourceTotals = flows.groupBy { it.sourceAccountId }
        .mapValues { (_, rows) -> rows.sumOf { it.amountMinor } }
    val targetTotals = flows.groupBy { it.targetAccountId }
        .mapValues { (_, rows) -> rows.sumOf { it.amountMinor } }
    var sourceOrder = sourceTotals.entries
        .sortedWith(compareByDescending<Map.Entry<UUID, Long>> { it.value }.thenBy { it.key.toString() })
        .map { it.key }
    var targetOrder = targetTotals.entries
        .sortedWith(compareByDescending<Map.Entry<UUID, Long>> { it.value }.thenBy { it.key.toString() })
        .map { it.key }

    // Barycentric ordering: несколько проходов снижают число пересечений,
    // но зависят только от данных диаграммы, не от выбранного потока.
    repeat(BARYCENTRIC_PASSES) {
        val sourceIndex = sourceOrder.withIndex().associate { (index, id) -> id to index }
        targetOrder = targetOrder.sortedWith(
            compareBy<UUID> { id ->
                targetBarycenter(id, flows, sourceIndex)
            }.thenByDescending { targetTotals.getValue(it) }.thenBy { it.toString() },
        )
        val targetIndex = targetOrder.withIndex().associate { (index, id) -> id to index }
        sourceOrder = sourceOrder.sortedWith(
            compareBy<UUID> { id ->
                sourceBarycenter(id, flows, targetIndex)
            }.thenByDescending { sourceTotals.getValue(it) }.thenBy { it.toString() },
        )
    }

    val maxNodes = max(sourceOrder.size, targetOrder.size)
    val usableFlowHeight = (height - gap * (maxNodes - 1).coerceAtLeast(0)).coerceAtLeast(1f)
    val scale = solveFlowScale(
        amounts = flows.map { it.amountMinor },
        usableHeight = usableFlowHeight,
        minThickness = minFlowThickness.coerceAtLeast(0f),
    )
    fun thickness(flow: TransferSankeyFlowInput): Float =
        max(flow.amountMinor * scale, minFlowThickness.coerceAtLeast(0f))
    val sourceHeights = sourceOrder.map { sourceId ->
        flows.filter { it.sourceAccountId == sourceId }.sumOf { thickness(it).toDouble() }.toFloat()
    }
    val targetHeights = targetOrder.map { targetId ->
        flows.filter { it.targetAccountId == targetId }.sumOf { thickness(it).toDouble() }.toFloat()
    }
    val sourceNodes = placeNodes(sourceOrder, sourceHeights, height, gap)
    val targetNodes = placeNodes(targetOrder, targetHeights, height, gap)
    val sourceIndex = sourceOrder.withIndex().associate { (index, id) -> id to index }
    val targetIndex = targetOrder.withIndex().associate { (index, id) -> id to index }
    val sourceById = sourceNodes.associateBy { it.accountId }
    val targetById = targetNodes.associateBy { it.accountId }

    val sourceSlices = mutableMapOf<String, Pair<Float, Float>>()
    val targetSlices = mutableMapOf<String, Pair<Float, Float>>()
    sourceNodes.forEach { node ->
        val rows = flows.filter { it.sourceAccountId == node.accountId }
            .sortedBy { targetIndex.getValue(it.targetAccountId) }
        var used = node.top
        rows.forEach { flow ->
            val flowThickness = thickness(flow)
            sourceSlices[flow.id] = used to (used + flowThickness)
            used += flowThickness
        }
    }
    targetNodes.forEach { node ->
        val rows = flows.filter { it.targetAccountId == node.accountId }
            .sortedBy { sourceIndex.getValue(it.sourceAccountId) }
        var used = node.top
        rows.forEach { flow ->
            val flowThickness = thickness(flow)
            targetSlices[flow.id] = used to (used + flowThickness)
            used += flowThickness
        }
    }
    val sourceX = labelAreaWidth + nodeBarWidth
    val targetX = width - labelAreaWidth - nodeBarWidth
    val geometry = flows
        .sortedWith(
            compareBy<TransferSankeyFlowInput> { sourceIndex.getValue(it.sourceAccountId) }
                .thenBy { targetIndex.getValue(it.targetAccountId) }
                .thenBy { it.id },
        )
        .map { flow ->
            val sourceSlice = sourceSlices.getValue(flow.id)
            val targetSlice = targetSlices.getValue(flow.id)
            val sourceNode = sourceById.getValue(flow.sourceAccountId)
            val targetNode = targetById.getValue(flow.targetAccountId)
            TransferSankeyFlowGeometry(
                id = flow.id,
                sourceAccountId = flow.sourceAccountId,
                targetAccountId = flow.targetAccountId,
                amountMinor = flow.amountMinor,
                sourceX = sourceX,
                sourceTop = sourceSlice.first.coerceIn(sourceNode.top, sourceNode.top + sourceNode.height),
                sourceBottom = sourceSlice.second.coerceIn(sourceNode.top, sourceNode.top + sourceNode.height),
                targetX = targetX,
                targetTop = targetSlice.first.coerceIn(targetNode.top, targetNode.top + targetNode.height),
                targetBottom = targetSlice.second.coerceIn(targetNode.top, targetNode.top + targetNode.height),
            )
        }
    return TransferSankeyLayout(
        width = width,
        height = height,
        sourceBarX = labelAreaWidth,
        targetBarX = width - labelAreaWidth - nodeBarWidth,
        nodeBarWidth = nodeBarWidth,
        sourceNodes = sourceNodes,
        targetNodes = targetNodes,
        flows = geometry,
    )
}

private const val BARYCENTRIC_PASSES = 4

private fun solveFlowScale(
    amounts: List<Long>,
    usableHeight: Float,
    minThickness: Float,
): Float {
    val totalAmount = amounts.sumOf { it }.toDouble()
    if (totalAmount <= 0.0) return 0f
    var low = 0.0
    var high = usableHeight / totalAmount
    repeat(40) {
        val mid = (low + high) / 2.0
        val totalThickness = amounts.sumOf { amount ->
            max(amount * mid, minThickness.toDouble())
        }
        if (totalThickness > usableHeight) high = mid else low = mid
    }
    return ((low + high) / 2.0).toFloat()
}

private fun targetBarycenter(
    targetId: UUID,
    flows: List<TransferSankeyFlowInput>,
    sourceIndex: Map<UUID, Int>,
): Float {
    var weighted = 0f
    var total = 0L
    flows.forEach { flow ->
        if (flow.targetAccountId != targetId) return@forEach
        val index = sourceIndex[flow.sourceAccountId] ?: return@forEach
        weighted += index * flow.amountMinor.toFloat()
        total += flow.amountMinor
    }
    return if (total > 0L) weighted / total.toFloat() else Float.MAX_VALUE
}

private fun sourceBarycenter(
    sourceId: UUID,
    flows: List<TransferSankeyFlowInput>,
    targetIndex: Map<UUID, Int>,
): Float {
    var weighted = 0f
    var total = 0L
    flows.forEach { flow ->
        if (flow.sourceAccountId != sourceId) return@forEach
        val index = targetIndex[flow.targetAccountId] ?: return@forEach
        weighted += index * flow.amountMinor.toFloat()
        total += flow.amountMinor
    }
    return if (total > 0L) weighted / total.toFloat() else Float.MAX_VALUE
}

private fun placeNodes(
    order: List<UUID>,
    heights: List<Float>,
    height: Float,
    gap: Float,
): List<TransferSankeyNode> {
    val contentHeight = heights.sum() + gap * (heights.size - 1).coerceAtLeast(0)
    var y = ((height - contentHeight) / 2f).coerceAtLeast(0f)
    return order.mapIndexed { index, accountId ->
        val node = TransferSankeyNode(accountId = accountId, top = y, height = heights[index])
        y += heights[index] + gap
        node
    }
}

/** Попадание пальца в плавную ленту потока; увеличивает зону выбора, не толщину. */
internal fun hitTestTransferSankeyFlow(
    layout: TransferSankeyLayout,
    x: Float,
    y: Float,
    slop: Float = 0f,
): TransferSankeyFlowGeometry? {
    var best: TransferSankeyFlowGeometry? = null
    var bestDistance = Float.MAX_VALUE
    layout.flows.forEach { flow ->
        if (x < flow.sourceX - slop || x > flow.targetX + slop) return@forEach
        val clippedX = x.coerceIn(flow.sourceX, flow.targetX)
        val t = solveBezierT(clippedX, flow.sourceX, flow.targetX)
        val top = cubicBezier(t, flow.sourceTop, flow.sourceTop, flow.targetTop, flow.targetTop)
        val bottom = cubicBezier(t, flow.sourceBottom, flow.sourceBottom, flow.targetBottom, flow.targetBottom)
        val low = min(top, bottom) - slop
        val high = max(top, bottom) + slop
        if (y in low..high) {
            val distance = abs(y - (top + bottom) / 2f)
            if (distance < bestDistance) {
                bestDistance = distance
                best = flow
            }
        }
    }
    return best
}

internal fun cubicBezier(t: Float, p0: Float, p1: Float, p2: Float, p3: Float): Float {
    val u = 1f - t
    return u * u * u * p0 + 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t * p3
}

private fun solveBezierT(x: Float, start: Float, end: Float): Float {
    if (end <= start) return 0f
    val mid = (start + end) / 2f
    var low = 0f
    var high = 1f
    repeat(24) {
        val t = (low + high) / 2f
        val candidate = cubicBezier(t, start, mid, mid, end)
        if (candidate < x) low = t else high = t
    }
    return (low + high) / 2f
}

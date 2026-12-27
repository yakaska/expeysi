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
    /** Единый порядок счетов: обе колонки используют его без перестановки. */
    val accountOrder: List<UUID>,
    val sourceNodes: List<TransferSankeyNode>,
    val targetNodes: List<TransferSankeyNode>,
    val flows: List<TransferSankeyFlowGeometry>,
)

/** Прямоугольник подписи суммы, размещённый на свободном участке кривой потока. */
internal data class TransferSankeyLabelPlacement(
    val flowId: String,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/**
 * Чистая геометрия двухколоночной Sankey-диаграммы. Обе колонки используют
 * единый детерминированный порядок счетов, поэтому встречные переводы
 * пересекаются естественно. Толщина каждого потока рассчитана по одному
 * линейному коэффициенту; высота узла равна сумме толщин его потоков.
 * Минимальной толщины у потоков нет, а подписи вынесены в Compose-слой.
 */
internal fun computeTransferSankeyLayout(
    flows: List<TransferSankeyFlowInput>,
    width: Float,
    height: Float,
    labelAreaWidth: Float,
    nodeBarWidth: Float,
    gap: Float,
): TransferSankeyLayout {
    if (flows.isEmpty() || width <= 0f || height <= 0f) {
        return TransferSankeyLayout(
            width = width,
            height = height,
            sourceBarX = labelAreaWidth,
            targetBarX = width - labelAreaWidth - nodeBarWidth,
            nodeBarWidth = nodeBarWidth,
            accountOrder = emptyList(),
            sourceNodes = emptyList(),
            targetNodes = emptyList(),
            flows = emptyList(),
        )
    }
    val sourceIds = flows.mapTo(mutableSetOf()) { it.sourceAccountId }
    val targetIds = flows.mapTo(mutableSetOf()) { it.targetAccountId }

    // Единый порядок для обеих колонок: суммарный оборот счёта, затем UUID.
    // Минимизация пересечений намеренно не выполняется: направления переводов
    // должны читаться по диаграмме, даже если ленты при этом пересекаются.
    val accountTotals = mutableMapOf<UUID, Long>()
    flows.forEach { flow ->
        val amount = flow.amountMinor.coerceAtLeast(0L)
        accountTotals.merge(flow.sourceAccountId, amount, Long::plus)
        accountTotals.merge(flow.targetAccountId, amount, Long::plus)
    }
    val accountOrder = accountTotals.entries
        .sortedWith(
            compareByDescending<Map.Entry<UUID, Long>> { it.value }
                .thenBy { it.key.toString() },
        )
        .map { it.key }
    val sourceOrder = accountOrder.filter { it in sourceIds }
    val targetOrder = accountOrder.filter { it in targetIds }

    val maxNodes = max(sourceOrder.size, targetOrder.size)
    val usableFlowHeight = (height - gap * (maxNodes - 1).coerceAtLeast(0)).coerceAtLeast(1f)
    val totalAmount = flows.sumOf { it.amountMinor.coerceAtLeast(0L).toDouble() }
    // Один коэффициент на все потоки: без минимальной толщины и отдельной
    // нормализации по колонкам, иначе финансовые пропорции искажаются.
    val scale = if (totalAmount > 0.0) (usableFlowHeight / totalAmount).toFloat() else 0f
    fun thickness(flow: TransferSankeyFlowInput): Float =
        flow.amountMinor.coerceAtLeast(0L).toFloat() * scale
    val sourceHeights = sourceOrder.map { sourceId ->
        flows.filter { it.sourceAccountId == sourceId }
            .sumOf { thickness(it).toDouble() }.toFloat()
    }
    val targetHeights = targetOrder.map { targetId ->
        flows.filter { it.targetAccountId == targetId }
            .sumOf { thickness(it).toDouble() }.toFloat()
    }
    val sourceNodes = placeNodes(sourceOrder, sourceHeights, height, gap)
    val targetNodes = placeNodes(targetOrder, targetHeights, height, gap)
    val accountRank = accountOrder.withIndex().associate { (index, id) -> id to index }
    val sourceById = sourceNodes.associateBy { it.accountId }
    val targetById = targetNodes.associateBy { it.accountId }

    val sourceSlices = mutableMapOf<String, Pair<Float, Float>>()
    val targetSlices = mutableMapOf<String, Pair<Float, Float>>()
    sourceNodes.forEach { node ->
        val rows = flows.filter { it.sourceAccountId == node.accountId }
            .sortedBy { accountRank.getValue(it.targetAccountId) }
        var used = node.top
        rows.forEach { flow ->
            val flowThickness = thickness(flow)
            sourceSlices[flow.id] = used to (used + flowThickness)
            used += flowThickness
        }
    }
    targetNodes.forEach { node ->
        val rows = flows.filter { it.targetAccountId == node.accountId }
            .sortedBy { accountRank.getValue(it.sourceAccountId) }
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
            compareBy<TransferSankeyFlowInput> { accountRank.getValue(it.sourceAccountId) }
                .thenBy { accountRank.getValue(it.targetAccountId) }
                .thenBy { it.id },
        )
        .map { flow ->
            val sourceSlice = sourceSlices.getValue(flow.id)
            val targetSlice = targetSlices.getValue(flow.id)
            TransferSankeyFlowGeometry(
                id = flow.id,
                sourceAccountId = flow.sourceAccountId,
                targetAccountId = flow.targetAccountId,
                amountMinor = flow.amountMinor,
                sourceX = sourceX,
                sourceTop = sourceSlice.first,
                sourceBottom = sourceSlice.second,
                targetX = targetX,
                targetTop = targetSlice.first,
                targetBottom = targetSlice.second,
            )
        }
    return TransferSankeyLayout(
        width = width,
        height = height,
        sourceBarX = labelAreaWidth,
        targetBarX = width - labelAreaWidth - nodeBarWidth,
        nodeBarWidth = nodeBarWidth,
        accountOrder = accountOrder,
        sourceNodes = sourceNodes,
        targetNodes = targetNodes,
        flows = geometry,
    )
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

/**
 * Жадно размещает подписи сумм вдоль кривых потоков. Кандидат — место, где
 * прямоугольник подписи не пересекает уже занятые подписи и не выходит за
 * границы диаграммы. Если места нет, подпись скрывается; выбранный поток
 * получает приоритет и показывается всегда.
 */
internal fun placeTransferSankeyLabels(
    layout: TransferSankeyLayout,
    labelWidth: Float,
    labelHeight: Float,
    horizontalPadding: Float = 0f,
    margin: Float = 0f,
    selectedFlowId: String? = null,
): List<TransferSankeyLabelPlacement> {
    if (layout.flows.isEmpty() || labelWidth <= 0f || labelHeight <= 0f) return emptyList()
    val orderedFlows = if (selectedFlowId == null) {
        layout.flows
    } else {
        layout.flows.sortedBy { it.id != selectedFlowId }
    }
    val step = (labelHeight / 2f).coerceAtLeast(1f)
    val placed = mutableListOf<TransferSankeyLabelPlacement>()
    orderedFlows.forEach { flow ->
        val firstLeft = flow.sourceX + horizontalPadding
        val lastLeft = flow.targetX - horizontalPadding - labelWidth
        val clampVertically = flow.id == selectedFlowId
        if (lastLeft < firstLeft) {
            if (clampVertically) {
                labelPlacement(layout, flow, firstLeft, labelWidth, labelHeight, clampVertically = true)
                    ?.let(placed::add)
            }
            return@forEach
        }
        var left = firstLeft
        var chosen: TransferSankeyLabelPlacement? = null
        while (true) {
            val candidate = labelPlacement(
                layout,
                flow,
                left,
                labelWidth,
                labelHeight,
                clampVertically = clampVertically,
            )
            if (candidate != null && placed.none { overlaps(it, candidate, margin) }) {
                chosen = candidate
                break
            }
            if (left >= lastLeft) break
            left = min(left + step, lastLeft)
        }
        if (chosen != null) {
            placed += chosen
        } else if (clampVertically) {
            // Подпись выбранного потока важнее остальных и показывается всегда.
            labelPlacement(layout, flow, firstLeft, labelWidth, labelHeight, clampVertically = true)
                ?.let(placed::add)
        }
    }
    return placed
}

private fun labelPlacement(
    layout: TransferSankeyLayout,
    flow: TransferSankeyFlowGeometry,
    left: Float,
    width: Float,
    height: Float,
    clampVertically: Boolean = false,
): TransferSankeyLabelPlacement? {
    val centerX = left + width / 2f
    val t = solveBezierT(centerX, flow.sourceX, flow.targetX)
    val sourceCenter = (flow.sourceTop + flow.sourceBottom) / 2f
    val targetCenter = (flow.targetTop + flow.targetBottom) / 2f
    val centerY = cubicBezier(t, sourceCenter, sourceCenter, targetCenter, targetCenter)
    val rawTop = centerY - height / 2f
    val top = if (clampVertically) {
        rawTop.coerceIn(0f, (layout.height - height).coerceAtLeast(0f))
    } else {
        if (rawTop < 0f || rawTop + height > layout.height) return null
        rawTop
    }
    return TransferSankeyLabelPlacement(
        flowId = flow.id,
        left = left,
        top = top,
        width = width,
        height = height,
    )
}

private fun overlaps(
    first: TransferSankeyLabelPlacement,
    second: TransferSankeyLabelPlacement,
    margin: Float,
): Boolean =
    first.left < second.left + second.width + margin &&
        second.left < first.left + first.width + margin &&
        first.top < second.top + second.height + margin &&
        second.top < first.top + first.height + margin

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

internal data class TransferSankeyFlowBlend(
    val id: String,
    val sourceAccountId: UUID,
    val targetAccountId: UUID,
    val amountMinor: Long,
    val fromIndex: Int?,
    val toIndex: Int?,
    val sourceNodeIndex: Int,
    val targetNodeIndex: Int,
)

internal data class TransferSankeyBlendPlan(
    val from: TransferSankeyLayout,
    val to: TransferSankeyLayout,
    val flows: List<TransferSankeyFlowBlend>,
)

/**
 * План совместимого перехода: порядок и состав узлов с обеих сторон должны
 * совпадать. Потоки сопоставляются по id один раз, без пересчёта на кадр.
 */
internal fun planTransferSankeyBlend(
    from: TransferSankeyLayout,
    to: TransferSankeyLayout,
): TransferSankeyBlendPlan? {
    if (from.sourceNodes.map { it.accountId } != to.sourceNodes.map { it.accountId }) return null
    if (from.targetNodes.map { it.accountId } != to.targetNodes.map { it.accountId }) return null
    val sourceIndices = from.sourceNodes.withIndex().associate { (index, node) -> node.accountId to index }
    val targetIndices = from.targetNodes.withIndex().associate { (index, node) -> node.accountId to index }
    val fromIndices = from.flows.withIndex().associate { (index, flow) -> flow.id to index }
    val toIndices = to.flows.withIndex().associate { (index, flow) -> flow.id to index }
    val entries = buildList {
        from.flows.forEachIndexed { fromIndex, flow ->
            add(
                TransferSankeyFlowBlend(
                    id = flow.id,
                    sourceAccountId = flow.sourceAccountId,
                    targetAccountId = flow.targetAccountId,
                    amountMinor = to.flows.getOrNull(toIndices[flow.id] ?: -1)?.amountMinor ?: flow.amountMinor,
                    fromIndex = fromIndex,
                    toIndex = toIndices[flow.id],
                    sourceNodeIndex = sourceIndices.getValue(flow.sourceAccountId),
                    targetNodeIndex = targetIndices.getValue(flow.targetAccountId),
                ),
            )
        }
        to.flows.forEachIndexed { toIndex, flow ->
            if (flow.id !in fromIndices) {
                add(
                    TransferSankeyFlowBlend(
                        id = flow.id,
                        sourceAccountId = flow.sourceAccountId,
                        targetAccountId = flow.targetAccountId,
                        amountMinor = flow.amountMinor,
                        fromIndex = null,
                        toIndex = toIndex,
                        sourceNodeIndex = sourceIndices.getValue(flow.sourceAccountId),
                        targetNodeIndex = targetIndices.getValue(flow.targetAccountId),
                    ),
                )
            }
        }
    }
    return TransferSankeyBlendPlan(from = from, to = to, flows = entries)
}

internal fun blendTransferSankeyLayout(
    plan: TransferSankeyBlendPlan,
    fraction: Float,
): TransferSankeyLayout {
    val f = fraction.coerceIn(0f, 1f)
    fun mix(start: Float, end: Float): Float = start + (end - start) * f
    val from = plan.from
    val to = plan.to
    val sourceNodes = from.sourceNodes.mapIndexed { index, startNode ->
        val endNode = to.sourceNodes[index]
        TransferSankeyNode(
            accountId = endNode.accountId,
            top = mix(startNode.top, endNode.top),
            height = mix(startNode.height, endNode.height),
        )
    }
    val targetNodes = from.targetNodes.mapIndexed { index, startNode ->
        val endNode = to.targetNodes[index]
        TransferSankeyNode(
            accountId = endNode.accountId,
            top = mix(startNode.top, endNode.top),
            height = mix(startNode.height, endNode.height),
        )
    }
    val sourceX = mix(from.sourceBarX + from.nodeBarWidth, to.sourceBarX + to.nodeBarWidth)
    val targetX = mix(from.targetBarX, to.targetBarX)
    val flows = plan.flows.map { entry ->
        val startFlow = entry.fromIndex?.let { from.flows[it] }
        val endFlow = entry.toIndex?.let { to.flows[it] }
        val geometry = if (startFlow != null && endFlow != null) {
            TransferSankeyFlowGeometry(
                id = entry.id,
                sourceAccountId = entry.sourceAccountId,
                targetAccountId = entry.targetAccountId,
                amountMinor = entry.amountMinor,
                sourceX = mix(startFlow.sourceX, endFlow.sourceX),
                sourceTop = mix(startFlow.sourceTop, endFlow.sourceTop),
                sourceBottom = mix(startFlow.sourceBottom, endFlow.sourceBottom),
                targetX = mix(startFlow.targetX, endFlow.targetX),
                targetTop = mix(startFlow.targetTop, endFlow.targetTop),
                targetBottom = mix(startFlow.targetBottom, endFlow.targetBottom),
            )
        } else if (startFlow != null) {
            val fromSource = from.sourceNodes[entry.sourceNodeIndex]
            val toSource = to.sourceNodes[entry.sourceNodeIndex]
            val fromTarget = from.targetNodes[entry.targetNodeIndex]
            val toTarget = to.targetNodes[entry.targetNodeIndex]
            val currentSourceTop = mix(fromSource.top, toSource.top)
            val currentTargetTop = mix(fromTarget.top, toTarget.top)
            TransferSankeyFlowGeometry(
                id = entry.id,
                sourceAccountId = entry.sourceAccountId,
                targetAccountId = entry.targetAccountId,
                amountMinor = entry.amountMinor,
                sourceX = sourceX,
                sourceTop = currentSourceTop + (startFlow.sourceTop - fromSource.top),
                sourceBottom = currentSourceTop + (startFlow.sourceBottom - fromSource.top),
                targetX = targetX,
                targetTop = currentTargetTop + (startFlow.targetTop - fromTarget.top),
                targetBottom = currentTargetTop + (startFlow.targetBottom - fromTarget.top),
            )
        } else {
            val fromSource = from.sourceNodes[entry.sourceNodeIndex]
            val toSource = to.sourceNodes[entry.sourceNodeIndex]
            val fromTarget = from.targetNodes[entry.targetNodeIndex]
            val toTarget = to.targetNodes[entry.targetNodeIndex]
            val currentSourceTop = mix(fromSource.top, toSource.top)
            val currentTargetTop = mix(fromTarget.top, toTarget.top)
            val newFlow = requireNotNull(endFlow)
            TransferSankeyFlowGeometry(
                id = entry.id,
                sourceAccountId = entry.sourceAccountId,
                targetAccountId = entry.targetAccountId,
                amountMinor = entry.amountMinor,
                sourceX = sourceX,
                sourceTop = currentSourceTop + (newFlow.sourceTop - toSource.top),
                sourceBottom = currentSourceTop + (newFlow.sourceBottom - toSource.top),
                targetX = targetX,
                targetTop = currentTargetTop + (newFlow.targetTop - toTarget.top),
                targetBottom = currentTargetTop + (newFlow.targetBottom - toTarget.top),
            )
        }
        geometry
    }
    return TransferSankeyLayout(
        width = mix(from.width, to.width),
        height = mix(from.height, to.height),
        sourceBarX = mix(from.sourceBarX, to.sourceBarX),
        targetBarX = mix(from.targetBarX, to.targetBarX),
        nodeBarWidth = mix(from.nodeBarWidth, to.nodeBarWidth),
        accountOrder = to.accountOrder,
        sourceNodes = sourceNodes,
        targetNodes = targetNodes,
        flows = flows,
    )
}

internal fun interpolateTransferSankeyAlphas(
    from: Map<String, Float>,
    to: Map<String, Float>,
    fraction: Float,
    ids: Collection<String>,
): Map<String, Float> {
    val f = fraction.coerceIn(0f, 1f)
    return ids.associateWith { id ->
        val start = from[id] ?: 0f
        val end = to[id] ?: 0f
        start + (end - start) * f
    }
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

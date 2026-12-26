package com.expeysi.app.ui.motion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Общий индикатор групп вкладок. Bounds заданы в локальных пикселях контейнера,
 * position — индекс с дробной частью (например, pager offset).
 */
@Composable
internal fun MotionSelectionIndicator(
    bounds: List<Rect>,
    position: Float,
    color: Color,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    if (bounds.isEmpty()) return
    val maxIndex = bounds.lastIndex
    val clamped = position.coerceIn(0f, maxIndex.toFloat())
    val lower = floor(clamped).toInt().coerceIn(0, maxIndex)
    val upper = ceil(clamped).toInt().coerceIn(0, maxIndex)
    val fraction = (clamped - lower).coerceIn(0f, 1f)
    val from = bounds[lower]
    val to = bounds[upper]
    val left = from.left + (to.left - from.left) * fraction
    val top = from.top + (to.top - from.top) * fraction
    val width = from.width + (to.width - from.width) * fraction
    val height = from.height + (to.height - from.height) * fraction
    val density = LocalDensity.current
    Box(
        modifier = modifier
            .offset { IntOffset(left.roundToInt(), top.roundToInt()) }
            .width(with(density) { width.toDp() })
            .height(with(density) { height.toDp() })
            .clip(shape)
            .background(color),
    )
}

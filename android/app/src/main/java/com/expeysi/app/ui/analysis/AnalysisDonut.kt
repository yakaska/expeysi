package com.expeysi.app.ui.analysis

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.theme.ExpeysiMotion
import kotlin.math.min
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.util.lerp as lerpFloat

private val donutDiameter = 250.dp
private val donutStroke = 20.dp
private const val DONUT_GAP_DEGREES = 2f
private val swipeThreshold = 48.dp

private data class DonutSeries(
    val ids: List<String>,
    val shares: List<Float>,
    val colors: List<Color>,
)

/**
 * Кольцевая диаграмма с сегментами по долям категорий: клик по сегменту открывает
 * категорию, клик в отверстие — пикер периода; в режиме месяцев доступны
 * свайп и стрелки. IDs задают устойчивое соответствие секторов между кадрами.
 */
@Composable
internal fun AnalysisDonut(
    shares: List<Float>,
    colors: List<Color>,
    centerLabel: String,
    description: String,
    previousVisible: Boolean,
    nextVisible: Boolean,
    swipeEnabled: Boolean,
    onSegmentClick: (Int) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onCenterClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Стрелки навигации периода; финансовый анализ оставляет их видимыми по умолчанию. */
    showNavigation: Boolean = true,
    ids: List<String>? = null,
    centerColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val strokePx = with(LocalDensity.current) { donutStroke.toPx() }
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val onSurface = MaterialTheme.colorScheme.onSurface
    val sectorIds = remember(ids, shares.size) {
        ids?.takeIf { it.size == shares.size } ?: shares.indices.map { "index:$it" }
    }
    val target = remember(sectorIds, shares, colors) { DonutSeries(sectorIds, shares, colors) }

    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    var fadeFrom by remember { mutableStateOf(target) }
    var fadeTo by remember { mutableStateOf(target) }
    val fadeProgress = remember { Animatable(1f) }

    LaunchedEffect(target) {
        if (target == to && progress.value == 1f && fadeProgress.value == 1f) return@LaunchedEffect
        val previousTarget = if (fadeProgress.value < 1f) fadeTo else to
        if (hasCommonIdReorder(previousTarget.ids, target.ids)) {
            fadeFrom = previousTarget
            fadeTo = target
            from = target
            to = target
            progress.snapTo(1f)
            fadeProgress.snapTo(0f)
            fadeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = ExpeysiMotion.FADE_THROUGH_MS,
                    easing = LinearEasing,
                ),
            )
        } else {
            val current = if (fadeProgress.value < 1f) {
                fadeProgress.snapTo(1f)
                fadeTo
            } else {
                seriesAt(from, to, progress.value)
            }
            from = current
            to = target
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHART_MS),
            )
        }
    }

    val currentOnSegmentClick by rememberUpdatedState(onSegmentClick)
    val currentOnCenterClick by rememberUpdatedState(onCenterClick)

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (showNavigation) {
            IconButton(onClick = onPrevious, enabled = previousVisible) {
                Icon(
                    Icons.Filled.ChevronLeft,
                    contentDescription = if (previousVisible) {
                        stringResource(R.string.analysis_prev_period_cd)
                    } else {
                        null
                    },
                    tint = if (previousVisible) onSurface else Color.Transparent,
                )
            }
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .height(donutDiameter)
                .semantics { contentDescription = description }
                .pointerInput(strokePx) {
                    detectTapGestures { offset ->
                        val centerX = size.width / 2f
                        val centerY = size.height / 2f
                        val radius = min(size.width, size.height) / 2f
                        if (DonutGeometry.isInsideHole(offset.x, offset.y, centerX, centerY, radius, strokePx)) {
                            currentOnCenterClick()
                            return@detectTapGestures
                        }
                        // Во время Fade Through два состояния смешаны, поэтому выбор
                        // маршрута временно недоступен: индекс не должен устаревать.
                        if (fadeProgress.value < 1f) return@detectTapGestures
                        val frame = seriesAt(from, to, progress.value)
                        val index = DonutGeometry.segmentIndexAt(
                            x = offset.x,
                            y = offset.y,
                            centerX = centerX,
                            centerY = centerY,
                            radius = radius,
                            stroke = strokePx,
                            shares = frame.shares,
                        )
                        val id = frame.ids.getOrNull(index) ?: return@detectTapGestures
                        val targetIndex = target.ids.indexOf(id)
                        if (targetIndex >= 0) currentOnSegmentClick(targetIndex)
                    }
                }
                .pointerInput(swipeEnabled, onPrevious, onNext) {
                    if (!swipeEnabled) return@pointerInput
                    var accumulated = 0f
                    val threshold = with(density) { swipeThreshold.toPx() }
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            when {
                                accumulated <= -threshold -> onNext()
                                accumulated >= threshold -> onPrevious()
                                else -> Unit
                            }
                            accumulated = 0f
                        },
                    ) { change, dragAmount ->
                        accumulated += dragAmount
                        change.consume()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = min(size.width, size.height) / 2f
                val innerRadius = radius - strokePx / 2f
                if (fadeProgress.value < 1f) {
                    val exitFraction = 90f / ExpeysiMotion.FADE_THROUGH_MS
                    val p = fadeProgress.value
                    val outAlpha = (1f - p / exitFraction).coerceIn(0f, 1f)
                    val inAlpha = ((p - exitFraction) / (1f - exitFraction)).coerceIn(0f, 1f)
                    drawDonutSeries(fadeFrom, outAlpha, center, innerRadius, strokePx, trackColor)
                    drawDonutSeries(fadeTo, inAlpha, center, innerRadius, strokePx, trackColor)
                } else {
                    drawDonutSeries(
                        series = seriesAt(from, to, progress.value),
                        alpha = 1f,
                        center = center,
                        innerRadius = innerRadius,
                        strokePx = strokePx,
                        trackColor = trackColor,
                    )
                }
            }
            Crossfade(
                targetState = centerLabel,
                animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CHART_MS),
                label = "donutCenterLabel",
            ) { label ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = centerColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (showNavigation) {
            IconButton(onClick = onNext, enabled = nextVisible) {
                Icon(
                    Icons.Filled.ChevronRight,
                    contentDescription = if (nextVisible) {
                        stringResource(R.string.analysis_next_period_cd)
                    } else {
                        null
                    },
                    tint = if (nextVisible) onSurface else Color.Transparent,
                )
            }
        }
    }
}

private fun DrawScope.drawDonutSeries(
    series: DonutSeries,
    alpha: Float,
    center: Offset,
    innerRadius: Float,
    strokePx: Float,
    trackColor: Color,
) {
    if (alpha <= 0f) return
    val total = series.shares.sum()
    if (total <= 0f) {
        if (alpha >= 0.999f) {
            drawCircle(
                color = trackColor,
                radius = innerRadius,
                center = center,
                style = Stroke(width = strokePx),
            )
        }
        return
    }
    DonutGeometry.segments(series.shares, DONUT_GAP_DEGREES).forEachIndexed { index, segment ->
        drawArc(
            color = series.colors.getOrElse(index) { trackColor }.let {
                it.copy(alpha = it.alpha * alpha)
            },
            startAngle = DonutGeometry.START_ANGLE + segment.startAngle,
            sweepAngle = segment.sweep,
            useCenter = false,
            topLeft = Offset(center.x - innerRadius, center.y - innerRadius),
            size = Size(innerRadius * 2f, innerRadius * 2f),
            style = Stroke(width = strokePx, cap = StrokeCap.Butt),
        )
    }
}

private fun hasCommonIdReorder(previousIds: List<String>, nextIds: List<String>): Boolean {
    val nextSet = nextIds.toSet()
    val previousSet = previousIds.toSet()
    val commonInPrevious = previousIds.filter { it in nextSet }
    val commonInNext = nextIds.filter { it in previousSet }
    return commonInPrevious != commonInNext
}

private fun seriesAt(from: DonutSeries, to: DonutSeries, fraction: Float): DonutSeries {
    val ids = to.ids + from.ids.filterNot { it in to.ids }
    return DonutSeries(
        ids = ids,
        shares = blendShares(to.shares, to.ids, from.shares, from.ids, fraction),
        colors = blendColors(to.colors, to.ids, from.colors, from.ids, fraction, Color.Transparent),
    )
}

private fun blendShares(
    target: List<Float>,
    targetIds: List<String>,
    from: List<Float>,
    fromIds: List<String>,
    fraction: Float,
): List<Float> {
    val targetById = targetIds.indices.associate { targetIds[it] to target.getOrElse(it) { 0f } }
    val fromById = fromIds.indices.associate { fromIds[it] to from.getOrElse(it) { 0f } }
    val ids = targetIds + fromIds.filterNot { it in targetById }
    return ids.map { id ->
        lerpFloat(fromById[id] ?: 0f, targetById[id] ?: 0f, fraction)
    }
}

private fun blendColors(
    target: List<Color>,
    targetIds: List<String>,
    from: List<Color>,
    fromIds: List<String>,
    fraction: Float,
    fallback: Color,
): List<Color> {
    val targetById = targetIds.indices.associate { targetIds[it] to target.getOrElse(it) { fallback } }
    val fromById = fromIds.indices.associate { fromIds[it] to from.getOrElse(it) { fallback } }
    val ids = targetIds + fromIds.filterNot { it in targetById }
    return ids.map { id ->
        val newColor = targetById[id] ?: fromById[id] ?: fallback
        val oldColor = fromById[id] ?: newColor
        lerpColor(oldColor, newColor, fraction)
    }
}

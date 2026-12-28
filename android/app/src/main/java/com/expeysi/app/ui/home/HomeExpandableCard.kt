package com.expeysi.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.ledger.FinanceAutoSizeMoneyText
import com.expeysi.app.ui.motion.AnimatedFinancialAmount
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing

/**
 * Общая оболочка сворачиваемых карточек главной. Карточка сама определяет
 * содержимое состояний; заголовок, дополнительные действия и шеврон остаются
 * на месте при переключении.
 */
@Composable
internal fun HomeExpandableCard(
    title: String,
    titleStyle: TextStyle,
    titleColor: Color,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    headerActions: @Composable RowScope.() -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(
        start = ExpeysiSpacing.CardPadding,
        top = ExpeysiSpacing.InnerGap,
        end = ExpeysiSpacing.CardPadding,
    ),
    stableContent: @Composable ColumnScope.() -> Unit = {},
    collapsedContent: @Composable ColumnScope.() -> Unit,
    expandedContent: @Composable ColumnScope.() -> Unit,
) {
    HomeCard(
        modifier = modifier,
        shape = DashboardCardShape,
        contentPadding = contentPadding,
    ) {
        HomeExpandableHeader(
            title = title,
            titleStyle = titleStyle,
            titleColor = titleColor,
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            actions = headerActions,
        )
        stableContent()
        AnimatedContent(
            targetState = expanded,
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopStart,
            transitionSpec = {
                val duration = if (targetState) {
                    ExpeysiMotion.EXPAND_MS
                } else {
                    ExpeysiMotion.COLLAPSE_MS
                }
                (
                    fadeIn(ExpeysiMotion.enter(duration)) togetherWith
                        fadeOut(ExpeysiMotion.exit(ExpeysiMotion.COLOR_MS))
                    ).using(SizeTransform(clip = true) { _, _ -> ExpeysiMotion.standard(duration) })
            },
            label = "HomeCardExpansion",
        ) { isExpanded ->
            Column(Modifier.fillMaxWidth()) {
                if (isExpanded) expandedContent() else collapsedContent()
            }
        }
    }
}

@Composable
private fun HomeExpandableHeader(
    title: String,
    titleStyle: TextStyle,
    titleColor: Color,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val density = LocalDensity.current
    val rowHeight = with(density) { titleStyle.lineHeight.toDp() } + ExpeysiSpacing.InnerGap * 2
    val description = stringResource(
        if (expanded) R.string.home_card_collapse_cd else R.string.home_card_expand_cd,
        title,
    )
    val press = remember { MutableInteractionSource() }
    val toggleLabel: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .requiredHeight(48.dp)
                .clickable(
                    interactionSource = press,
                    indication = null,
                    role = Role.Button,
                ) { onExpandedChange(!expanded) }
                .semantics { contentDescription = description },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .indication(press, LocalIndication.current),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = titleStyle,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(ExpeysiSpacing.CompactGap))
                    HomeExpandChevron(expanded = expanded)
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 240.dp || density.fontScale > 1.2f
        if (stacked) {
            Column(Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier.fillMaxWidth().height(rowHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    toggleLabel()
                }
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(rowHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.weight(1f).height(rowHeight),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    toggleLabel()
                }
                Box(
                    modifier = Modifier.height(rowHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        modifier = Modifier.requiredHeight(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = actions,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeExpandChevron(
    expanded: Boolean,
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.TAB_MS),
        label = "HomeCardChevron",
    )
    Icon(
        imageVector = Icons.Filled.ExpandMore,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .size(24.dp)
            .graphicsLayer { rotationZ = rotation },
    )
}

/** Значение одной колонки компактного двухколоночного показателя. */
internal data class HomeMetric(
    val label: String,
    val amountText: String,
    val amountColor: Color,
)

/**
 * Двухколоночный показатель для компактных карточек долгов и движения средств.
 * При нехватке ширины или крупном шрифте колонки перестраиваются вертикально,
 * чтобы суммы остались полностью читаемыми.
 */
@Composable
internal fun HomeTwoColumnMetrics(
    left: HomeMetric,
    right: HomeMetric,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
    )
    val amountProbeStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 10.sp,
        lineHeight = (10f * 26f / 20f).sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
    )
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gapPx = with(density) { ExpeysiSpacing.BlockGap.toPx() }
        val columnWidthPx = ((constraints.maxWidth - gapPx) / 2f).coerceAtLeast(0f)
        fun fits(metric: HomeMetric): Boolean {
            val labelWidthPx = measurer.measure(
                text = metric.label,
                style = labelStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width
            val amountWidthPx = measurer.measure(
                text = metric.amountText,
                style = amountProbeStyle,
                maxLines = 1,
                softWrap = false,
            ).size.width
            return labelWidthPx <= columnWidthPx && amountWidthPx <= columnWidthPx
        }
        val twoColumns = fits(left) && fits(right)
        if (twoColumns) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.BlockGap),
            ) {
                HomeMetricColumn(
                    metric = left,
                    labelStyle = labelStyle,
                    modifier = Modifier.weight(1f),
                )
                HomeMetricColumn(
                    metric = right,
                    labelStyle = labelStyle,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.InnerGap),
            ) {
                HomeMetricColumn(
                    metric = left,
                    labelStyle = labelStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
                HomeMetricColumn(
                    metric = right,
                    labelStyle = labelStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun HomeMetricColumn(
    metric: HomeMetric,
    labelStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.common_day_header_total, metric.label, metric.amountText)
    Column(modifier = modifier.clearAndSetSemantics { contentDescription = description }) {
        Text(
            text = metric.label,
            style = labelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(ExpeysiSpacing.CompactGap))
        AnimatedFinancialAmount(
            text = metric.amountText,
            modifier = Modifier.fillMaxWidth(),
        ) { value ->
            FinanceAutoSizeMoneyText(
                text = value,
                color = metric.amountColor,
                maxFontSize = 20.sp,
                minFontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                lineHeightRatio = 26f / 20f,
                fillWidth = true,
            )
        }
    }
}

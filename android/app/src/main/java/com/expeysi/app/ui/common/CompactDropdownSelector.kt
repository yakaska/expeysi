package com.expeysi.app.ui.common

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiTextStyles
import com.expeysi.app.ui.theme.ExpeysiSpacing

/**
 * Компактный одиночный выпадающий селектор дизайн-системы Expeysi.
 * Значение и варианты задаёт вызывающий экран; компонент отвечает только за
 * отображение, открытие меню, выбор пункта, анимации и доступность.
 */
@Composable
internal fun <T> CompactDropdownSelector(
    options: List<T>,
    selectedOption: T?,
    onOptionSelected: (T) -> Unit,
    optionLabel: (T) -> String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    optionKey: ((T) -> Any)? = null,
    selectedLabel: (T) -> String = optionLabel,
    contentDescription: String? = null,
    containerColor: Color? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val interactive = enabled && options.isNotEmpty()
    val currentLabel = selectedOption?.let(selectedLabel) ?: placeholder.orEmpty()
    val press = remember { MutableInteractionSource() }
    LaunchedEffect(interactive) {
        if (!interactive) expanded = false
    }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val windowSize = LocalWindowInfo.current.containerSize
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val leftInsetPx = with(density) { insets.calculateLeftPadding(layoutDirection).roundToPx() }
    val rightInsetPx = with(density) { insets.calculateRightPadding(layoutDirection).roundToPx() }
    val topInsetPx = with(density) { insets.calculateTopPadding().roundToPx() }
    val bottomInsetPx = with(density) { insets.calculateBottomPadding().roundToPx() }
    val marginPx = with(density) { 8.dp.roundToPx() }
    val gapPx = with(density) { ExpeysiSpacing.CompactGap.roundToPx() }
    val anchorInsetPx = with(density) { ExpeysiSpacing.InnerGap.roundToPx() }
    val availableWidthPx = (windowSize.width - leftInsetPx - rightInsetPx - 2 * marginPx).coerceAtLeast(1)
    val maxMenuHeightPx = (windowSize.height - topInsetPx - bottomInsetPx - 2 * marginPx).coerceAtLeast(1)

        val labelStyle = ExpeysiTextStyles.chipLabel
    val measurer = rememberTextMeasurer()
    val labels = options.map(optionLabel)
    val widestLabelPx = labels.maxOfOrNull { label ->
        measurer.measure(
            text = label,
            style = labelStyle,
            maxLines = 1,
            softWrap = false,
        ).size.width
    } ?: 0
    val itemHorizontalPaddingPx = with(density) { ExpeysiSpacing.CardGroupGap.roundToPx() }
    val selectMarkAreaPx = with(density) { (16.dp + 8.dp).roundToPx() }
    val containerPaddingPx = with(density) { ExpeysiSpacing.CompactGap.roundToPx() }
    val minMenuWidthPx = with(density) { 128.dp.roundToPx() }
    val menuWidthPx = minOf(
        maxOf(
            minMenuWidthPx,
            widestLabelPx + 2 * itemHorizontalPaddingPx + selectMarkAreaPx + 2 * containerPaddingPx,
        ),
        availableWidthPx,
    )
    val menuWidth = with(density) { menuWidthPx.toDp() }
    val maxMenuHeight = with(density) { maxMenuHeightPx.toDp() }
    val menuState = updateTransition(
        targetState = expanded && interactive,
        label = "CompactDropdownMenu",
    )
    val menuAlpha = menuState.animateFloat(
        transitionSpec = { ExpeysiMotion.standard(ExpeysiMotion.CHIP_MS) },
        label = "CompactDropdownMenuAlpha",
    ) { visible -> if (visible) 1f else 0f }
    val menuScale = menuState.animateFloat(
        transitionSpec = { ExpeysiMotion.standard(ExpeysiMotion.CHIP_MS) },
        label = "CompactDropdownMenuScale",
    ) { visible -> if (visible) 1f else 0.94f }
    val positionProvider = remember(
        layoutDirection,
        gapPx,
        marginPx,
        leftInsetPx,
        rightInsetPx,
        topInsetPx,
        bottomInsetPx,
        anchorInsetPx,
    ) {
        CompactDropdownPositionProvider(
            gapPx = gapPx,
            marginPx = marginPx,
            leftInsetPx = leftInsetPx,
            rightInsetPx = rightInsetPx,
            topInsetPx = topInsetPx,
            bottomInsetPx = bottomInsetPx,
            anchorInsetPx = anchorInsetPx,
        )
    }
    val descriptionModifier = if (contentDescription.isNullOrBlank()) {
        Modifier
    } else {
        Modifier.semantics { this.contentDescription = contentDescription }
    }

    Box(
        modifier = modifier
            .alpha(if (interactive) 1f else 0.38f)
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .clickable(
                interactionSource = press,
                indication = null,
                enabled = interactive,
                role = Role.Button,
            ) { expanded = !expanded }
            .then(descriptionModifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 32.dp)
                .clip(CircleShape)
                .background(containerColor ?: MaterialTheme.colorScheme.surfaceContainerHighest)
                .indication(press, LocalIndication.current)
                .padding(horizontal = ExpeysiSpacing.CardGroupGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = currentLabel,
                style = labelStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(16.dp)
                    .motionChevron(expanded && interactive),
            )
        }
    }

    if (menuState.currentState || menuState.targetState) {
        Popup(
            popupPositionProvider = positionProvider,
            onDismissRequest = { expanded = false },
            properties = PopupProperties(
                focusable = true,
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
            ),
        ) {
            val menuShape = RoundedCornerShape(16.dp)
            Surface(
                modifier = Modifier.graphicsLayer {
                    alpha = menuAlpha.value
                    scaleX = menuScale.value
                    scaleY = menuScale.value
                    transformOrigin = TransformOrigin(
                        pivotFractionX = if (layoutDirection == LayoutDirection.Rtl) 0f else 1f,
                        pivotFractionY = 0f,
                    )
                },
                shape = menuShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                shadowElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .width(menuWidth)
                        .heightIn(max = maxMenuHeight)
                        .padding(ExpeysiSpacing.CompactGap)
                        .verticalScroll(rememberScrollState()),
                ) {
                    options.forEach { option ->
                        val isSelected = option == selectedOption
                        val key = optionKey?.invoke(option) ?: option
                        key(key) {
                            CompactDropdownItem(
                                label = optionLabel(option),
                                selected = isSelected,
                                onClick = {
                                    expanded = false
                                    onOptionSelected(option)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactDropdownItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = ExpeysiSpacing.CardGroupGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
        style = ExpeysiTextStyles.chipLabel,
            color = contentColor,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
        Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private data class CompactDropdownPositionProvider(
    val gapPx: Int,
    val marginPx: Int,
    val leftInsetPx: Int,
    val rightInsetPx: Int,
    val topInsetPx: Int,
    val bottomInsetPx: Int,
    val anchorInsetPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val minX = leftInsetPx + marginPx
        val maxX = (windowSize.width - rightInsetPx - marginPx - popupContentSize.width)
            .coerceAtLeast(minX)
        val preferredX = if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.right - popupContentSize.width
        } else {
            anchorBounds.left
        }
        val x = preferredX.coerceIn(minX, maxX)
        val minY = topInsetPx + marginPx
        val maxY = (windowSize.height - bottomInsetPx - marginPx - popupContentSize.height)
            .coerceAtLeast(minY)
        val visualTop = anchorBounds.top + anchorInsetPx
        val visualBottom = anchorBounds.bottom - anchorInsetPx
        val below = visualBottom + gapPx
        val above = visualTop - gapPx - popupContentSize.height
        val y = when {
            below <= maxY -> below
            above >= minY -> above
            else -> below.coerceIn(minY, maxY)
        }
        return IntOffset(x, y)
    }
}

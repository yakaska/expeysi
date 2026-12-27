package com.expeysi.app.ui.motion

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.expeysi.app.ui.theme.ExpeysiMotion

/** Ложь только для уходящего содержимого во время локального перехода разделов. */
internal val LocalMotionContentActive = staticCompositionLocalOf { true }

/**
 * Разрешает item-анимации только после первичного показа списка.
 * Новый контекст (фильтр, валюта, размер загруженных страниц) снова их приостанавливает.
 */
@Composable
internal fun rememberMotionItemsReady(contextKey: Any?, ready: Boolean = true): Boolean {
    var enabled by remember(contextKey) { mutableStateOf(false) }
    LaunchedEffect(contextKey, ready) {
        if (ready) enabled = true
    }
    return enabled
}

internal fun LazyItemScope.motionAnimateItem(enabled: Boolean): Modifier =
    if (!enabled) {
        Modifier
    } else {
        Modifier.animateItem(
            fadeInSpec = ExpeysiMotion.standard<Float>(ExpeysiMotion.ItemFadeMs),
            placementSpec = ExpeysiMotion.placement<IntOffset>(),
            fadeOutSpec = ExpeysiMotion.standard<Float>(ExpeysiMotion.ItemFadeMs),
        )
    }

/** Меняет только готовую строку суммы: старые и новые данные не смешиваются. */
@Composable
internal fun AnimatedFinancialAmount(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit,
) {
    AnimatedFinancialAmountState(state = text, modifier = modifier, content = content)
}

/**
 * Вариант для суммы вместе с её цветом и другими зависимостями отображения.
 * Target state должен быть неизменяемым снимком готового форматированного значения.
 */
@Composable
internal fun <T> AnimatedFinancialAmountState(
    state: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val offsetPx = with(LocalDensity.current) { ExpeysiMotion.AmountOffset.roundToPx() }
    AnimatedContent(
        targetState = state,
        modifier = modifier,
        transitionSpec = {
            ContentTransform(
                targetContentEnter = fadeIn(ExpeysiMotion.standard(ExpeysiMotion.AmountMs)) +
                    slideInVertically(ExpeysiMotion.standard(ExpeysiMotion.AmountMs)) { offsetPx },
                initialContentExit = fadeOut(ExpeysiMotion.standard(ExpeysiMotion.AmountMs)) +
                    slideOutVertically(ExpeysiMotion.standard(ExpeysiMotion.AmountMs)) { -offsetPx },
                sizeTransform = null,
            )
        },
        label = "AnimatedFinancialAmount",
        content = { snapshot -> content(snapshot) },
    )
}

/** Меняет подпись чипа локально, не анимируя всю строку фильтров. */
@Composable
internal fun MotionChipLabel(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable (String) -> Unit,
) {
    val offsetPx = with(LocalDensity.current) { 4.dp.roundToPx() }
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            ContentTransform(
                targetContentEnter = fadeIn(ExpeysiMotion.standard(ExpeysiMotion.ChipMs)) +
                    slideInVertically(ExpeysiMotion.standard(ExpeysiMotion.ChipMs)) { offsetPx },
                initialContentExit = fadeOut(ExpeysiMotion.standard(ExpeysiMotion.ChipMs)) +
                    slideOutVertically(ExpeysiMotion.standard(ExpeysiMotion.ChipMs)) { -offsetPx },
                sizeTransform = null,
            )
        },
        label = "MotionChipLabel",
        content = { label -> content(label) },
    )
}

/** Переключает содержимое вкладок небольшим направленным сдвигом. */
@Composable
internal fun <T> MotionTabContent(
    targetState: T,
    indexOf: (T) -> Int,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val offsetPx = with(LocalDensity.current) { ExpeysiMotion.TabOffset.roundToPx() }
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            val direction = indexOf(targetState).compareTo(indexOf(initialState))
            tabTransition(direction = direction, offsetPx = offsetPx)
        },
        label = "MotionTabContent",
        content = { state -> content(state) },
    )
}

@Composable
internal fun MotionExpandable(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandEnter(),
        exit = expandExit(),
        content = { content() },
    )
}

/** Поворачивает иконку-шеврон вслед за реальным состоянием раскрытия. */
@Composable
internal fun Modifier.motionChevron(expanded: Boolean): Modifier {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.ColorMs),
        label = "MotionChevron",
    )
    return graphicsLayer { rotationZ = rotation }
}

package com.expeysi.app.ui.fab

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.LocalFinanceColors
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** Одно действие FAB; список действий задаёт вызывающий экран. */
@Immutable
internal data class ExpeysiFabAction(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val accent: ExpeysiFabAccent = ExpeysiFabAccent.Default,
    val onClick: () -> Unit,
)

/** Семантический акцент иконки дополнительного действия. */
internal enum class ExpeysiFabAccent {
    Default,
    Primary,
    Income,
    Expense,
    Tertiary,
}

internal enum class ExpeysiFabMode {
    Collapsed,
    Expanded,
    ScrollToTop,
}

internal fun resolveExpeysiFabMode(
    menuExpanded: Boolean,
    scrollingToTop: Boolean,
    scrollToTop: Boolean,
): ExpeysiFabMode = when {
    menuExpanded -> ExpeysiFabMode.Expanded
    scrollingToTop || scrollToTop -> ExpeysiFabMode.ScrollToTop
    else -> ExpeysiFabMode.Collapsed
}

/** Единые параметры движения FAB и Speed Dial. */
internal object FabMotion {
    const val RotationMs = ExpeysiMotion.FadeThroughMs
    const val ScrimInMs = ExpeysiMotion.ColorMs
    const val ScrimOutMs = ExpeysiMotion.MicroMs
    const val ActionInMs = ExpeysiMotion.AmountMs
    const val ActionOutMs = ExpeysiMotion.ChipMs
    const val ActionInStaggerMs = 30
    const val ActionOutStaggerMs = 20
    const val IconInMs = ExpeysiMotion.ColorMs
    const val IconOutMs = ExpeysiMotion.MicroMs
    const val ActionScaleFrom = 0.85f
    const val ActionTranslationDp = 16f
    const val ScrimAlpha = 0.36f
}

internal fun speedDialEnterDelayMs(index: Int, count: Int): Int =
    (count - 1 - index).coerceAtLeast(0) * FabMotion.ActionInStaggerMs

internal fun speedDialExitDelayMs(index: Int): Int =
    index.coerceAtLeast(0) * FabMotion.ActionOutStaggerMs

/**
 * Чистая машина режима Scroll-to-Top. Работает с фактическими пикселями
 * пользовательской прокрутки, не завися от высоты элементов.
 */
internal class FabScrollPolicy(
    private val reverseHysteresisPx: Float,
    private val reengageHysteresisPx: Float,
) {
    var offsetPx = 0f
        private set
    var isScrollToTop = false
        private set
    private var menuOpen = false
    private var programmatic = false
    private var viewportPx = 0
    private var reverseAccumPx = 0f
    private var forwardAccumPx = 0f

    fun setViewport(px: Int) {
        if (px > 0) viewportPx = px
    }

    fun onScroll(deltaPx: Float) {
        if (deltaPx == 0f) return
        val oldOffset = offsetPx
        offsetPx = (offsetPx + deltaPx).coerceAtLeast(0f)
        val actual = offsetPx - oldOffset
        if (actual == 0f) {
            if (offsetPx <= 0f) resetToStart()
            return
        }
        if (menuOpen || programmatic) return
        if (actual > 0f) {
            reverseAccumPx = 0f
            forwardAccumPx += actual
        } else {
            forwardAccumPx = 0f
            reverseAccumPx += -actual
        }
        if (isScrollToTop) {
            if (reverseAccumPx >= reverseHysteresisPx || offsetPx <= 0f) {
                isScrollToTop = false
                clearAccumulators()
            }
        } else if (viewportPx > 0 && offsetPx >= viewportPx && forwardAccumPx >= reengageHysteresisPx) {
            isScrollToTop = true
            clearAccumulators()
        }
    }

    fun onReachedStart() = resetToStart()

    /**
     * Восстанавливает режим после пересоздания состояния (например, поворот
     * экрана), когда абсолютный путь прокрутки уже неизвестен. Для активной
     * прокрутки порог по-прежнему считается только по фактическим delta.
     */
    fun restoreFromVisiblePosition(firstIndex: Int, firstItemOffsetPx: Int) {
        if (menuOpen || programmatic) return
        val restored = when {
            firstIndex > 0 -> maxOf(viewportPx.toFloat(), firstItemOffsetPx.toFloat())
            else -> firstItemOffsetPx.toFloat().coerceAtLeast(0f)
        }
        if (restored > offsetPx) offsetPx = restored
        isScrollToTop = viewportPx > 0 && offsetPx >= viewportPx
        clearAccumulators()
    }

    fun onMenuOpened() {
        menuOpen = true
        clearAccumulators()
    }

    fun onMenuClosed() {
        menuOpen = false
        clearAccumulators()
        isScrollToTop = viewportPx > 0 && offsetPx >= viewportPx
    }

    fun onProgrammaticStarted() {
        programmatic = true
        clearAccumulators()
    }

    fun onProgrammaticEnded(atStart: Boolean) {
        programmatic = false
        clearAccumulators()
        if (atStart) resetToStart() else isScrollToTop = viewportPx > 0 && offsetPx >= viewportPx
    }

    private fun clearAccumulators() {
        reverseAccumPx = 0f
        forwardAccumPx = 0f
    }

    private fun resetToStart() {
        offsetPx = 0f
        isScrollToTop = false
        clearAccumulators()
    }
}

/** Состояние открытого меню. Не сохраняется: после возврата меню закрыто. */
@Stable
internal class ExpeysiFabState(initialExpanded: Boolean = false) {
    var expanded by mutableStateOf(initialExpanded)
        private set

    fun open() {
        expanded = true
    }

    fun close() {
        expanded = false
    }

    fun toggle() {
        expanded = !expanded
    }
}

@Composable
internal fun rememberExpeysiFabState(): ExpeysiFabState = remember { ExpeysiFabState() }

@Stable
internal class ExpeysiFabScrollState internal constructor(
    private val listState: LazyListState,
    private val policy: FabScrollPolicy,
) {
    var isScrollToTop by mutableStateOf(false)
        private set

    var isScrollingToTop by mutableStateOf(false)
        private set

    init {
        isScrollToTop = policy.isScrollToTop
    }

    internal val connection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: androidx.compose.ui.geometry.Offset, available: androidx.compose.ui.geometry.Offset, source: NestedScrollSource): androidx.compose.ui.geometry.Offset {
            if (consumed.y != 0f) {
                policy.setViewport(listState.layoutInfo.viewportSize.height)
                policy.onScroll(-consumed.y)
                isScrollToTop = policy.isScrollToTop
            }
            return androidx.compose.ui.geometry.Offset.Zero
        }
    }

    fun onReachedStart() {
        policy.onReachedStart()
        isScrollToTop = policy.isScrollToTop
    }

    fun restoreInitialPosition(firstIndex: Int, firstItemOffsetPx: Int, viewportHeightPx: Int) {
        policy.setViewport(viewportHeightPx)
        policy.restoreFromVisiblePosition(firstIndex, firstItemOffsetPx)
        isScrollToTop = policy.isScrollToTop
    }

    fun onMenuStateChanged(open: Boolean) {
        if (open) policy.onMenuOpened() else policy.onMenuClosed()
        isScrollToTop = policy.isScrollToTop
    }

    suspend fun scrollToTop() {
        if (isScrollingToTop) return
        isScrollingToTop = true
        policy.onProgrammaticStarted()
        try {
            listState.animateScrollToItem(0)
        } finally {
            isScrollingToTop = false
            policy.onProgrammaticEnded(!listState.canScrollBackward)
            isScrollToTop = policy.isScrollToTop
        }
    }
}

@Composable
internal fun rememberExpeysiFabScrollState(listState: LazyListState): ExpeysiFabScrollState {
    val density = LocalDensity.current
    val state = remember(listState, density) {
        ExpeysiFabScrollState(
            listState = listState,
            policy = FabScrollPolicy(
                reverseHysteresisPx = with(density) { 56.dp.toPx() },
                reengageHysteresisPx = with(density) { 24.dp.toPx() },
            ),
        )
    }
    LaunchedEffect(state) {
        snapshotFlow { listState.canScrollBackward }.collect { canScroll ->
            if (!canScroll) state.onReachedStart()
        }
    }
    LaunchedEffect(state) {
        val initial = snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.firstOrNull()?.let { it.index to it.offset }
        }.filterNotNull().first()
        state.restoreInitialPosition(
            firstIndex = initial.first,
            firstItemOffsetPx = initial.second,
            viewportHeightPx = listState.layoutInfo.viewportSize.height,
        )
    }
    return state
}

/**
 * Общий host: контент экрана и FAB находятся в одном полноэкранном Box,
 * поэтому scrim не ограничен областью floatingActionButton-слота Scaffold.
 */
@Composable
internal fun ExpeysiFabHost(
    state: ExpeysiFabState,
    actions: List<ExpeysiFabAction>,
    scrollState: ExpeysiFabScrollState?,
    collapsedContentDescription: String,
    modifier: Modifier = Modifier,
    extendedLabel: String? = null,
    resetKey: Any? = null,
    resetExpandedOnStart: Boolean = true,
    content: @Composable (Modifier) -> Unit,
) {
    val isMulti = actions.size > 1
    val menuExpanded = state.expanded && isMulti
    LaunchedEffect(resetKey, actions.size, resetExpandedOnStart) {
        if (resetExpandedOnStart && state.expanded) state.close()
    }
    LaunchedEffect(scrollState, menuExpanded) {
        scrollState?.onMenuStateChanged(menuExpanded)
    }
    val backgroundModifier = Modifier
        .fillMaxSize()
        .then(if (scrollState != null) Modifier.nestedScroll(scrollState.connection) else Modifier)
        .then(if (menuExpanded) Modifier.clearAndSetSemantics {} else Modifier)
    Box(modifier.fillMaxSize()) {
        content(backgroundModifier)
        if (actions.isNotEmpty()) {
            ExpeysiFabOverlay(
                state = state,
                actions = actions,
                scrollState = scrollState,
                collapsedContentDescription = collapsedContentDescription,
                extendedLabel = extendedLabel,
                menuExpanded = menuExpanded,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpeysiFabOverlay(
    state: ExpeysiFabState,
    actions: List<ExpeysiFabAction>,
    scrollState: ExpeysiFabScrollState?,
    collapsedContentDescription: String,
    extendedLabel: String?,
    menuExpanded: Boolean,
) {
    val isMulti = actions.size > 1
    val scrollingToTop = scrollState?.isScrollingToTop == true
    val scrollToTop = scrollState?.isScrollToTop == true
    val mode = resolveExpeysiFabMode(menuExpanded, scrollingToTop, scrollToTop)
    val scope = rememberCoroutineScope()
    val transition = updateTransition(targetState = menuExpanded, label = "expeysiFabMenu")
    val rotation: State<Float> = transition.animateFloat(
        transitionSpec = {
            tween(FabMotion.RotationMs, easing = ExpeysiMotion.StandardEasing)
        },
        label = "expeysiFabRotation",
    ) { expanded -> if (expanded) 45f else 0f }
    val actionProgress: List<State<Float>> = if (isMulti) {
        actions.indices.map { index ->
            transition.animateFloat(
                transitionSpec = {
                    if (targetState) {
                        tween(
                            durationMillis = FabMotion.ActionInMs,
                            delayMillis = speedDialEnterDelayMs(index, actions.size),
                            easing = ExpeysiMotion.EnterEasing,
                        )
                    } else {
                        tween(
                            durationMillis = FabMotion.ActionOutMs,
                            delayMillis = speedDialExitDelayMs(index),
                            easing = ExpeysiMotion.ExitEasing,
                        )
                    }
                },
                label = "expeysiFabAction$index",
            ) { expanded -> if (expanded) 1f else 0f }
        }
    } else {
        emptyList()
    }
    val scrimAlpha = animateFloatAsState(
        targetValue = if (menuExpanded) FabMotion.ScrimAlpha else 0f,
        animationSpec = tween(
            durationMillis = if (menuExpanded) FabMotion.ScrimInMs else FabMotion.ScrimOutMs,
            easing = ExpeysiMotion.StandardEasing,
        ),
        label = "expeysiFabScrim",
    )
    val actionsPresent = isMulti && (menuExpanded || transition.currentState || transition.targetState)
    val scrimPresent = isMulti && (menuExpanded || transition.currentState || transition.targetState)
    var actionsInteractive by remember { mutableStateOf(false) }
    val actionScroll = rememberScrollState()
    val mainFocus = remember { FocusRequester() }
    var wasMenuExpanded by remember { mutableStateOf(false) }
    BackHandler(enabled = menuExpanded) { state.close() }
    LaunchedEffect(menuExpanded) {
        if (!menuExpanded && wasMenuExpanded) {
            runCatching { mainFocus.requestFocus() }
        }
        wasMenuExpanded = menuExpanded
    }
    LaunchedEffect(menuExpanded) {
        if (menuExpanded) actionScroll.scrollTo(0)
    }
    LaunchedEffect(menuExpanded) {
        if (menuExpanded) {
            // Первый кадр ещё прозрачен: до него действия не должны ловить нажатия.
            withFrameNanos { }
            actionsInteractive = true
        } else {
            actionsInteractive = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (scrimPresent) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = scrimAlpha.value }
                    .background(MaterialTheme.colorScheme.scrim)
                    .pointerInput(menuExpanded) {
                        if (menuExpanded) {
                            detectTapGestures { state.close() }
                        }
                    },
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
                .padding(end = 16.dp, bottom = 16.dp),
        ) {
            val maxActionsHeight = (maxHeight - 56.dp - 16.dp - 8.dp).coerceAtLeast(0.dp)
            Column(
                modifier = Modifier.align(Alignment.BottomEnd),
                horizontalAlignment = Alignment.End,
            ) {
                if (actionsPresent) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = maxActionsHeight)
                            .verticalScroll(actionScroll),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        actions.forEachIndexed { index, action ->
                            SpeedDialActionRow(
                                action = action,
                                progress = actionProgress[index],
                                expanded = menuExpanded,
                                interactive = actionsInteractive && action.enabled,
                                onClick = {
                                    if (state.expanded && action.enabled) {
                                        state.close()
                                        action.onClick()
                                    }
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
                FabMainButton(
                    mode = mode,
                    isMulti = isMulti,
                    action = actions.first(),
                    collapsedContentDescription = collapsedContentDescription,
                    extendedLabel = extendedLabel,
                    rotationProvider = { rotation.value },
                    focusRequester = mainFocus,
                    onClick = {
                        when {
                            mode == ExpeysiFabMode.ScrollToTop -> {
                                if (!scrollingToTop) {
                                    scope.launch { scrollState?.scrollToTop() }
                                }
                            }
                            isMulti -> if (menuExpanded) state.close() else state.open()
                            actions.first().enabled -> actions.first().onClick()
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SpeedDialActionRow(
    action: ExpeysiFabAction,
    progress: State<Float>,
    expanded: Boolean,
    interactive: Boolean,
    onClick: () -> Unit,
) {
    val accent = fabAccentColor(action.accent)
    val rowModifier = Modifier
        .graphicsLayer {
            val value = progress.value.coerceIn(0f, 1f)
            alpha = value
            val scale = FabMotion.ActionScaleFrom + (1f - FabMotion.ActionScaleFrom) * value
            scaleX = scale
            scaleY = scale
            translationY = FabMotion.ActionTranslationDp.dp.toPx() * (1f - value)
        }
        .then(
            if (expanded) {
                Modifier
                    .semantics(mergeDescendants = true) {
                        if (!action.enabled) disabled()
                    }
                    .clickable(
                        enabled = interactive,
                        role = Role.Button,
                        onClick = onClick,
                    )
            } else {
                Modifier.clearAndSetSemantics {}
            },
        )
        .padding(end = 4.dp)
    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = action.label,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (action.enabled) 1f else 0.38f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                tint = accent.copy(alpha = if (action.enabled) 0.82f else 0.32f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FabMainButton(
    mode: ExpeysiFabMode,
    isMulti: Boolean,
    action: ExpeysiFabAction,
    collapsedContentDescription: String,
    extendedLabel: String?,
    rotationProvider: () -> Float,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
) {
    val arrow = mode == ExpeysiFabMode.ScrollToTop
    val normalIcon = if (isMulti) androidx.compose.material.icons.Icons.Filled.Add else action.icon
    val normalDescription = when {
        mode == ExpeysiFabMode.Expanded -> stringResource(R.string.fab_close_menu)
        else -> collapsedContentDescription
    }
    val iconSlot: @Composable () -> Unit = {
        FabMainIcon(
            arrow = arrow,
            normalIcon = normalIcon,
            normalDescription = normalDescription,
            rotationProvider = if (isMulti) rotationProvider else ({ 0f }),
        )
    }
    if (!isMulti && extendedLabel != null) {
        ExtendedFloatingActionButton(
            onClick = onClick,
            modifier = Modifier.focusRequester(focusRequester),
            expanded = !arrow,
            icon = iconSlot,
            text = { Text(extendedLabel) },
        )
    } else {
        FloatingActionButton(
            onClick = onClick,
            modifier = Modifier.focusRequester(focusRequester),
        ) {
            iconSlot()
        }
    }
}

@Composable
private fun FabMainIcon(
    arrow: Boolean,
    normalIcon: ImageVector,
    normalDescription: String,
    rotationProvider: () -> Float,
) {
    val arrowDescription = stringResource(R.string.home_scroll_to_top)
    AnimatedContent(
        targetState = arrow,
        transitionSpec = {
            (fadeIn(tween(FabMotion.IconInMs, easing = ExpeysiMotion.StandardEasing)) +
                scaleIn(
                    tween(FabMotion.IconInMs, easing = ExpeysiMotion.StandardEasing),
                    initialScale = 0.8f,
                )) togetherWith
                (fadeOut(tween(FabMotion.IconOutMs, easing = ExpeysiMotion.ExitEasing)) +
                    scaleOut(
                        tween(FabMotion.IconOutMs, easing = ExpeysiMotion.ExitEasing),
                        targetScale = 0.8f,
                    ))
        },
        contentAlignment = Alignment.Center,
        label = "expeysiFabIcon",
    ) { showArrow ->
        if (showArrow) {
            Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = arrowDescription,
                modifier = Modifier.size(24.dp),
            )
        } else {
            Icon(
                imageVector = normalIcon,
                contentDescription = normalDescription,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer { rotationZ = rotationProvider() },
            )
        }
    }
}

@Composable
private fun fabAccentColor(accent: ExpeysiFabAccent): Color = when (accent) {
    ExpeysiFabAccent.Default -> MaterialTheme.colorScheme.onSurfaceVariant
    ExpeysiFabAccent.Primary -> MaterialTheme.colorScheme.primary
    ExpeysiFabAccent.Income -> LocalFinanceColors.current.income
    ExpeysiFabAccent.Expense -> LocalFinanceColors.current.expense
    ExpeysiFabAccent.Tertiary -> MaterialTheme.colorScheme.tertiary
}

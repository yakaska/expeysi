package com.expeysi.app.ui.theme

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp

/** Единые параметры движения всего ledger-интерфейса. */
internal object ExpeysiMotion {
    const val MICRO_MS = 110
    const val COLOR_MS = 160
    const val CHIP_MS = 160
    const val AMOUNT_MS = 200
    const val TAB_MS = 230
    const val EXPAND_MS = 260
    const val COLLAPSE_MS = 220
    const val NAVIGATION_MS = 280
    const val FADE_THROUGH_MS = 220
    const val CHART_MS = 350
    const val ITEM_FADE_MS = 160

    val NavigationOffset = 28.dp
    val TabOffset = 20.dp
    val AmountOffset = 6.dp

    val StandardEasing = FastOutSlowInEasing
    val EnterEasing = LinearOutSlowInEasing
    val ExitEasing = FastOutLinearInEasing

    fun <T> standard(durationMillis: Int = COLOR_MS): TweenSpec<T> = tween(durationMillis = durationMillis, easing = StandardEasing)

    fun <T> enter(durationMillis: Int = FADE_THROUGH_MS): TweenSpec<T> = tween(durationMillis = durationMillis, easing = EnterEasing)

    fun <T> exit(durationMillis: Int = FADE_THROUGH_MS): TweenSpec<T> = tween(durationMillis = durationMillis, easing = ExitEasing)

    fun <T> placement(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
}

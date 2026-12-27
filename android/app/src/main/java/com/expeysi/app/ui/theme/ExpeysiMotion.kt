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
    const val MicroMs = 110
    const val ColorMs = 160
    const val ChipMs = 160
    const val AmountMs = 200
    const val TabMs = 230
    const val ExpandMs = 260
    const val CollapseMs = 220
    const val NavigationMs = 280
    const val FadeThroughMs = 220
    const val ChartMs = 350
    const val ItemFadeMs = 160

    val NavigationOffset = 28.dp
    val TabOffset = 20.dp
    val AmountOffset = 6.dp

    val StandardEasing = FastOutSlowInEasing
    val EnterEasing = LinearOutSlowInEasing
    val ExitEasing = FastOutLinearInEasing

    fun <T> standard(durationMillis: Int = ColorMs): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = StandardEasing)

    fun <T> enter(durationMillis: Int = FadeThroughMs): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = EnterEasing)

    fun <T> exit(durationMillis: Int = FadeThroughMs): TweenSpec<T> =
        tween(durationMillis = durationMillis, easing = ExitEasing)

    fun <T> placement(): SpringSpec<T> =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        )
}

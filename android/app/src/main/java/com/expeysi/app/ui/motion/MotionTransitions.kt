package com.expeysi.app.ui.motion

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntSize
import com.expeysi.app.ui.theme.ExpeysiMotion

/** Появление экрана вдоль горизонтали; знак offsetPx задаёт сторону. */
internal fun sharedAxisEnter(offsetPx: Int): EnterTransition = slideInHorizontally(
    animationSpec = ExpeysiMotion.enter(ExpeysiMotion.NAVIGATION_MS),
    initialOffsetX = { offsetPx },
) + fadeIn(animationSpec = ExpeysiMotion.enter(ExpeysiMotion.NAVIGATION_MS))

/** Исчезновение экрана вдоль горизонтали; знак offsetPx задаёт сторону. */
internal fun sharedAxisExit(offsetPx: Int): ExitTransition = slideOutHorizontally(
    animationSpec = ExpeysiMotion.exit(ExpeysiMotion.NAVIGATION_MS),
    targetOffsetX = { offsetPx },
) + fadeOut(animationSpec = ExpeysiMotion.exit(ExpeysiMotion.NAVIGATION_MS))

/** Исходящее содержимое гаснет первым, входящее появляется после короткой паузы. */
internal fun fadeThrough(): ContentTransform {
    val exitMs = 90
    val enterMs = ExpeysiMotion.FADE_THROUGH_MS - exitMs
    return ContentTransform(
        targetContentEnter = fadeIn(
            animationSpec = tween(
                durationMillis = enterMs,
                delayMillis = exitMs,
                easing = ExpeysiMotion.EnterEasing,
            ),
        ),
        initialContentExit = fadeOut(
            animationSpec = tween(
                durationMillis = exitMs,
                easing = ExpeysiMotion.ExitEasing,
            ),
        ),
        sizeTransform = null,
    )
}

/** Направленный переход между вкладками: direction > 0 — вправо по порядку. */
internal fun tabTransition(direction: Int, offsetPx: Int): ContentTransform {
    val signedOffset = kotlin.math.abs(offsetPx) * if (direction >= 0) 1 else -1
    val enter = slideInHorizontally(
        animationSpec = ExpeysiMotion.enter(ExpeysiMotion.TAB_MS),
        initialOffsetX = { signedOffset },
    ) + fadeIn(animationSpec = ExpeysiMotion.enter(ExpeysiMotion.TAB_MS))
    val exit = slideOutHorizontally(
        animationSpec = ExpeysiMotion.exit(ExpeysiMotion.TAB_MS),
        targetOffsetX = { -signedOffset },
    ) + fadeOut(animationSpec = ExpeysiMotion.exit(ExpeysiMotion.TAB_MS))
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        sizeTransform = SizeTransform(clip = false) { _, _ ->
            ExpeysiMotion.standard<IntSize>(ExpeysiMotion.TAB_MS)
        },
    )
}

internal fun expandEnter(): EnterTransition = expandVertically(
    animationSpec = ExpeysiMotion.standard(ExpeysiMotion.EXPAND_MS),
    expandFrom = Alignment.Top,
) + fadeIn(animationSpec = ExpeysiMotion.standard(ExpeysiMotion.EXPAND_MS))

internal fun expandExit(): ExitTransition = shrinkVertically(
    animationSpec = ExpeysiMotion.standard(ExpeysiMotion.COLLAPSE_MS),
    shrinkTowards = Alignment.Top,
) + fadeOut(animationSpec = ExpeysiMotion.standard(ExpeysiMotion.COLLAPSE_MS))

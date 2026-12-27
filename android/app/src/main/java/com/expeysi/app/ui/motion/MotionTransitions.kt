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
import androidx.compose.animation.togetherWith
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntSize
import com.expeysi.app.ui.theme.ExpeysiMotion

/** Появление экрана вдоль горизонтали; знак offsetPx задаёт сторону. */
internal fun sharedAxisEnter(offsetPx: Int): EnterTransition =
    slideInHorizontally(
        animationSpec = ExpeysiMotion.enter(ExpeysiMotion.NavigationMs),
        initialOffsetX = { offsetPx },
    ) + fadeIn(animationSpec = ExpeysiMotion.enter(ExpeysiMotion.NavigationMs))

/** Исчезновение экрана вдоль горизонтали; знак offsetPx задаёт сторону. */
internal fun sharedAxisExit(offsetPx: Int): ExitTransition =
    slideOutHorizontally(
        animationSpec = ExpeysiMotion.exit(ExpeysiMotion.NavigationMs),
        targetOffsetX = { offsetPx },
    ) + fadeOut(animationSpec = ExpeysiMotion.exit(ExpeysiMotion.NavigationMs))

/** Исходящее содержимое гаснет первым, входящее появляется после короткой паузы. */
internal fun fadeThrough(): ContentTransform {
    val exitMs = 90
    val enterMs = ExpeysiMotion.FadeThroughMs - exitMs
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
        animationSpec = ExpeysiMotion.enter(ExpeysiMotion.TabMs),
        initialOffsetX = { signedOffset },
    ) + fadeIn(animationSpec = ExpeysiMotion.enter(ExpeysiMotion.TabMs))
    val exit = slideOutHorizontally(
        animationSpec = ExpeysiMotion.exit(ExpeysiMotion.TabMs),
        targetOffsetX = { -signedOffset },
    ) + fadeOut(animationSpec = ExpeysiMotion.exit(ExpeysiMotion.TabMs))
    return ContentTransform(
        targetContentEnter = enter,
        initialContentExit = exit,
        sizeTransform = SizeTransform(clip = false) { _, _ ->
            ExpeysiMotion.standard<IntSize>(ExpeysiMotion.TabMs)
        },
    )
}

internal fun expandEnter(): EnterTransition =
    expandVertically(
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.ExpandMs),
        expandFrom = Alignment.Top,
    ) + fadeIn(animationSpec = ExpeysiMotion.standard(ExpeysiMotion.ExpandMs))

internal fun expandExit(): ExitTransition =
    shrinkVertically(
        animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CollapseMs),
        shrinkTowards = Alignment.Top,
    ) + fadeOut(animationSpec = ExpeysiMotion.standard(ExpeysiMotion.CollapseMs))

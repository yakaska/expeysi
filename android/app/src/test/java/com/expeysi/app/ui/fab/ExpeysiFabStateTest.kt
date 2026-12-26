package com.expeysi.app.ui.fab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpeysiFabStateTest {
    private fun policy() = FabScrollPolicy(
        reverseHysteresisPx = 56f,
        reengageHysteresisPx = 24f,
    ).also { it.setViewport(1_000) }

    @Test
    fun atStartFabIsCollapsed() {
        val state = policy()
        assertEquals(0f, state.offsetPx)
        assertFalse(state.isScrollToTop)
    }

    @Test
    fun smallScrollDoesNotSwitchFab() {
        val state = policy()
        state.onScroll(300f)
        assertFalse(state.isScrollToTop)
        state.onScroll(400f)
        assertFalse(state.isScrollToTop)
    }

    @Test
    fun oneViewportDownShowsScrollToTop() {
        val state = policy()
        state.onScroll(999f)
        assertFalse(state.isScrollToTop)
        state.onScroll(1f)
        assertTrue(state.isScrollToTop)
    }

    @Test
    fun continuingDownKeepsScrollToTop() {
        val state = policy()
        state.onScroll(1_500f)
        state.onScroll(800f)
        assertTrue(state.isScrollToTop)
        assertEquals(2_300f, state.offsetPx)
    }

    @Test
    fun smallJitterDoesNotSwitchEitherWay() {
        val state = policy()
        state.onScroll(1_200f)
        assertTrue(state.isScrollToTop)
        state.onScroll(-20f)
        state.onScroll(12f)
        state.onScroll(-18f)
        assertTrue(state.isScrollToTop)
        state.onScroll(-30f)
        state.onScroll(15f)
        state.onScroll(-25f)
        assertTrue(state.isScrollToTop)
    }

    @Test
    fun deliberateReverseScrollReturnsCreationFab() {
        val state = policy()
        state.onScroll(1_500f)
        state.onScroll(-55f)
        assertTrue(state.isScrollToTop)
        state.onScroll(-1f)
        assertFalse(state.isScrollToTop)
    }

    @Test
    fun forwardScrollReengagesOnlyAfterDownwardHysteresis() {
        val state = policy()
        state.onScroll(1_500f)
        state.onScroll(-100f)
        assertFalse(state.isScrollToTop)
        state.onScroll(23f)
        assertFalse(state.isScrollToTop)
        state.onScroll(1f)
        assertTrue(state.isScrollToTop)
    }

    @Test
    fun reachingStartAlwaysRestoresCreationFab() {
        val state = policy()
        state.onScroll(300f)
        state.onScroll(800f)
        assertTrue(state.isScrollToTop)
        state.onReachedStart()
        assertFalse(state.isScrollToTop)
        assertEquals(0f, state.offsetPx)
    }

    @Test
    fun shortListNeverReceivesScrollMovement() {
        val state = policy()
        repeat(20) { state.onScroll(2f) }
        assertFalse(state.isScrollToTop)
    }

    @Test
    fun restoredPositionFindsScrollToTopWithoutAssumingEqualItemHeights() {
        val atTop = policy()
        atTop.restoreFromVisiblePosition(firstIndex = 0, firstItemOffsetPx = 0)
        assertFalse(atTop.isScrollToTop)

        val insideTallFirstItem = policy()
        insideTallFirstItem.restoreFromVisiblePosition(firstIndex = 0, firstItemOffsetPx = 1_200)
        assertTrue(insideTallFirstItem.isScrollToTop)

        val afterFirstItem = policy()
        afterFirstItem.restoreFromVisiblePosition(firstIndex = 2, firstItemOffsetPx = 0)
        assertTrue(afterFirstItem.isScrollToTop)
    }

    @Test
    fun openMenuFreezesModeAndRecomputesAfterClose() {
        val state = policy()
        state.onMenuOpened()
        state.onScroll(1_500f)
        assertFalse(state.isScrollToTop)
        state.onMenuClosed()
        assertTrue(state.isScrollToTop)
        state.onMenuOpened()
        state.onScroll(-1_500f)
        assertTrue(state.isScrollToTop)
        state.onMenuClosed()
        assertFalse(state.isScrollToTop)
    }

    @Test
    fun programmaticScrollDoesNotToggleAndFinishesAtStart() {
        val state = policy()
        state.onScroll(1_200f)
        assertTrue(state.isScrollToTop)
        state.onProgrammaticStarted()
        state.onScroll(-500f)
        state.onScroll(-500f)
        assertTrue(state.isScrollToTop)
        state.onProgrammaticEnded(atStart = true)
        assertFalse(state.isScrollToTop)
        assertEquals(0f, state.offsetPx)
    }

    @Test
    fun interruptedProgrammaticScrollUsesCurrentPosition() {
        val state = policy()
        state.onScroll(1_500f)
        state.onProgrammaticStarted()
        state.onScroll(-400f)
        state.onProgrammaticEnded(atStart = false)
        assertTrue(state.isScrollToTop)

        val nearTop = policy()
        nearTop.onScroll(1_500f)
        nearTop.onProgrammaticStarted()
        nearTop.onScroll(-1_200f)
        nearTop.onProgrammaticEnded(atStart = false)
        assertFalse(nearTop.isScrollToTop)
    }

    @Test
    fun modePriorityIsMenuThenProgrammaticThenThreshold() {
        assertEquals(ExpeysiFabMode.Expanded, resolveExpeysiFabMode(true, true, true))
        assertEquals(ExpeysiFabMode.ScrollToTop, resolveExpeysiFabMode(false, true, false))
        assertEquals(ExpeysiFabMode.ScrollToTop, resolveExpeysiFabMode(false, false, true))
        assertEquals(ExpeysiFabMode.Collapsed, resolveExpeysiFabMode(false, false, false))
    }

    @Test
    fun speedDialAppearsFromNearestActionAndDisappearsFromFarthest() {
        val count = 4
        // Список задан сверху вниз: долг, перевод, доход, расход.
        assertEquals(listOf(90, 60, 30, 0), (0 until count).map { speedDialEnterDelayMs(it, count) })
        // Закрытие идёт обратно: сверху вниз, долг исчезает первым.
        assertEquals(listOf(0, 20, 40, 60), (0 until count).map(::speedDialExitDelayMs))
    }

    @Test
    fun fabStateCanOpenCloseAndToggle() {
        val state = ExpeysiFabState()
        assertFalse(state.expanded)
        state.open()
        assertTrue(state.expanded)
        state.close()
        assertFalse(state.expanded)
        state.toggle()
        assertTrue(state.expanded)
    }

}

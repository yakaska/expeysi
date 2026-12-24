package com.expeysi.app.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeActionButtonStateTest {

    @Test
    fun `hides while scrolling down`() {
        assertFalse(
            homeFabVisibleAfterScroll(
                previousIndex = 0,
                previousOffset = 0,
                currentIndex = 0,
                currentOffset = 40,
                scrolling = true,
                wasVisible = true,
            ),
        )
        assertFalse(
            homeFabVisibleAfterScroll(
                previousIndex = 0,
                previousOffset = 40,
                currentIndex = 1,
                currentOffset = 0,
                scrolling = true,
                wasVisible = false,
            ),
        )
    }

    @Test
    fun `shows while scrolling up`() {
        assertTrue(
            homeFabVisibleAfterScroll(
                previousIndex = 1,
                previousOffset = 0,
                currentIndex = 0,
                currentOffset = 40,
                scrolling = true,
                wasVisible = false,
            ),
        )
        assertTrue(
            homeFabVisibleAfterScroll(
                previousIndex = 0,
                previousOffset = 40,
                currentIndex = 0,
                currentOffset = 20,
                scrolling = true,
                wasVisible = false,
            ),
        )
    }

    @Test
    fun `does not return when scrolling stops mid-list`() {
        assertFalse(
            homeFabVisibleAfterScroll(
                previousIndex = 0,
                previousOffset = 40,
                currentIndex = 0,
                currentOffset = 40,
                scrolling = false,
                wasVisible = false,
            ),
        )
        assertTrue(
            homeFabVisibleAfterScroll(
                previousIndex = 0,
                previousOffset = 40,
                currentIndex = 0,
                currentOffset = 40,
                scrolling = false,
                wasVisible = true,
            ),
        )
    }

    @Test
    fun `returns at the top when scrolling stops`() {
        assertTrue(
            homeFabVisibleAfterScroll(
                previousIndex = 0,
                previousOffset = 20,
                currentIndex = 0,
                currentOffset = 0,
                scrolling = false,
                wasVisible = false,
            ),
        )
    }

    @Test
    fun `keeps visibility when scrolling makes no progress`() {
        assertFalse(
            homeFabVisibleAfterScroll(
                previousIndex = 0,
                previousOffset = 40,
                currentIndex = 0,
                currentOffset = 40,
                scrolling = true,
                wasVisible = false,
            ),
        )
        assertTrue(
            homeFabVisibleAfterScroll(
                previousIndex = 0,
                previousOffset = 40,
                currentIndex = 0,
                currentOffset = 40,
                scrolling = true,
                wasVisible = true,
            ),
        )
    }
}

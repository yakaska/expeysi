package com.expeysi.app.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

class ExpandableFabMenuScopeTest {
    @Test
    fun expandedMenuCollapsesBeforeRunningActionExactlyOnce() {
        var expanded = true
        val calls = mutableListOf<String>()
        val scope = ExpandableFabMenuScope(
            isExpanded = { expanded },
            collapse = {
                calls += "collapse"
                expanded = false
            },
        )

        scope.closeAndRun { calls += "action" }

        assertEquals(listOf("collapse", "action"), calls)
    }

    @Test
    fun closedMenuDoesNothing() {
        val calls = mutableListOf<String>()
        val scope = ExpandableFabMenuScope(
            isExpanded = { false },
            collapse = { calls += "collapse" },
        )

        scope.closeAndRun { calls += "action" }

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun secondClickAfterCollapseDoesNothing() {
        var expanded = true
        val calls = mutableListOf<String>()
        val scope = ExpandableFabMenuScope(
            isExpanded = { expanded },
            collapse = {
                calls += "collapse"
                expanded = false
            },
        )

        scope.closeAndRun { calls += "action" }
        scope.closeAndRun { calls += "action-again" }

        assertEquals(listOf("collapse", "action"), calls)
    }
}

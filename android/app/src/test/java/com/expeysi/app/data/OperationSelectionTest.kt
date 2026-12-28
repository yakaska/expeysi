package com.expeysi.app.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OperationSelectionTest {
    @Test
    fun `счёт общий для форм а категории и книги независимы`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("operation_selection_test", Context.MODE_PRIVATE)
        val store = DebtFormSelectionStore(prefs)
        store.rememberSelection("u", "f", "b", "account", "card")
        store.rememberSelection("u", "f", "b", "income", "salary")
        store.rememberSelection("u", "f", "b", "expense", "food")
        val reopened = DebtFormSelectionStore(prefs)
        assertEquals("card", reopened.accountId("u", "f", "b"))
        assertEquals("salary", reopened.selection("u", "f", "b", "income"))
        assertEquals("food", reopened.selection("u", "f", "b", "expense"))
        assertNull(reopened.selection("u", "f", "other", "expense"))
        assertNull(reopened.selection("other", "f", "b", "expense"))
        assertNull(reopened.selection("u", "other", "b", "expense"))
    }
}

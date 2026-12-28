package com.expeysi.app.data.ledger

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HomeVisibilityTest {
    private val book = UUID.randomUUID()

    @Test
    fun `сохраняет все комбинации и возвращает исходную видимость после сброса`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = LedgerSelectionStore(app)
        val defaults = HomeVisibility(true, true, true, true)
        assertEquals(defaults, store.homeVisibility("user", "family", book))
        for (mask in 0..15) {
            val selection = HomeVisibility(
                balance = mask and 1 != 0,
                debts = mask and 2 != 0,
                summary = mask and 4 != 0,
                transactions = mask and 8 != 0,
            )
            store.saveHomeVisibility("user", "family", book, selection)
            val restored = LedgerSelectionStore(app).homeVisibility("user", "family", book)
            assertEquals(selection, restored)
            assertEquals(mask != 0, restored.anyVisible)
        }
    }

    @Test
    fun `скрытые карточки не переносятся между пользователями семьями и книгами`() {
        val store = LedgerSelectionStore(ApplicationProvider.getApplicationContext())
        store.saveHomeVisibility("user", "family", book, HomeVisibility(balance = false))
        assertEquals(HomeVisibility(), store.homeVisibility("other", "family", book))
        assertEquals(HomeVisibility(), store.homeVisibility("user", "other", book))
        assertEquals(HomeVisibility(), store.homeVisibility("user", "family", UUID.randomUUID()))
    }
}

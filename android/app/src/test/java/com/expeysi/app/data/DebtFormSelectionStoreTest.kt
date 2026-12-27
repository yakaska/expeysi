package com.expeysi.app.data

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Локальное запоминание последних контрагента и счёта формы нового долга. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DebtFormSelectionStoreTest {

    private lateinit var prefs: SharedPreferences
    private lateinit var store: DebtFormSelectionStore

    private val userId = "user-1"
    private val familyId = "family-1"
    private val bookId = "book-1"

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        prefs = context.getSharedPreferences("debt_form_selection_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        store = DebtFormSelectionStore(prefs)
    }

    @Test
    fun `сохраняет последних контрагента и счёт`() {
        store.select(userId, familyId, bookId, "party-a", "account-a")

        assertEquals("party-a", store.partyId(userId, familyId, bookId))
        assertEquals("account-a", store.accountId(userId, familyId, bookId))

        val reopened = DebtFormSelectionStore(prefs)
        assertEquals("party-a", reopened.partyId(userId, familyId, bookId))
        assertEquals("account-a", reopened.accountId(userId, familyId, bookId))
    }

    @Test
    fun `повторное сохранение обновляет оба выбора`() {
        store.select(userId, familyId, bookId, "party-a", "account-a")
        store.select(userId, familyId, bookId, "party-b", "account-b")

        assertEquals("party-b", store.partyId(userId, familyId, bookId))
        assertEquals("account-b", store.accountId(userId, familyId, bookId))
    }

    @Test
    fun `счёт null очищает последний счёт, но не контрагента`() {
        store.select(userId, familyId, bookId, "party-a", "account-a")
        store.select(userId, familyId, bookId, "party-b", null)

        assertEquals("party-b", store.partyId(userId, familyId, bookId))
        assertNull(store.accountId(userId, familyId, bookId))
    }

    @Test
    fun `выборы изолированы по пользователю, семье и книге`() {
        store.select("user-1", "family-1", "book-1", "party-1", "account-1")
        store.select("user-2", "family-1", "book-1", "party-2", "account-2")
        store.select("user-1", "family-2", "book-1", "party-3", "account-3")
        store.select("user-1", "family-1", "book-2", "party-4", "account-4")

        assertEquals("party-1", store.partyId("user-1", "family-1", "book-1"))
        assertEquals("account-1", store.accountId("user-1", "family-1", "book-1"))
        assertEquals("party-2", store.partyId("user-2", "family-1", "book-1"))
        assertEquals("account-2", store.accountId("user-2", "family-1", "book-1"))
        assertEquals("party-3", store.partyId("user-1", "family-2", "book-1"))
        assertEquals("account-3", store.accountId("user-1", "family-2", "book-1"))
        assertEquals("party-4", store.partyId("user-1", "family-1", "book-2"))
        assertEquals("account-4", store.accountId("user-1", "family-1", "book-2"))
    }

    @Test
    fun `очистка счёта не затрагивает другие области`() {
        store.select(userId, familyId, bookId, "party-a", "account-a")
        store.select(userId, "family-2", bookId, "party-b", "account-b")
        store.select(userId, familyId, bookId, "party-c", null)

        assertEquals("party-c", store.partyId(userId, familyId, bookId))
        assertNull(store.accountId(userId, familyId, bookId))
        assertEquals("party-b", store.partyId(userId, "family-2", bookId))
        assertEquals("account-b", store.accountId(userId, "family-2", bookId))
    }

    @Test
    fun `для неизвестной области возвращает null`() {
        assertNull(store.partyId("unknown-user", familyId, bookId))
        assertNull(store.accountId("unknown-user", familyId, bookId))
    }
}

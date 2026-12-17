package com.expeysi.app.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.expeysi.app.domain.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * «Последние выборы» пользователя: ключи раздельны по userId, записи
 * переживают пересоздание объекта стора (SharedPreferences).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LastTransactionSelectionStoreTest {

    private lateinit var context: Context
    private lateinit var store: LastTransactionSelectionStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = LastTransactionSelectionStore(
            context.getSharedPreferences("selection_test", Context.MODE_PRIVATE),
        )
    }

    private fun freshStore() = LastTransactionSelectionStore(
        context.getSharedPreferences("selection_test", Context.MODE_PRIVATE),
    )

    @Test
    fun `пустые выборы возвращают null`() {
        assertNull(store.accountId("user"))
        assertNull(store.categoryId("user", TxType.EXPENSE))
        assertNull(store.counterpartyId("user"))
    }

    @Test
    fun `счёт категория и контрагент запоминаются и восстанавливаются`() {
        store.selectAccount("user", "account-1")
        store.selectCategory("user", TxType.EXPENSE, "category-1")
        store.selectCounterparty("user", "counterparty-1")
        assertEquals("account-1", store.accountId("user"))
        assertEquals("category-1", store.categoryId("user", TxType.EXPENSE))
        assertEquals("counterparty-1", store.counterpartyId("user"))
    }

    @Test
    fun `категории разных типов не пересекаются`() {
        store.selectCategory("user", TxType.EXPENSE, "spend")
        store.selectCategory("user", TxType.INCOME, "earn")
        assertEquals("spend", store.categoryId("user", TxType.EXPENSE))
        assertEquals("earn", store.categoryId("user", TxType.INCOME))
    }

    @Test
    fun `выборы разных пользователей не пересекаются`() {
        store.selectCounterparty("user-1", "counterparty-1")
        store.selectCounterparty("user-2", "counterparty-2")
        assertEquals("counterparty-1", store.counterpartyId("user-1"))
        assertEquals("counterparty-2", store.counterpartyId("user-2"))
        store.selectAccount("user-1", "account-1")
        assertNull(store.accountId("user-2"))
    }

    @Test
    fun `записи переживают пересоздание стора`() {
        store.selectCounterparty("user", "counterparty-1")
        store.selectAccount("user", "account-1")
        store.selectCategory("user", TxType.DEBT_BORROW, "category-1")
        val fresh = freshStore()
        assertEquals("counterparty-1", fresh.counterpartyId("user"))
        assertEquals("account-1", fresh.accountId("user"))
        assertEquals("category-1", fresh.categoryId("user", TxType.DEBT_BORROW))
    }

    @Test
    fun `повторный выбор затирает прежний`() {
        store.selectCounterparty("user", "counterparty-1")
        store.selectCounterparty("user", "counterparty-2")
        assertEquals("counterparty-2", store.counterpartyId("user"))
    }
}

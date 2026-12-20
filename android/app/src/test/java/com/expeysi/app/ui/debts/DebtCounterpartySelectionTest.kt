package com.expeysi.app.ui.debts

import com.expeysi.app.data.db.CounterpartyEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DebtCounterpartySelectionTest {

    private val last = CounterpartyEntity(id = "last", name = "Анна", type = "person", updatedAt = 0L)

    @Test
    fun `новая операция без выбора получает последнего контрагента`() = runBlocking {
        val selection = MutableStateFlow<String?>(null)
        restoreLastCounterparty(false, "", selection) { last.id }
        assertEquals(last.id, selection.value)
    }

    @Test
    fun `при правке и явном выборе сохранённый контрагент не загружается`() = runBlocking {
        val selection = MutableStateFlow<String?>(null)
        restoreLastCounterparty(true, "", selection) { error("Редактирование") }
        restoreLastCounterparty(false, "route", selection) { error("Контрагент задан маршрутом") }
        assertNull(selection.value)
        selection.value = "manual"
        restoreLastCounterparty(false, "", selection) { error("Контрагент уже выбран") }
        assertEquals("manual", selection.value)
    }

    @Test
    fun `выбор во время загрузки имеет приоритет над сохранённым контрагентом`() = runBlocking {
        val selection = MutableStateFlow<String?>(null)
        val result = CompletableDeferred<String>()
        val restore = launch(start = CoroutineStart.UNDISPATCHED) {
            restoreLastCounterparty(false, "", selection) { result.await() }
        }
        selection.value = "manual"
        result.complete(last.id)
        restore.join()
        assertEquals("manual", selection.value)
    }

    @Test
    fun `активный контрагент с сохранённым идентификатором доступен для восстановления`() {
        assertEquals(last.id, restorableCounterpartyId(last.id, last))
    }

    @Test
    fun `архивного или удалённого контрагента не подставляем`() {
        assertNull(restorableCounterpartyId(last.id, last.copy(archived = true)))
        assertNull(restorableCounterpartyId(last.id, last.copy(deleted = true)))
    }

    @Test
    fun `при отсутствии записи или несовпадении идентификатора выбор остаётся пустым`() {
        assertNull(restorableCounterpartyId(last.id, null))
        assertNull(restorableCounterpartyId(last.id, last.copy(id = "other")))
        assertNull(restorableCounterpartyId(null, null))
        assertNull(restorableCounterpartyId(" ", last.copy(id = " ")))
    }
}

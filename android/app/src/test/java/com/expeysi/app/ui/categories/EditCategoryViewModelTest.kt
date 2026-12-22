package com.expeysi.app.ui.categories

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Резерв имён категорий: служебные строки файла экспорта — начальные остатки
 * счетов и маркеры корректировок долга — не могут быть пользовательскими
 * категориями, иначе их операции при переимпорте превратились бы в остатки
 * и корректировки. Чистая функция без ViewModel: конструктор экрана требует
 * SavedStateHandle и синхронизации, тестируется сама формула [isSaveableCategoryName].
 */
class EditCategoryViewModelTest {

    @Test
    fun `обычное имя сохраняемо`() {
        assertTrue(isSaveableCategoryName("Еда"))
        assertTrue(isSaveableCategoryName(" Начальный"))
        assertTrue(isSaveableCategoryName("Перевод"))
        assertTrue(isSaveableCategoryName("Долг"))
    }

    @Test
    fun `пустое имя не сохраняемо`() {
        assertFalse(isSaveableCategoryName(""))
        assertFalse(isSaveableCategoryName("   "))
    }

    @Test
    fun `служебные имена строк файла не сохраняемы`() {
        assertFalse(isSaveableCategoryName("Начальный остаток"))
        assertFalse(isSaveableCategoryName("Начальный остаток долга"))
        assertFalse(isSaveableCategoryName("Списание долга"))
        // Пробелы по краям не спасают: импорт распознаёт и обрезанные строки.
        assertFalse(isSaveableCategoryName(" Списание долга "))
    }

    @Test
    fun `похожие но не служебные имена сохраняемы`() {
        // Точное совпадение, а не префикс: пользовательские «Начальный остаток
        // денег» и «Долги» импорт маркерными строками не считает.
        assertTrue(isSaveableCategoryName("Начальный остаток денег"))
        assertTrue(isSaveableCategoryName("Списание долга частичное"))
        assertTrue(isSaveableCategoryName("Списанb"))
    }
}

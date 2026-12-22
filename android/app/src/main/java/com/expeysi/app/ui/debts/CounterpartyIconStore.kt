package com.expeysi.app.ui.debts

import android.content.SharedPreferences
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Локальный выбор иконки и цвета контрагента для аватара. null — без выбора:
 * аватар рисуется детерминированным ярким тоном и инициалами.
 *
 * Предпочтения НЕ синхронизируются: поля контрагента в Room и Firestore
 * не расширяются, схема и syncing не затрагиваются.
 */
data class CounterpartyIconPref(
    /** Ключ иконки из общего набора приложения (IconCatalog). null — инициалы. */
    val iconKey: String? = null,
    /** Ключ цвета из общей палитры приложения (CategoryPalette). null — тон по id. */
    val colorKey: String? = null,
)

/**
 * Локальные предпочтения аватаров контрагентов устройства: per-контрагентные
 * ключи иконки и цвета в общих SharedPreferences приложения. Хранение то же,
 * что у прочих локальных настроек («expeysi_prefs»), переживает перезапуск;
 * реактивная выдача через StateFlow обновляет все аватары сразу.
 */
@Singleton
class CounterpartyIconStore @Inject constructor(
    private val sharedPrefs: SharedPreferences,
) {
    private val _prefs = MutableStateFlow(readPrefs())

    /** Карта id -> выбор локальных предпочтений; отсутствие записи — значение по умолчанию. */
    val prefs: StateFlow<Map<String, CounterpartyIconPref>> = _prefs.asStateFlow()

    /** Сохранённый выбор контрагента или значения по умолчанию. */
    fun prefOf(id: String): CounterpartyIconPref = prefs.value[id] ?: CounterpartyIconPref()

    /** Применяет выбор: пустые значения пишутся пустыми строками, чтобы не остались прежние. */
    fun update(id: String, pref: CounterpartyIconPref) {
        sharedPrefs.edit {
            putString(KEY_PREFIX_ICON + id, pref.iconKey.orEmpty())
            putString(KEY_PREFIX_PALETTE + id, pref.colorKey.orEmpty())
        }
        _prefs.value = _prefs.value + (id to pref)
    }

    /** Сброс к детерминированному виду: записи удаляются совсем. */
    fun reset(id: String) {
        sharedPrefs.edit {
            remove(KEY_PREFIX_ICON + id)
            remove(KEY_PREFIX_PALETTE + id)
        }
        _prefs.value = _prefs.value - id
    }

    private fun readPrefs(): Map<String, CounterpartyIconPref> {
        val result = mutableMapOf<String, CounterpartyIconPref>()
        sharedPrefs.all.forEach { (key, value) ->
            val raw = value as? String ?: return@forEach
            when {
                key.startsWith(KEY_PREFIX_ICON) -> {
                    val id = key.removePrefix(KEY_PREFIX_ICON)
                    result[id] = result.getOrPut(id) { CounterpartyIconPref() }
                        .copy(iconKey = raw.takeIf { it.isNotEmpty() })
                }

                key.startsWith(KEY_PREFIX_PALETTE) -> {
                    val id = key.removePrefix(KEY_PREFIX_PALETTE)
                    result[id] = result.getOrPut(id) { CounterpartyIconPref() }
                        .copy(colorKey = raw.takeIf { it.isNotEmpty() })
                }
            }
        }
        return result
    }

    companion object {
        /** Пары ключей на контрагента: префикс + id. Пустая строка — без выбора. */
        const val KEY_PREFIX_ICON = "counterparty_icon_"
        const val KEY_PREFIX_PALETTE = "counterparty_palette_"
    }
}

/**
 * Доступ к локальному хранилищу предпочтений из композиции: провайдится
 * в корне приложения (MainActivity), как и прочие композиционные локали.
 * null (превью, изоляция) — аватары читают только вид по умолчанию.
 */
val LocalCounterpartyIconStore = staticCompositionLocalOf<CounterpartyIconStore?> { null }

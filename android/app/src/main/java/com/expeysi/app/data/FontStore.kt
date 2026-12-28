package com.expeysi.app.data

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Гарнитура интерфейса: Manrope по умолчанию, Inter и Golos Text — альтернативы. */
enum class FontChoice {
    MANROPE,
    INTER,
    GOLOS,
}

/** Выбранная гарнитура. Хранится локально и не синхронизируется между устройствами. */
@Singleton
class FontStore @Inject constructor(
    private val prefs: SharedPreferences,
) {
    private val _choice = MutableStateFlow(prefs.restoreChoice())
    val choice: StateFlow<FontChoice> = _choice.asStateFlow()

    fun set(choice: FontChoice) {
        prefs.edit().putString(KEY, choice.name).apply()
        _choice.value = choice
    }

    private fun SharedPreferences.restoreChoice(): FontChoice {
        val stored = getString(KEY, null) ?: return FontChoice.MANROPE
        return runCatching { FontChoice.valueOf(stored) }.getOrDefault(FontChoice.MANROPE)
    }

    private companion object {
        const val KEY = "font_choice"
    }
}

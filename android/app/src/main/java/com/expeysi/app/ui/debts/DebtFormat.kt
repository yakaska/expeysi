package com.expeysi.app.ui.debts

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.expeysi.app.R
import com.expeysi.app.ui.common.AmountFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/*
 * Общие форматы долговых экранов: суммы и дата-время строк. Дата и время —
 * по локали ресурсов (языку приложения) с учётом системной настройки
 * «24-часовой формат»: явная настройка главнее локали, каким бы ни был язык,
 * а без неё 12 или 24 часа решает шаблон локали. Дата и время собираются в
 * одной локали — смешанных подписей нет. Согласовано с часами устройства
 * (`ui/home/DeviceTime.kt`), но локаль тут ресурсов, а не системная: подписи
 * рядом со строками UI должны быть на языке приложения.
 */

/** Узкий неразрывный пробел: разряды суммы и знак валюты не рвутся на переносе. */
internal const val DEBT_THIN_SPACE = "\u202F"

/** Настройка TIME_12_24: явный 24-часовой формат часов. */
private const val SETTING_24H = "24"

/** Настройка TIME_12_24: явный 12-часовой формат часов. */
private const val SETTING_12H = "12"

/** Валюта, у которой в суммах и подписях показывается ISO-код вместо глифа. */
private const val CODE_SYMBOL = "VND"

/**
 * Форматтеры одной локали для долговых строк: создаются один раз и
 * переиспользуются из кэша, как у `LocalizedDates` (не в каждом кадре).
 */
private class DebtFormatters(locale: Locale) {

    /** Компактный день-месяц без года: «18 дек.» / «18 Dec». */
    val dayMonth: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", locale)

    /** Дата с годом: «18 дек. 2024 г.» / «Dec 18, 2024». */
    val dateWithYear: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)

    /** Время по явной 24-часовой настройке: часы:минуты. */
    val time24: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale)

    /** Время по явной 12-часовой настройке: час с маркером AM/PM. */
    val time12: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", locale)

    /** Время без явной настройки: шаблон локали сам решает 12 или 24 часа. */
    val timeLocale: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
}

private val formattersByLocale = ConcurrentHashMap<Locale, DebtFormatters>()

private fun formatters(locale: Locale): DebtFormatters = formattersByLocale.computeIfAbsent(locale, ::DebtFormatters)

/** Значение настройки «24-часовой формат» («24»/«12»); null — не задана. */
private fun time12Or24Setting(context: Context): String? =
    Settings.System.getString(context.contentResolver, Settings.System.TIME_12_24)

/**
 * Часовое время [time] в формате устройства: настройка 12/24
 * ([setting12Or24], null — не задана) и локаль [locale]. Чистая функция
 * для показа и проверок.
 */
internal fun debtTimeText(time: LocalTime, setting12Or24: String?, locale: Locale): String {
    val formatters = formatters(locale)
    val formatter = when (setting12Or24) {
        SETTING_24H -> formatters.time24
        SETTING_12H -> formatters.time12
        else -> formatters.timeLocale
    }
    return formatter.format(time)
}

/** Время операции как на часах телефона: настройка 12/24 и локаль ресурсов. */
@Composable
internal fun debtClockTime(millis: Long): String {
    val time = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
    return debtClockTimeText(time)
}

/**
 * Подпись формы по готовому [LocalTime]: тот же формат часов телефона, что
 * и у [debtClockTime] — настройка «24-часовой формат» главнее локали, без
 * неё решает шаблон локали ресурсов. Погашение долгов хранит время записи
 * уже как LocalTime — конверсии из epoch не нужно.
 */
@Composable
internal fun debtClockTimeText(time: LocalTime): String {
    val context = LocalContext.current
    // Настройка читается один раз на элемент списка: чтение в каждой
    // рекомпозиции лишнее.
    val setting = remember(context) { time12Or24Setting(context) }
    val locale = LocalConfiguration.current.locales[0]
    return debtTimeText(time, setting, locale)
}

/**
 * Дата и время операции одной строкой: сегодня — только время («16:53»),
 * в этом году — день и месяц («18 Dec, 16:53»), в прошлом — с годом
 * («18 дек. 2024 г., 16:53»). Локаль ресурсов и формат часов устройства.
 */
@Composable
internal fun debtCompactDateTime(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val timeText = debtClockTime(millis)
    val today = LocalDate.now(zone)
    if (!date.isBefore(today)) {
        // Сегодня и будущие даты, если появятся, — только время.
        return timeText
    }
    val locale = LocalConfiguration.current.locales[0]
    val dateText = if (date.year == today.year) {
        date.format(formatters(locale).dayMonth)
    } else {
        // Год не текущий — дата обязательно с годом.
        date.format(formatters(locale).dateWithYear)
    }
    return stringResource(R.string.debts_format_datetime, dateText, timeText)
}

/**
 * Сумма долговых экранов: неразрывные группы разрядов и неразрывный пробел
 * перед символом валюты, узкий пробел не даёт сумме разбиться на переносе.
 */
internal fun debtAmount(minor: Long, symbol: String): String =
    AmountFormat.withCurrency(minor, symbol).replace("\u00A0", DEBT_THIN_SPACE)

/** Знак валюты для показа: у VND — ISO-код вместо редкого глифа «₫». */
internal fun debtDisplaySymbol(code: String, symbol: String): String = if (code == CODE_SYMBOL) code else symbol

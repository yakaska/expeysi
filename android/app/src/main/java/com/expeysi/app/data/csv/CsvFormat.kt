package com.expeysi.app.data.csv

import com.expeysi.app.domain.DebtAdjustmentKind

/**
 * Контракт CSV-формата: файл экспорта приложения и файлы импорта из «Бюджета»
 * делят один заголовок и служебные категории маркерных строк. Второй формат
 * импорта — внешняя таблица с колонкой «ID», её разбирает [SheetCsvParser].
 */
object CsvFormat {

    /** Заголовок файла: тот же, что требует [com.expeysi.app.data.importer.BudgetCsvParser]. */
    const val HEADER = "Дата;Время;Название счета;Категория;Сумма;Валюта;Комментарий"

    /**
     * Имена опциональных колонок после «Комментарий»: вид экспорта и импорта
     * приложения. В файлах внешнего «Бюджета» их нет, парсер читает их,
     * только если они заявлены в заголовке.
     */
    const val CATEGORY_ICON_COLUMN = "Иконка категории"
    const val CATEGORY_COLOR_COLUMN = "Цвет категории"
    const val ACCOUNT_ICON_COLUMN = "Иконка счета"
    const val ACCOUNT_COLOR_COLUMN = "Цвет счета"
    const val BALANCE_NAME_COLUMN = "Название баланса"
    const val BALANCE_ICON_COLUMN = "Иконка баланса"
    const val BALANCE_COLOR_COLUMN = "Цвет баланса"
    const val TRANSFER_LINK_COLUMN = "Связка перевода"
    const val FEE_COLUMN = "Комиссия"

    /**
     * Долговые колонки: атрибуты контрагента и поля долговых операций. У строк
     * обычных операций колонки пустые; строками контрагентов считаются долговые
     * операции и маркерные строки корректировок. Колонка «В отчётов» пишется
     * только маркерами корректировок: число «1» — корректировка в отчётах,
     * «0» — нет (у явного выключенного списания пустота потеряла бы смысл).
     * «Цель погашения» — id операции, которую это погашение уменьшает; колонка
     * справочная: импорт всегда создаёт записи со свежими id.
     */
    const val COUNTERPARTY_COLUMN = "Контрагент"
    const val COUNTERPARTY_TYPE_COLUMN = "Тип контрагента"
    const val COUNTERPARTY_NOTE_COLUMN = "Заметка контрагента"
    const val COUNTERPARTY_ARCHIVED_COLUMN = "Архив контрагента"
    const val DEBT_KIND_COLUMN = "Вид долга"
    const val DUE_DATE_COLUMN = "Срок"
    const val COUNT_IN_STATS_COLUMN = "В отчётах"
    const val DEBT_TARGET_COLUMN = "Цель погашения"

    /**
     * Полный заголовок файла экспорта Expeysi: обязательные колонки плюс
     * оформление, связка, комиссия и долговые поля.
     */
    const val EXTENDED_HEADER =
        "$HEADER;$CATEGORY_ICON_COLUMN;$CATEGORY_COLOR_COLUMN;$ACCOUNT_ICON_COLUMN;" +
            "$ACCOUNT_COLOR_COLUMN;$BALANCE_NAME_COLUMN;$BALANCE_ICON_COLUMN;$BALANCE_COLOR_COLUMN;" +
            "$TRANSFER_LINK_COLUMN;$FEE_COLUMN;$COUNTERPARTY_COLUMN;$COUNTERPARTY_TYPE_COLUMN;" +
            "$COUNTERPARTY_NOTE_COLUMN;$COUNTERPARTY_ARCHIVED_COLUMN;$DEBT_KIND_COLUMN;" +
            "$DUE_DATE_COLUMN;$COUNT_IN_STATS_COLUMN;$DEBT_TARGET_COLUMN"

    /**
     * Зарезервированное имя категории служебной строки начального остатка.
     * Экспорт пишет такими строками начальные остатки счетов, импорт
     * распознаёт их и остаток ставит счёту вместо создания операции.
     * Имя запрещено для пользовательских категорий, иначе их операции
     * при переимпорте превратились бы в остатки.
     */
    const val OPENING_ROW_CATEGORY = "Начальный остаток"

    /**
     * Имя категории строк ног перевода в файле. В отличие от [OPENING_ROW_CATEGORY]
     * имя НЕ зарезервировано: пара ног со связкой [TRANSFER_LINK_COLUMN] восстанавливается
     * импортом в настоящий перевод без категории, а в деградировавших случаях
     * (одиночная нога или файл старой версии без связки) категория «Перевод»
     * остаётся у пары обычных операций «расход + доход».
     */
    const val TRANSFER_ROW_CATEGORY = "Перевод"

    /**
     * Имя категории строк долговых операций в файле. НЕ зарезервировано, как
     * «Перевод»: настоящая долговая операция восстанавливается связкой
     * «Контрагент» + валидный «Вид долга», а деградировавшие строки (файл
     * старой версии, невалидный wire, пустой контрагент) остаются обычными
     * операциями этой категории.
     */
    const val DEBT_ROW_CATEGORY = "Долг"

    /**
     * Имена категорий маркерных строк корректировок долга: как и остатки
     * счетов, это состояние контрагента, а не поток. «Название счета» маркерной
     * строки — имя контрагента, а не счёт.
     */
    const val DEBT_OPENING_ROW_CATEGORY = "Начальный остаток долга"
    const val WRITE_OFF_ROW_CATEGORY = "Списание долга"

    /** Имя категории для операции со «сгоревшим» id категории (в норме не случается). */
    const val FALLBACK_CATEGORY = "Без категории"

    /** Служебная ли это строка: точное совпадение с зарезервированным именем. */
    fun isOpeningRowCategory(name: String): Boolean = name.trim() == OPENING_ROW_CATEGORY

    /** Вид корректировки долга по имени маркерной категории; null — имя обычное. */
    fun debtAdjustmentKind(name: String): DebtAdjustmentKind? = when (name.trim()) {
        DEBT_OPENING_ROW_CATEGORY -> DebtAdjustmentKind.OPENING_BALANCE
        WRITE_OFF_ROW_CATEGORY -> DebtAdjustmentKind.WRITE_OFF
        else -> null
    }

    /** Имя маркерной категории вида корректировки: обратная функция [debtAdjustmentKind]. */
    fun debtAdjustmentCategory(kind: DebtAdjustmentKind): String = when (kind) {
        DebtAdjustmentKind.OPENING_BALANCE -> DEBT_OPENING_ROW_CATEGORY
        DebtAdjustmentKind.WRITE_OFF -> WRITE_OFF_ROW_CATEGORY
    }

    /**
     * Зарезервировано ли имя служебными строками файла: пользовательской
     * категории с таким именем быть не может, иначе при переимпорте её
     * операции превратились бы в остатки и корректировки.
     */
    fun isReservedRowCategory(name: String): Boolean = isOpeningRowCategory(name) || debtAdjustmentKind(name) != null
}

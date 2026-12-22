package com.expeysi.app.data.importer

import com.expeysi.app.data.csv.CsvFormat
import com.expeysi.app.domain.TxType
import java.io.InputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeParseException
import javax.inject.Inject

data class BudgetTransaction(
    val accountName: String,
    val categoryName: String,
    val type: TxType,
    val amountMinor: Long,
    val currencyCode: String,
    val date: Long,
    val note: String,
    // Атрибуты оформления из файла экспорта Expeysi; null — колонки в файле нет.
    val categoryIconKey: String? = null,
    val categoryColorKey: String? = null,
    val accountIconKey: String? = null,
    val accountColorKey: String? = null,
    val balanceName: String? = null,
    val balanceIconKey: String? = null,
    val balanceColorKey: String? = null,
    // Связка перевода: ноги одного перевода делят одно значение; null — колонки нет.
    val transferLinkId: String? = null,
    // Комиссия перевода у ноги списания; 0 — колонки нет или она пустая.
    val feeMinor: Long = 0,
    // Контрагент и долговые поля; null — колонки нет или она пустая.
    val counterpartyName: String? = null,
    /** Wire типа контрагента, как записан в файле; разбор — на импорте. */
    val counterpartyType: String? = null,
    val counterpartyNote: String? = null,
    /** «Архив контрагента» = «1»; null — колонки нет или она пустая. */
    val counterpartyArchived: Boolean? = null,
    /** Валидный wire долгового вида («debt_lend»…); иное значение — null. */
    val debtKind: TxType? = null,
    /** «Срок» в формате yyyy-MM-dd; не разобрался — null. */
    val dueDate: Long? = null,
    /** «В отчётов» = «1» либо «0»; null — колонки нет или она пустая. */
    val countInStats: Boolean? = null,
)

class BudgetCsvParser @Inject constructor() {
    private val zone: ZoneId = ZoneId.systemDefault()

    fun parse(input: InputStream): List<BudgetTransaction> = parseText(
        input.bufferedReader(Charsets.UTF_8).use { it.readText() }.removePrefix("\uFEFF"),
    )

    fun parseText(text: String): List<BudgetTransaction> {
        val rows = parseCsvRows(text, detectCsvDelimiter(text)).filter { row -> row.values.any { it.isNotBlank() } }
        if (rows.isEmpty()) throw BudgetImportException(BudgetImportError.EMPTY_FILE)

        val header = rows.first().values.mapIndexed { index, name -> name.trim() to index }.toMap()
        val columns = REQUIRED_COLUMNS.mapValues { (_, name) ->
            header[name] ?: throw BudgetImportException(BudgetImportError.MISSING_COLUMN, column = name)
        }
        // Колонки оформления экспорта Expeysi читаются, только если заявлены в заголовке.
        val optionalColumns = OPTIONAL_COLUMNS.mapNotNull { header[it]?.let { index -> it to index } }.toMap()
        val lastColumn = columns.values.max()

        return rows.drop(1).map { row ->
            if (row.values.size <= lastColumn) {
                throw BudgetImportException(BudgetImportError.TOO_FEW_COLUMNS, line = row.line)
            }
            parseTransaction(row, columns, optionalColumns)
        }.also {
            if (it.isEmpty()) throw BudgetImportException(BudgetImportError.NO_TRANSACTIONS)
        }
    }

    private fun parseTransaction(
        row: CsvRow,
        columns: Map<String, Int>,
        optionalColumns: Map<String, Int>,
    ): BudgetTransaction {
        // Кавыченное поле вербатим (пробелы по краям осмысленны), обычное — без
        // внешних пробелов; см. [CsvRow.cell].
        fun value(column: String) = row.cell(columns.getValue(column))

        // Колонки могут отсутствовать; строка может быть короче заявленных колонок.
        fun optionalValue(column: String): String? = optionalColumns[column]
            ?.takeIf { it < row.values.size }
            ?.let { row.cell(it) }
            ?.takeIf { it.isNotEmpty() }

        val accountName = value("account")
        val categoryName = value("category")
        val currencyCode = value("currency").uppercase()
        if (accountName.isEmpty()) throw BudgetImportException(BudgetImportError.EMPTY_ACCOUNT, line = row.line)
        if (categoryName.isEmpty()) throw BudgetImportException(BudgetImportError.EMPTY_CATEGORY, line = row.line)
        if (!CURRENCY_REGEX.matches(currencyCode)) {
            throw BudgetImportException(BudgetImportError.BAD_CURRENCY, line = row.line)
        }

        val amount = try {
            BigDecimal(value("amount"))
        } catch (_: NumberFormatException) {
            throw BudgetImportException(BudgetImportError.BAD_AMOUNT, line = row.line)
        }
        if (amount.signum() == 0) throw BudgetImportException(BudgetImportError.ZERO_AMOUNT, line = row.line)
        val amountMinor = try {
            amount.abs().movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
        } catch (_: ArithmeticException) {
            throw BudgetImportException(BudgetImportError.AMOUNT_TOO_LARGE, line = row.line)
        }

        val date = try {
            LocalDateTime.of(
                LocalDate.parse(value("date")),
                LocalTime.parse(value("time")),
            ).atZone(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            throw BudgetImportException(BudgetImportError.BAD_DATE, line = row.line)
        }

        // Колонка комиссии: число без знака тем же форматом, что и «Сумма».
        // Пустая колонка или её отсутствие — ноль; мусор и переполнение —
        // те же ошибки импорта суммы.
        val feeMinor = optionalValue(CsvFormat.FEE_COLUMN)
            ?.let { feeText ->
                try {
                    BigDecimal(feeText)
                } catch (_: NumberFormatException) {
                    throw BudgetImportException(BudgetImportError.BAD_AMOUNT, line = row.line)
                }
            }
            ?.let { fee ->
                try {
                    fee.abs().movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
                } catch (_: ArithmeticException) {
                    throw BudgetImportException(BudgetImportError.AMOUNT_TOO_LARGE, line = row.line)
                }
            }
            ?: 0L

        // «Вид долга»: только валидные wire долговых операций; мусор и «чужие»
        // wires не разбираются — строка останется обычной операцией.
        val debtKind = optionalValue(CsvFormat.DEBT_KIND_COLUMN)?.let { wire ->
            TxType.entries.firstOrNull { it.wire == wire }?.takeIf(TxType::isDebt)
        }

        // «Срок»: дата без разбора времени (срок возврата не привязан к часу);
        // не разобрался — поле пустое, ошибкой не оборачивается.
        val dueDate = optionalValue(CsvFormat.DUE_DATE_COLUMN)?.let { text ->
            try {
                LocalDate.parse(text).atStartOfDay(zone).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                null
            }
        }

        return BudgetTransaction(
            accountName = accountName,
            categoryName = categoryName,
            type = if (amount.signum() < 0) TxType.EXPENSE else TxType.INCOME,
            amountMinor = amountMinor,
            currencyCode = currencyCode,
            date = date,
            note = value("note"),
            categoryIconKey = optionalValue(CsvFormat.CATEGORY_ICON_COLUMN),
            categoryColorKey = optionalValue(CsvFormat.CATEGORY_COLOR_COLUMN),
            accountIconKey = optionalValue(CsvFormat.ACCOUNT_ICON_COLUMN),
            accountColorKey = optionalValue(CsvFormat.ACCOUNT_COLOR_COLUMN),
            balanceName = optionalValue(CsvFormat.BALANCE_NAME_COLUMN),
            balanceIconKey = optionalValue(CsvFormat.BALANCE_ICON_COLUMN),
            balanceColorKey = optionalValue(CsvFormat.BALANCE_COLOR_COLUMN),
            transferLinkId = optionalValue(CsvFormat.TRANSFER_LINK_COLUMN),
            feeMinor = feeMinor,
            counterpartyName = optionalValue(CsvFormat.COUNTERPARTY_COLUMN),
            counterpartyType = optionalValue(CsvFormat.COUNTERPARTY_TYPE_COLUMN),
            counterpartyNote = optionalValue(CsvFormat.COUNTERPARTY_NOTE_COLUMN),
            counterpartyArchived = when (optionalValue(CsvFormat.COUNTERPARTY_ARCHIVED_COLUMN)) {
                "1" -> true
                else -> null
            },
            debtKind = debtKind,
            dueDate = dueDate,
            countInStats = when (optionalValue(CsvFormat.COUNT_IN_STATS_COLUMN)) {
                "1" -> true
                "0" -> false
                else -> null
            },
        )
    }

    private companion object {
        val CURRENCY_REGEX = Regex("[A-Z]{3}")
        val REQUIRED_COLUMNS = mapOf(
            "date" to "Дата",
            "time" to "Время",
            "account" to "Название счета",
            "category" to "Категория",
            "amount" to "Сумма",
            "currency" to "Валюта",
            "note" to "Комментарий",
        )
        val OPTIONAL_COLUMNS = listOf(
            CsvFormat.CATEGORY_ICON_COLUMN,
            CsvFormat.CATEGORY_COLOR_COLUMN,
            CsvFormat.ACCOUNT_ICON_COLUMN,
            CsvFormat.ACCOUNT_COLOR_COLUMN,
            CsvFormat.BALANCE_NAME_COLUMN,
            CsvFormat.BALANCE_ICON_COLUMN,
            CsvFormat.BALANCE_COLOR_COLUMN,
            CsvFormat.TRANSFER_LINK_COLUMN,
            CsvFormat.FEE_COLUMN,
            CsvFormat.COUNTERPARTY_COLUMN,
            CsvFormat.COUNTERPARTY_TYPE_COLUMN,
            CsvFormat.COUNTERPARTY_NOTE_COLUMN,
            CsvFormat.COUNTERPARTY_ARCHIVED_COLUMN,
            CsvFormat.DEBT_KIND_COLUMN,
            CsvFormat.DUE_DATE_COLUMN,
            CsvFormat.COUNT_IN_STATS_COLUMN,
        )
    }
}

/** Причина ошибки импорта CSV «Бюджета»; текст показа резолвится в UI-слое. */
enum class BudgetImportError {
    EMPTY_FILE,
    MISSING_COLUMN,
    TOO_FEW_COLUMNS,
    NO_TRANSACTIONS,
    EMPTY_ACCOUNT,
    EMPTY_CATEGORY,
    BAD_CURRENCY,
    BAD_AMOUNT,
    ZERO_AMOUNT,
    AMOUNT_TOO_LARGE,
    BAD_DATE,
    UNCLOSED_QUOTE,
}

/**
 * Ошибка разбора файла импорта: [reason] — что именно не так,
 * [line] — номер строки CSV, если ошибка построчная,
 * [column] — имя ожидаемой колонки, если ошибка в заголовке.
 */
class BudgetImportException(
    val reason: BudgetImportError,
    val line: Int? = null,
    val column: String? = null,
) : Exception()

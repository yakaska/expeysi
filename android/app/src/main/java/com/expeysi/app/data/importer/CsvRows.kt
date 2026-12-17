package com.expeysi.app.data.importer

/**
 * Строка CSV: значения ячеек, номера полей, читавшихся в кавычках, и номер
 * строки файла — для сообщений об ошибках. Кавыченное поле живёт дословно:
 * ([cell] внешние пробелы в нём не срезает), обычное читается без внешних
 * пробелов, как и прежде.
 */
internal data class CsvRow(val values: List<String>, val line: Int, val quoted: Set<Int> = emptySet()) {

    /** Значение поля с учётом цитирования: кавыченное — дословно, обычное — обрезанное. */
    fun cell(index: Int): String = if (index in quoted) values[index] else values[index].trim()
}

/**
 * Разделитель опознаётся по заголовочной строке: где встречается чаще — тот и
 * разделитель. Запятые файлы пишут Excel; имена колонок не содержат ни запятых,
 * ни точек с запятой, поэтому подсчёт однозначен.
 */
internal fun detectCsvDelimiter(text: String): Char {
    val head = text.substringBefore('\n', "").ifEmpty { text }
    return if (head.count { it == ',' } > head.count { it == ';' }) ',' else ';'
}

/** Разбор CSV со стандартными кавычками: `""` — кавычка внутри поля. */
internal fun parseCsvRows(text: String, delimiter: Char): List<CsvRow> {
    val rows = mutableListOf<CsvRow>()
    var row = mutableListOf<String>()
    // Индексы полей этой строки, писавшихся в кавычках: значения таких полей
    // возвращаются дословно, включая внешние пробелы.
    var quotedFields = mutableSetOf<Int>()
    var field = StringBuilder()
    var fieldQuoted = false
    var line = 1
    var rowLine = 1
    var inQuotes = false
    var index = 0

    fun endField() {
        if (fieldQuoted) quotedFields.add(row.size)
        row.add(field.toString())
        field = StringBuilder()
        fieldQuoted = false
    }

    fun endRow() {
        endField()
        rows.add(CsvRow(row, rowLine, quotedFields))
        row = mutableListOf()
        quotedFields = mutableSetOf()
        rowLine = line + 1
    }

    while (index < text.length) {
        val char = text[index]
        when {
            inQuotes && char == '"' && text.getOrNull(index + 1) == '"' -> {
                field.append('"')
                index++
            }
            char == '"' -> {
                inQuotes = !inQuotes
                fieldQuoted = true
            }
            !inQuotes && char == delimiter -> endField()
            !inQuotes && (char == '\n' || char == '\r') -> {
                endRow()
                if (char == '\r' && text.getOrNull(index + 1) == '\n') index++
                line++
                rowLine = line
            }
            else -> field.append(char)
        }
        index++
    }
    if (inQuotes) throw BudgetImportException(BudgetImportError.UNCLOSED_QUOTE, line = rowLine)
    if (field.isNotEmpty() || row.isNotEmpty()) endRow()
    return rows
}

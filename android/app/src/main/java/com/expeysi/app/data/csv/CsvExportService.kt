package com.expeysi.app.data.csv

import com.expeysi.app.data.db.AccountDao
import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceDao
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CategoryDao
import com.expeysi.app.data.db.CategoryEntity
import com.expeysi.app.data.db.CounterpartyDao
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.DebtAdjustmentDao
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionDao
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import kotlinx.coroutines.flow.first
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.abs

/** Результат экспорта: [transactionCount] — число выгруженных строк операций. */
data class CsvExportResult(val transactionCount: Int)

/** Файл экспорта: содержимое CSV без BOM и число операций в нём. */
internal data class CsvExportFile(val text: String, val transactionCount: Int)

/**
 * Экспорт всех данных в CSV: операции всех активных счетов (выбранных типов)
 * плюс служебные строки начальных остатков и, когда выбраны долговые типы,
 * корректировок контрагентов. Файл возвращается через «Импорт из Бюджета»,
 * поэтому формат задаёт [CsvFormat], а разделитель распознаёт парсер импорта.
 * Необязательные параметры фильтруют выгрузку ([fromMillis], [toMillisExclusive],
 * [accountIds]) и настраивают файл ([delimiter], [bom]); значения по умолчанию
 * повторяют прежнее поведение — все операции, разделитель «;», файл с BOM.
 */
class CsvExportService @Inject constructor(
    private val accountDao: AccountDao,
    private val balanceDao: BalanceDao,
    private val categoryDao: CategoryDao,
    private val counterpartyDao: CounterpartyDao,
    private val debtAdjustmentDao: DebtAdjustmentDao,
    private val transactionDao: TransactionDao,
) {

    /** Полный экспорт в [output]; поток закрывается после записи. */
    suspend fun write(
        output: OutputStream,
        types: Set<TxType> = setOf(TxType.INCOME, TxType.EXPENSE),
        zone: ZoneId = ZoneId.systemDefault(),
        fromMillis: Long? = null,
        toMillisExclusive: Long? = null,
        accountIds: Set<String>? = null,
        delimiter: Char = ';',
        bom: Boolean = true,
    ): CsvExportResult {
        val file = buildCsv(
            accounts = accountDao.listActive(),
            balances = balanceDao.observeAll().first(),
            categories = categoryDao.observeAll().first(),
            transactions = transactionDao.observeAll().first(),
            counterparties = counterpartyDao.listActive(),
            debtAdjustments = debtAdjustmentDao.observeAll().first(),
            nowMillis = System.currentTimeMillis(),
            zone = zone,
            types = types,
            fromMillis = fromMillis,
            toMillisExclusive = toMillisExclusive,
            accountIds = accountIds,
            delimiter = delimiter,
        )
        // BOM: парсер его срезает, Excel без него путает кодировку.
        output.use {
            if (bom) it.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            it.write(file.text.toByteArray(Charsets.UTF_8))
        }
        return CsvExportResult(file.transactionCount)
    }
}

private val DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

/** Полный снимок данных собирается в файл; DAO и потоки остаются снаружи. */
internal fun buildCsv(
    accounts: List<AccountEntity>,
    balances: List<BalanceEntity>,
    categories: List<CategoryEntity>,
    transactions: List<TransactionEntity>,
    counterparties: List<CounterpartyEntity> = emptyList(),
    debtAdjustments: List<DebtAdjustmentEntity> = emptyList(),
    nowMillis: Long,
    zone: ZoneId,
    types: Set<TxType>,
    fromMillis: Long? = null,
    toMillisExclusive: Long? = null,
    accountIds: Set<String>? = null,
    delimiter: Char = ';',
): CsvExportFile {
    // null — фильтр счетов не задан, выгружаются все активные счета.
    val activeAccounts = accounts.filterNot { it.deleted }
    val selectedAccounts = if (accountIds == null) {
        activeAccounts
    } else {
        activeAccounts.filter { it.id in accountIds }
    }
    val balanceById = balances.associateBy { it.id }
    val accountById = selectedAccounts.associateBy { it.id }
    val categoryById = categories.associateBy { it.id }
    val includedTransactions = transactions
        .filterNot { it.deleted }
        .filter {
            it.accountId in accountById &&
                TxType.fromWire(it.type) in types &&
                (fromMillis == null || it.date >= fromMillis) &&
                (toMillisExclusive == null || it.date < toMillisExclusive)
        }

    // Долговые типы выбраны: выгружаются контрагенты и их корректировки.
    // Фильтры дат и счетов на корректировки не действуют — это состояние,
    // а не поток; контрагент без второй стороны файл не восстанавливает.
    val includeDebts = types.any { it.isDebt }
    val counterpartyById = if (includeDebts) counterparties.associateBy { it.id } else emptyMap()
    val adjustments = if (includeDebts) {
        debtAdjustments
            .filterNot { it.deleted }
            .mapNotNull { adjustment -> counterpartyById[adjustment.counterpartyId]?.let { adjustment to it } }
            .sortedWith(
                compareBy(
                    { row: Pair<DebtAdjustmentEntity, CounterpartyEntity> -> row.second.name },
                    { row: Pair<DebtAdjustmentEntity, CounterpartyEntity> -> row.first.date },
                ),
            )
    } else {
        emptyList()
    }

    // Заголовок CsvFormat не содержит разделителя в именах колонок, замена безопасна.
    val rows = mutableListOf(CsvFormat.EXTENDED_HEADER.replace(';', delimiter))
    // Служебные строки остатков идут до корректировок и операций, порядок — по имени.
    selectedAccounts
        .filter { it.openingBalanceMinor != 0L }
        .sortedBy { it.name }
        .forEach { account ->
            // Дата служебной строки — самая ранняя из выгруженных операций счёта,
            // чтобы строка не выглядела датой из будущего; у счёта без операций —
            // время экспорта.
            val date = includedTransactions
                .filter { it.accountId == account.id }
                .minOfOrNull { it.date }
                ?: nowMillis
            rows += serviceRow(account, balanceById[account.balanceId], date, zone, delimiter)
        }
    adjustments.forEach { (adjustment, counterparty) ->
        rows += adjustmentRow(adjustment, counterparty, zone, delimiter)
    }
    includedTransactions
        .sortedWith(compareBy({ it.date }, { it.id }))
        .forEach { tx ->
            val account = accountById.getValue(tx.accountId)
            val type = TxType.fromWire(tx.type)
            val counterparty = if (type.isDebt) counterpartyById[tx.counterpartyId] else null
            rows += transactionRow(tx, account, balanceById[account.balanceId], categoryById[tx.categoryId], counterparty, zone, delimiter)
        }
    return CsvExportFile(
        text = rows.joinToString("\r\n") + "\r\n",
        transactionCount = includedTransactions.size,
    )
}

/** Валюта счёта — валюта его баланса; в accounts.currencyCode живёт резервный дефолт. */
private fun currencyOf(account: AccountEntity, balance: BalanceEntity?): String = balance?.currencyCode ?: account.currencyCode

private fun serviceRow(
    account: AccountEntity,
    balance: BalanceEntity?,
    dateMillis: Long,
    zone: ZoneId,
    delimiter: Char,
): String = csvRow(
    delimiter,
    formatDate(dateMillis, zone),
    "00:00",
    account.name,
    CsvFormat.OPENING_ROW_CATEGORY,
    formatAmount(account.openingBalanceMinor),
    currencyOf(account, balance),
    "",
    // У служебной строки категории нет.
    "",
    "",
    account.iconKey,
    account.colorKey,
    balance?.name ?: "",
    balance?.iconKey ?: "",
    balance?.colorKey ?: "",
    // Связка перевода есть только у ног переводов, комиссия — только у списаний.
    "",
    "",
    // Долговые колонки: остатки счетов — состояние счетов, не контрагентов.
    "",
    "",
    "",
    "",
    "",
    "",
    "",
    "",
)

/**
 * Маркерная строка корректировки долга: «Название счета» — имя контрагента
 * (счетов корректировки не касаются), «Сумма» — знаковый вклад в остаток,
 * колонки контрагента и «В отчётов» дают полный round-trip атрибутов.
 */
private fun adjustmentRow(
    adjustment: DebtAdjustmentEntity,
    counterparty: CounterpartyEntity,
    zone: ZoneId,
    delimiter: Char,
): String = csvRow(
    delimiter,
    formatDate(adjustment.date, zone),
    "00:00",
    counterparty.name,
    CsvFormat.debtAdjustmentCategory(DebtAdjustmentKind.fromWire(adjustment.kind)),
    formatAmount(adjustment.amountMinor),
    adjustment.currencyCode,
    adjustment.note,
    // Оформления нет ни у категории, ни у счёта, ни у баланса.
    "",
    "",
    "",
    "",
    "",
    "",
    "",
    // Связка и комиссия не применимы.
    "",
    "",
    // Контрагент: та же запись, что в «Названии счета», плюс атрибуты.
    counterparty.name,
    counterparty.type,
    counterparty.note,
    if (counterparty.archived) "1" else "",
    // «Вид долга» и «Срок» описывают операции, маркер опознаётся категорией.
    "",
    "",
    if (adjustment.countInStats) "1" else "0",
    // Цель погашения — только у строк погашений, у маркера её нет.
    "",
)

private fun transactionRow(
    tx: TransactionEntity,
    account: AccountEntity,
    balance: BalanceEntity?,
    category: CategoryEntity?,
    counterparty: CounterpartyEntity?,
    zone: ZoneId,
    delimiter: Char,
): String {
    // Нога перевода несёт категорию «Перевод», долговая — «Долг»: файл «Бюджета»
    // пустую категорию не понимает. Связка и иконка перевода дают импорту
    // приложения восстановить настоящий перевод, долговые колонки — настоящий
    // долг; читателю файла колонки дают оформление даже там, где категории нет.
    val type = TxType.fromWire(tx.type)
    val isTransfer = type.isTransfer
    val isDebt = type.isDebt
    return csvRow(
        delimiter,
        formatDate(tx.date, zone),
        formatTime(tx.date, zone),
        account.name,
        when {
            isTransfer -> CsvFormat.TRANSFER_ROW_CATEGORY
            isDebt -> CsvFormat.DEBT_ROW_CATEGORY
            else -> category?.name ?: CsvFormat.FALLBACK_CATEGORY
        },
        formatAmount(signedMinor(tx)),
        currencyOf(account, balance),
        tx.note,
        if (isTransfer) IconCatalog.TRANSFER_KEY else category?.iconKey ?: "",
        if (isTransfer) CategoryPalette.DEFAULT_KEY else category?.colorKey ?: "",
        account.iconKey,
        account.colorKey,
        balance?.name ?: "",
        balance?.iconKey ?: "",
        balance?.colorKey ?: "",
        if (isTransfer) tx.linkedId else "",
        feeColumn(tx),
        // Контрагент и долговые поля только у долговых операций.
        if (isDebt) counterparty?.name ?: "" else "",
        if (isDebt) counterparty?.type ?: "" else "",
        if (isDebt) counterparty?.note ?: "" else "",
        if (isDebt && counterparty?.archived == true) "1" else "",
        if (isDebt) type.wire else "",
        if (isDebt && tx.dueDate != null) formatDate(tx.dueDate!!, zone) else "",
        // «В отчётов» — только у маркерных строк корректировок.
        "",
        // Цель погашения: id операции, которую это погашение уменьшает;
        // заполнена только у возвратов и у погашений со строки истории.
        if (isDebt) tx.debtTargetId ?: "" else "",
    )
}

/**
 * Доход пишется положительной суммой, расход — отрицательной, как в формате
 * «Бюджета». Ноги перевода идут в ту же знаковую логику: списание — минус,
 * зачисление — плюс, поэтому остатки счетов после реимпорта совпадают.
 * Долговые операции — по направлению денег: выданный долг и отправленное
 * погашение минусом, взятый долг и полученное погашение плюсом (величина
 * операции — вся: комиссия у долгов всегда нулевая и в сумму не запекается).
 * Комиссия выписана отдельной колонкой [CsvFormat.FEE_COLUMN] только у ноги
 * перевода-списания: в «Сумму» идёт чистое отправление.
 */
private fun signedMinor(tx: TransactionEntity): Long = when (TxType.fromWire(tx.type)) {
    TxType.INCOME, TxType.TRANSFER_IN, TxType.DEBT_BORROW, TxType.DEBT_REPAY_IN -> tx.amountMinor
    TxType.EXPENSE, TxType.TRANSFER_OUT -> -(tx.amountMinor - tx.feeMinor)
    TxType.DEBT_LEND, TxType.DEBT_REPAY_OUT -> -tx.amountMinor
}

/** Колонка комиссии: только у ноги списания с ненулевой комиссией, у прочих строк пустая. */
private fun feeColumn(tx: TransactionEntity): String = if (tx.feeMinor > 0L) {
    when (TxType.fromWire(tx.type)) {
        TxType.TRANSFER_OUT -> formatAmount(tx.feeMinor)
        else -> ""
    }
} else {
    ""
}

private fun csvRow(delimiter: Char, vararg fields: String): String = fields.joinToString(delimiter.toString()) { escape(it, delimiter) }

/** 123456 → "1234.56", -10010 → "-100.10": точка и два знака, без группировки. */
internal fun formatAmount(minor: Long): String {
    val sign = if (minor < 0) "-" else ""
    val absolute = abs(minor)
    return "$sign${absolute / 100}.${(absolute % 100).toString().padStart(2, '0')}"
}

/**
 * RFC 4180: поле с разделителем, кавычкой или переводом строки — в кавычках,
 * кавычки удваиваются. Пробелы по краям тоже берутся в кавычки: парсер читает
 * кавыченное поле дословно, так что внешние пробелы переживают round-trip.
 */
internal fun escape(field: String, delimiter: Char = ';'): String {
    // Без спецсимволов и без краевых пробелов поле пишется как есть.
    if (field.none { it == delimiter || it == '"' || it == '\n' || it == '\r' } && field == field.trim()) {
        return field
    }
    return "\"" + field.replace("\"", "\"\"") + "\""
}

private fun formatDate(millis: Long, zone: ZoneId): String = DATE_FORMAT.format(Instant.ofEpochMilli(millis).atZone(zone))

private fun formatTime(millis: Long, zone: ZoneId): String = TIME_FORMAT.format(Instant.ofEpochMilli(millis).atZone(zone))

package com.expeysi.app.data.importer

import android.util.Log
import androidx.room.withTransaction
import com.expeysi.app.data.SelectedBalanceStore
import com.expeysi.app.data.csv.CsvFormat
import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.AppDatabase
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CategoryEntity
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.data.sync.SyncEngine
import com.expeysi.app.domain.CounterpartyType
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.TxType
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.IconCatalog
import kotlinx.coroutines.flow.first
import java.io.InputStream
import java.util.UUID
import javax.inject.Inject

data class BudgetImportResult(
    val transactionCount: Int,
    val balanceId: String,
)

class BudgetImportService @Inject constructor(
    private val database: AppDatabase,
    private val parser: BudgetCsvParser,
    private val sheetCsvParser: SheetCsvParser,
    private val syncEngine: SyncEngine,
    private val selectedBalanceStore: SelectedBalanceStore,
) {
    /**
     * Разбирает файл без записи в базу: содержимое и счета файла нужны
     * экрану остатков внешней таблицы. Формат распознаётся по заголовку —
     * «ID» первой колонкой даёт внешнюю таблицу, остальное «Бюджет».
     */
    internal fun parse(input: InputStream): ImportPreview {
        val content = input.bufferedReader(Charsets.UTF_8).use { it.readText() }.removePrefix("\uFEFF")
        return when {
            SheetCsvParser.canParse(content) -> ImportPreview(sheetCsvParser.parseText(content), sheetFormat = true)
            else -> ImportPreview(parser.parseText(content), sheetFormat = false)
        }
    }

    /** Разобранный файл: строки и признак внешней таблицы (у неё нет остатков в файле). */
    internal data class ImportPreview(
        val items: List<BudgetTransaction>,
        val sheetFormat: Boolean,
    )

    /**
     * Записывает разобранный файл в базу общим потоком (балансы, счета,
     * категории, операции, контрагенты, корректировки долга), как и импорт
     * из потока. [openingOverrides] — остатки со экрана внешней таблицы
     * «сколько на счете сейчас»: счет начнется с разницы введенного и нетто
     * операций файла; значение перекрывает служебную строку остатка самого файла.
     */
    internal suspend fun importParsed(
        items: List<BudgetTransaction>,
        openingOverrides: Map<AccountKey, Long> = emptyMap(),
    ): BudgetImportResult {
        val imported = items
        val now = nowMillis()
        val (fileOpeningByKey, debtMarkerRows, operations) = splitOpeningRows(imported)
        // Остаток с экрана «сколько на счете сейчас» точнее строки файла:
        // введенное значение перекрывает служебную строку остатка.
        val openingByKey = fileOpeningByKey + openingOverrides
        // Маркерные строки корректировок зовут контрагентов, а не счета: они
        // никогда не создают балансов и счетов и не смешиваются с их нетто.
        val withoutDebtMarkers = imported.filterNot { CsvFormat.debtAdjustmentKind(it.categoryName) != null }
        // Импорт аддитивен: балансы и счета всегда создаются новыми, а текущие
        // не изменяются. Активные имена нужны лишь для нумерации копий балансов.
        val activeBalanceNames = database.balanceDao().observeAll().first()
            .filter { !it.deleted }
            .map { it.name }
            .toSet()
        val balanceByKey = resolveBalances(
            items = withoutDebtMarkers,
            takenNames = activeBalanceNames,
            nowMillis = now,
        )
        val accountByKey = resolveAccounts(
            items = withoutDebtMarkers,
            balanceByKey = balanceByKey,
            openingByKey = openingByKey,
            nowMillis = now,
        )
        val newCategories = mutableListOf<CategoryEntity>()
        val recoloredCategories = mutableMapOf<String, CategoryEntity>()
        val categoryByName = database.categoryDao().observeAll().first()
            .filter { !it.deleted }
            .associateBy {
                CategoryKey(normalizeBudgetCategoryName(it.name), TxType.fromWire(it.type))
            }.toMutableMap()

        // Строки со связкой перевода восстанавливаются парой ног transfer_out /
        // transfer_in; группа без валидной пары (одинокая нога, лишние ноги той
        // же связки, обе стороны на одном счёте) целиком остаётся обычными
        // операциями — строки файла не выбрасываются. Долговые операции, опознанные
        // по «Контрагенту» и «Виду долга», в grouping переводов не участвуют.
        val nonDebtOperations = operations.filterNot {
            it.debtKind != null && !it.counterpartyName.isNullOrBlank()
        }
        val (linkedRows, plainRows) = nonDebtOperations.partition { !it.transferLinkId.isNullOrEmpty() }
        val transferLegs = mutableListOf<TransactionEntity>()
        val degenerateRows = mutableListOf<BudgetTransaction>()
        linkedRows.groupBy { it.transferLinkId!!.trim() }.forEach { (_, group) ->
            val legs = transferLegsOf(group, accountByKey, now)
            if (legs.isEmpty()) degenerateRows += group else transferLegs += legs
        }
        val transactions = (plainRows + degenerateRows).map { item ->
            val categoryKey = CategoryKey(normalizeBudgetCategoryName(item.categoryName), item.type)
            val category = categoryByName.getOrPut(categoryKey) {
                CategoryEntity(
                    id = UUID.randomUUID().toString(),
                    name = item.categoryName,
                    iconKey = item.categoryIconKey ?: IconCatalog.DEFAULT_KEY,
                    colorKey = item.categoryColorKey ?: CategoryPalette.DEFAULT_KEY,
                    type = item.type.wire,
                    updatedAt = now,
                ).also(newCategories::add)
            }
            // Явные иконка и цвет в строке — признак файла экспорта Expeysi
            // и внешней таблицы: его round-trip обязан вернуть оформление
            // даже существующим категориям.
            restyledCategory(category, item, now)?.let { updated ->
                categoryByName[categoryKey] = updated
                recoloredCategories[updated.id] = updated
            }
            TransactionEntity(
                id = UUID.randomUUID().toString(),
                type = item.type.wire,
                // Вырожденная нога списания остаётся расходом и уносит комиссию
                // в сумме операции — остаток счёта сходится с арифметикой файла.
                amountMinor = item.amountMinor + if (item.type == TxType.EXPENSE) item.feeMinor else 0L,
                accountId = accountByKey.getValue(item.accountKey()).id,
                categoryId = category.id,
                date = item.date,
                note = item.note,
                updatedAt = now,
            )
        } + transferLegs

        // Контрагенты и корректировки долга: тоже аддитивный импорт, свежие id.
        val newCounterparties = resolveCounterparties(imported, now)
        val counterpartyIdByName = newCounterparties.mapValues { (_, counterparty) -> counterparty.id }
        val debtTransactions = debtTransactionsOf(operations, accountByKey, counterpartyIdByName, now)
        val debtAdjustments = debtAdjustmentsOf(debtMarkerRows, counterpartyIdByName, now)

        database.withTransaction {
            database.balanceDao().upsertAll(balanceByKey.values.toList())
            database.accountDao().upsertAll(accountByKey.values.toList())
            database.categoryDao().upsertAll(newCategories + recoloredCategories.values)
            database.counterpartyDao().upsertAll(newCounterparties.values.toList())
            database.debtAdjustmentDao().upsertAll(debtAdjustments)
            database.transactionDao().upsertAll(transactions + debtTransactions)
        }
        Log.d(TAG, "import committed transactions=${transactions.size}")

        syncEngine.uploadImportedData(
            balanceByKey.values.toList(),
            accountByKey.values.toList(),
            newCategories + recoloredCategories.values,
            transactions,
            counterparties = newCounterparties.values.toList(),
            debtAdjustments = debtAdjustments,
        )
        balanceByKey.values.firstOrNull()?.let { selectedBalanceStore.select(it.id) }
        // Файл из одних корректировок и контрагентов балансов не создаёт —
        // выбираемого баланса может не найтись, число операций его не требует.
        return BudgetImportResult(
            transactionCount = transactions.size + debtTransactions.size,
            balanceId = balanceByKey.values.firstOrNull()?.id ?: "",
        )
    }

    private fun nowMillis(): Long = System.currentTimeMillis()

    private data class CategoryKey(val name: String, val type: TxType)

    private companion object {
        const val TAG = "ExpeysiImport"
    }
}

/**
 * Перекрашивает существующую категорию явными иконкой и цветом из строки файла.
 * Непустые значения есть только у файлов экспорта Expeysi и внешней таблицы:
 * их импорт обязан вернуть оформление, в том числе сущностям, уже пришедшим
 * из синхронизации. Файлы внешнего «Бюджета» таких колонок не пишут —
 * оформление не трогается. null — менять нечего.
 */
internal fun restyledCategory(
    existing: CategoryEntity,
    item: BudgetTransaction,
    nowMillis: Long,
): CategoryEntity? {
    val icon = item.categoryIconKey
    val color = item.categoryColorKey
    val changed = (icon != null && existing.iconKey != icon) ||
        (color != null && existing.colorKey != color)
    if (!changed) return null
    return existing.copy(
        iconKey = icon ?: existing.iconKey,
        colorKey = color ?: existing.colorKey,
        updatedAt = nowMillis,
    )
}

internal fun normalizeBudgetCategoryName(name: String): String = name.trim().lowercase().replace('ё', 'е')

/** Ключ контрагента: группировка именами без внешних пробелов и без регистра. */
internal fun normalizeCounterpartyName(name: String): String = name.trim().lowercase()

/**
 * Имя контрагента строки файла: из колонки «Контрагент»; у маркерных строк
 * корректировок контрагент живёт в «Названии счета», поэтому колонка может
 * не быть заполнена. null — у строки нет контрагента.
 */
internal fun BudgetTransaction.counterpartyWireName(): String? {
    counterpartyName?.takeIf { it.isNotBlank() }?.let { return it.trim() }
    if (CsvFormat.debtAdjustmentKind(categoryName) != null) {
        return accountName.trim().takeIf { it.isNotEmpty() }
    }
    return null
}

/**
 * Восстанавливает перевод из строк файла одной связки: строка расхода — нога
 * списания счёта-источника, строка дохода — нога зачисления получателя; суммы
 * парсер уже хранит без знака. Идентификаторы ног и связка свежие: копия
 * импорта независима от пар в живых данных и от других загрузок того же файла,
 * а счёт-контрагент каждой ноги — второй счёт пары. [categoryId] пустой:
 * у ног перевода категории нет, категория «Перевод» из строки отбрасывается.
 * Пустой список — связка вырожденная, и ВСЕ её строки остаются обычными
 * операциями: не ровно один расход и один доход, либо обе стороны на одном
 * счёте. Строки группы целиком импортируются своими знаками — ни одна строка
 * файла не выбрасывается, остатки складываются по арифметике CSV.
 */
internal fun transferLegsOf(
    rows: List<BudgetTransaction>,
    accountByKey: Map<AccountKey, AccountEntity>,
    nowMillis: Long,
): List<TransactionEntity> {
    val outs = rows.filter { it.type == TxType.EXPENSE }
    val ins = rows.filter { it.type == TxType.INCOME }
    if (outs.size != 1 || ins.size != 1) return emptyList()
    val out = outs.single()
    val inRow = ins.single()
    val outAccount = accountByKey.getValue(out.accountKey())
    val inAccount = accountByKey.getValue(inRow.accountKey())
    if (outAccount.id == inAccount.id) return emptyList()
    val linkedId = UUID.randomUUID().toString()
    return listOf(
        TransactionEntity(
            id = UUID.randomUUID().toString(),
            type = TxType.TRANSFER_OUT.wire,
            // Файл хранит отправление и комиссию раздельно: ноге пишется их
            // сумма (всего списано) и комиссия отдельным полем — так же, как
            // хранит их локальная база.
            amountMinor = out.amountMinor + out.feeMinor,
            accountId = outAccount.id,
            categoryId = "",
            date = out.date,
            note = out.note,
            linkedId = linkedId,
            counterpartyAccountId = inAccount.id,
            feeMinor = out.feeMinor,
            updatedAt = nowMillis,
        ),
        TransactionEntity(
            id = UUID.randomUUID().toString(),
            type = TxType.TRANSFER_IN.wire,
            amountMinor = inRow.amountMinor,
            accountId = inAccount.id,
            categoryId = "",
            date = inRow.date,
            note = inRow.note,
            linkedId = linkedId,
            counterpartyAccountId = outAccount.id,
            updatedAt = nowMillis,
        ),
    )
}

/**
 * Реконструирует долговые операции из строк с «Контрагентом» и валидным
 * «Видом долга»: [BudgetTransaction.debtKind] задаёт тип, сумма хранится без
 * знака (направление денег уже в виде долга), комиссия у долгов всегда нулевая
 * и не читается, категории у долговых операций нет. Имена счетов и контрагентов
 * берутся из резолверов той же загрузки — копии независимы от живых данных.
 * Строки без пары (колонки нет, wire не разобрался, контрагент не назван) в
 * список не попадают — они остаются обычными операциями категории «Долг».
 */
internal fun debtTransactionsOf(
    rows: List<BudgetTransaction>,
    accountByKey: Map<AccountKey, AccountEntity>,
    counterpartyIdByName: Map<String, String>,
    nowMillis: Long,
): List<TransactionEntity> = rows
    .filter { it.debtKind != null && !it.counterpartyName.isNullOrBlank() }
    .map { item ->
        TransactionEntity(
            id = UUID.randomUUID().toString(),
            type = item.debtKind!!.wire,
            amountMinor = item.amountMinor,
            accountId = accountByKey.getValue(item.accountKey()).id,
            categoryId = "",
            date = item.date,
            note = item.note,
            counterpartyId = counterpartyIdByName.getValue(normalizeCounterpartyName(item.counterpartyName!!)),
            dueDate = item.dueDate,
            updatedAt = nowMillis,
        )
    }

/**
 * Корректировки долга из маркерных строк: «Начальный остаток долга» —
 * [DebtAdjustmentKind.OPENING_BALANCE], «Списание долга» — WRITE_OFF. Сумма
 * восстанавливается по знаку строки: плюс — контрагент был должен, минус —
 * сальдо ему уменьшалось, как хранит база. Списания «в отчётах» по умолчанию
 * считаются в отчётах, начальные остатки — нет; колонка «В отчётов»
 * («1»/«0») перекрывает умолчание. Контрагенты сущностей берутся из той же
 * загрузки; каждая загрузка даёт свежие id в том же стиле, что и операции.
 */
internal fun debtAdjustmentsOf(
    rows: List<BudgetTransaction>,
    counterpartyIdByName: Map<String, String>,
    nowMillis: Long,
): List<DebtAdjustmentEntity> = rows.mapNotNull { item ->
    val kind = CsvFormat.debtAdjustmentKind(item.categoryName) ?: return@mapNotNull null
    DebtAdjustmentEntity(
        id = UUID.randomUUID().toString(),
        counterpartyId = counterpartyIdByName.getValue(normalizeCounterpartyName(item.accountName)),
        kind = kind.wire,
        amountMinor = (if (item.type == TxType.INCOME) 1L else -1L) * item.amountMinor,
        currencyCode = item.currencyCode,
        date = item.date,
        note = item.note,
        countInStats = item.countInStats ?: (kind == DebtAdjustmentKind.WRITE_OFF),
        deleted = false,
        updatedAt = nowMillis,
    )
}

/**
 * Контрагенты файла создаются новыми всегда: импорт аддитивен и не
 * переиспользует живых контрагентов, как и счета с балансами. Группировка по
 * нормализованному имени; атрибуты — из первой строки группы, отсутствующий
 * или неопознанный wire типа остаётся физлицом [CounterpartyType.PERSON].
 * Контрагент без долговых строк всё равно создаётся: раз экспортирован —
 * нужен. Ключ карты — нормализованное имя, в сущности живёт имя как в файле.
 */
internal fun resolveCounterparties(
    items: List<BudgetTransaction>,
    nowMillis: Long,
): Map<String, CounterpartyEntity> {
    val result = linkedMapOf<String, CounterpartyEntity>()
    items.forEach { item ->
        val name = item.counterpartyWireName() ?: return@forEach
        val key = normalizeCounterpartyName(name)
        if (key in result) return@forEach
        val sample = items.first { normalizeCounterpartyName(it.counterpartyWireName() ?: "") == key }
        result[key] = CounterpartyEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            type = CounterpartyType.fromWire(sample.counterpartyType ?: "").wire,
            note = sample.counterpartyNote ?: "",
            archived = sample.counterpartyArchived == true,
            deleted = false,
            updatedAt = nowMillis,
        )
    }
    return result
}

/**
 * Делит разобранные строки на служебные начальные остатки, корректировки
 * долга и обычные операции. Служебная строка остатка — с зарезервированной
 * категорией [CsvFormat.OPENING_ROW_CATEGORY]: тип задаёт знак остатка
 * (доход — положительный), сумма хранится без знака. Остаток живёт на счете,
 * поэтому ключ — [AccountKey], а не пара имя+валюта. При нескольких строках
 * на один счет действует последняя. Маркерные строки корректировок
 * ([CsvFormat.debtAdjustmentKind] не null) зовут контрагентов, а не счета:
 * ни в остатки, ни в операции они не попадают.
 */
internal fun splitOpeningRows(
    items: List<BudgetTransaction>,
): Triple<Map<AccountKey, Long>, List<BudgetTransaction>, List<BudgetTransaction>> {
    val opening = mutableMapOf<AccountKey, Long>()
    val debtRows = mutableListOf<BudgetTransaction>()
    val operations = mutableListOf<BudgetTransaction>()
    items.forEach { item ->
        when {
            CsvFormat.isOpeningRowCategory(item.categoryName) -> {
                val sign = if (item.type == TxType.INCOME) 1L else -1L
                opening[item.accountKey()] = sign * item.amountMinor
            }
            CsvFormat.debtAdjustmentKind(item.categoryName) != null -> debtRows += item
            else -> operations += item
        }
    }
    return Triple(opening, debtRows, operations)
}

/**
 * Нетто операций файла по счетам: приходы минус расходы, служебные строки
 * начальных остатков и маркеры корректировок не считаются (они уходят в
 * opening и корректировки как есть). Для экрана остатков: введенный «сколько
 * на счете сейчас» превращается в первоначальный остаток импорта формулой
 * [openingFromCurrent].
 */
internal fun accountNets(items: List<BudgetTransaction>): Map<AccountKey, Long> {
    val nets = mutableMapOf<AccountKey, Long>()
    splitOpeningRows(items).third.forEach { item ->
        val key = item.accountKey()
        val sign = if (item.type == TxType.EXPENSE) -1L else 1L
        nets[key] = (nets[key] ?: 0L) + sign * item.amountMinor
    }
    return nets
}

/**
 * «Сколько на счете сейчас» → первоначальный остаток импорта: показывать
 * сумму введенную означает начать счет с разницы между ней и нетто
 * операций файла.
 */
internal fun openingFromCurrent(currentMinor: Long, netMinor: Long): Long = currentMinor - netMinor

/** Ключ баланса CSV-файла: без названия — автосозданный «Бюджет (валюта)». */
internal data class BalanceKey(val name: String?, val currency: String)

/** Ключ счета CSV-файла: в одном балансе имя счета уникально. */
internal data class AccountKey(val name: String, val currency: String, val balanceName: String?)

internal fun BudgetTransaction.balanceKey(): BalanceKey = BalanceKey(name = balanceName, currency = currencyCode)

internal fun BudgetTransaction.accountKey(): AccountKey = AccountKey(
    name = accountName,
    currency = currencyCode,
    balanceName = balanceName,
)

/** Префикс имени загруженной копии баланса; строка данных, как «Бюджет (валюта)». */
internal const val IMPORT_BALANCE_PREFIX = "импорт "

/**
 * Имя загруженной копии баланса: префикс [IMPORT_BALANCE_PREFIX] отделяет её
 * от текущих балансов пользователя. Если имя «импорт Base» ещё свободно, копия
 * называется без номера; когда занято — номер в скобках, тупо последовательно
 * за максимальным занятым: «импорт Dong», «импорт Dong (2)», «импорт Dong (3)»…
 * Если безномерная копия удалена, имя освобождается и снова берётся без номера.
 * Счёт идёт только по активным балансам: удалённые копии нумерацию не учитывают.
 * [takenNames] задаёт занятые имена — активные имена из БД плюс уже присвоенные
 * в этой же загрузке.
 */
internal fun importedBalanceName(baseName: String, takenNames: Set<String>): String {
    val prefixed = "$IMPORT_BALANCE_PREFIX$baseName"
    if (prefixed !in takenNames) return prefixed
    val nextNumber = takenNames.maxOf { existing ->
        if (existing == prefixed) {
            1
        } else {
            val number = existing.removePrefix("$prefixed (").removeSuffix(")").toIntOrNull()
            if (number != null && existing == "$prefixed ($number)") number else 0
        }
    } + 1
    return "$prefixed ($nextNumber)"
}

/**
 * Балансы файла всегда создаются новыми: импорт аддитивен и не переиспользует
 * существующие балансы — данные файла ложатся отдельной копией рядом с текущими,
 * неудачный импорт убирается целиком удалением нового баланса. Имя копии
 * получает префикс и нумерацию повторов — см. [importedBalanceName]. Баланс без
 * названия — автосозданный «Бюджет (валюта)», как у файлов внешнего «Бюджета».
 * Оформление берется из первой строки ключа.
 */
internal fun resolveBalances(
    items: List<BudgetTransaction>,
    takenNames: Set<String>,
    nowMillis: Long,
): Map<BalanceKey, BalanceEntity> {
    val result = linkedMapOf<BalanceKey, BalanceEntity>()
    val assignedNames = mutableSetOf<String>()
    items.forEach { item ->
        val key = item.balanceKey()
        if (key in result) return@forEach
        val sample = items.first { it.balanceKey() == key }
        val name = importedBalanceName(
            baseName = key.name ?: "Бюджет (${key.currency})",
            takenNames = takenNames + assignedNames,
        )
        assignedNames += name
        result[key] = BalanceEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            currencyCode = key.currency,
            iconKey = sample.balanceIconKey ?: "",
            colorKey = sample.balanceColorKey ?: "default",
            updatedAt = nowMillis,
        )
    }
    return result
}

/**
 * Счета файла всегда создаются новыми под свежими балансами: импорт аддитивен
 * и не переиспользует существующие счета. Валюта резервируется из колонки
 * файла, а не из БД. Один счёт на тройку (имя, валюта, баланс): одноимённые
 * счета разных балансов не сливаются. Начальный остаток берётся из служебной
 * строки «Начальный остаток» (последняя побеждает); введенный на экране
 * остатков импорта перекрывает строку файла. Оформление — из первой строки ключа.
 */
internal fun resolveAccounts(
    items: List<BudgetTransaction>,
    balanceByKey: Map<BalanceKey, BalanceEntity>,
    openingByKey: Map<AccountKey, Long>,
    nowMillis: Long,
): Map<AccountKey, AccountEntity> {
    val result = linkedMapOf<AccountKey, AccountEntity>()
    items.forEach { item ->
        val key = item.accountKey()
        if (key in result) return@forEach
        val sample = items.first { it.accountKey() == key }
        result[key] = AccountEntity(
            id = UUID.randomUUID().toString(),
            name = key.name,
            iconKey = sample.accountIconKey ?: "payments",
            colorKey = sample.accountColorKey ?: "green",
            openingBalanceMinor = openingByKey[key] ?: 0,
            currencyCode = key.currency,
            balanceId = balanceByKey.getValue(BalanceKey(key.balanceName, key.currency)).id,
            updatedAt = nowMillis,
        )
    }
    return result
}

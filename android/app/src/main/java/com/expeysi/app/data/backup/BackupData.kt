package com.expeysi.app.data.backup

import com.expeysi.app.data.db.AccountEntity
import com.expeysi.app.data.db.BalanceEntity
import com.expeysi.app.data.db.CategoryEntity
import com.expeysi.app.data.db.CounterpartyEntity
import com.expeysi.app.data.db.CurrencyEntity
import com.expeysi.app.data.db.DebtAdjustmentEntity
import com.expeysi.app.data.db.TransactionEntity
import com.expeysi.app.domain.CounterpartyType
import com.expeysi.app.domain.DebtAdjustmentKind
import com.expeysi.app.domain.TxType
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader

internal data class BackupData(
    val currencies: List<CurrencyEntity>,
    val balances: List<BalanceEntity>,
    val accounts: List<AccountEntity>,
    val categories: List<CategoryEntity>,
    val transactions: List<TransactionEntity>,
    val counterparties: List<CounterpartyEntity>,
    val debtAdjustments: List<DebtAdjustmentEntity>,
)

// Каждый столбец схемы 11 должен встретиться ровно один раз. Дубли ключей
// отсекает BackupReader, неизвестные поля останутся после разбора строки.
private fun JsonObject.takeField(key: String): JsonElement = requireNotNull(remove(key))

private fun JsonObject.text(key: String): String {
    val field = takeField(key)
    require(field.isJsonPrimitive && field.asJsonPrimitive.isString)
    return field.asString
}

private fun JsonElement.integer(): Long {
    require(isJsonPrimitive && asJsonPrimitive.isNumber)
    return asString.toLong()
}

private fun JsonObject.number(key: String) = takeField(key).integer()

private fun JsonObject.flag(key: String) = when (number(key)) {
    0L -> false
    1L -> true
    else -> throw IllegalArgumentException(key)
}

internal fun parseBackupData(files: Map<String, ByteArray>): BackupData {
    fun document(name: String) = JsonParser.parseString(files.getValue("$name.json").decodeToString())

    val manifest = document("manifest")
    require(manifest.isJsonObject && manifest.asJsonObject.number("databaseVersion") == 11L)

    fun <T> rows(name: String, parse: JsonObject.() -> T): List<T> {
        val result = mutableListOf<T>()
        JsonReader(files.getValue("$name.json").inputStream().reader(Charsets.UTF_8)).use { reader ->
            reader.beginArray()
            while (reader.hasNext()) {
                val row = JsonParser.parseReader(reader).asJsonObject
                result.add(row.parse())
                require(row.size() == 0)
            }
            reader.endArray()
        }
        return result
    }

    return BackupData(
        currencies = rows("currencies") {
            CurrencyEntity(text("code"), text("name"), text("symbol"))
        },
        balances = rows("balances") {
            BalanceEntity(
                text("id"), text("name"), text("currencyCode"), text("iconKey"), text("colorKey"),
                flag("deleted"), number("updatedAt"),
            )
        },
        accounts = rows("accounts") {
            AccountEntity(
                text("id"), text("name"), text("iconKey"), text("colorKey"), number("openingBalanceMinor"),
                text("currencyCode"), text("balanceId"), flag("deleted"), number("updatedAt"),
            )
        },
        categories = rows("categories") {
            CategoryEntity(
                text("id"), text("name"), text("iconKey"), text("type"), text("colorKey"),
                flag("deleted"), number("updatedAt"),
            )
        },
        transactions = rows("transactions") {
            TransactionEntity(
                id = text("id"),
                type = text("type"),
                amountMinor = number("amountMinor"),
                accountId = text("accountId"),
                categoryId = text("categoryId"),
                date = number("date"),
                note = text("note"),
                linkedId = text("linkedId"),
                counterpartyAccountId = text("counterpartyAccountId"),
                feeMinor = number("feeMinor"),
                counterpartyId = text("counterpartyId"),
                dueDate = takeField("dueDate").takeUnless { it.isJsonNull }?.integer(),
                deleted = flag("deleted"),
                updatedAt = number("updatedAt"),
                updatedBy = text("updatedBy"),
            )
        },
        counterparties = rows("counterparties") {
            CounterpartyEntity(
                text("id"), text("name"), text("type"), text("note"),
                flag("archived"), flag("deleted"), number("updatedAt"),
            )
        },
        debtAdjustments = rows("debt_adjustments") {
            DebtAdjustmentEntity(
                text("id"), text("counterpartyId"), text("kind"), number("amountMinor"), text("currencyCode"),
                number("date"), text("note"), flag("countInStats"), flag("deleted"), number("updatedAt"),
            )
        },
    ).also { it.validateLinks() }
}

private fun <T> List<T>.index(key: (T) -> String): Map<String, T> = associateBy(key).also {
    require(it.size == size && it.keys.none(String::isBlank))
}

private fun BackupData.validateLinks() {
    val currency = currencies.index { it.code }
    val balance = balances.index { it.id }
    val account = accounts.index { it.id }
    val category = categories.index { it.id }
    val party = counterparties.index { it.id }
    transactions.index { it.id }
    debtAdjustments.index { it.id }

    // Удаление мягкое, ссылки на удалённые записи остаются допустимыми.
    // Импорт таблиц допускает коды, которых нет в локальном справочнике.
    val externalCode = Regex("[A-Z]{3}")
    fun knownOrExternal(code: String) = code in currency || externalCode.matches(code)
    balances.forEach { require(knownOrExternal(it.currencyCode)) }
    // Валюту определяет баланс. При создании и синхронизации счёта старое поле
    // currencyCode может оставаться RUB даже у счёта в валютном балансе.
    accounts.forEach { require(it.balanceId in balance && knownOrExternal(it.currencyCode)) }
    categories.forEach { require(it.type == TxType.INCOME.wire || it.type == TxType.EXPENSE.wire) }
    counterparties.forEach { p -> require(CounterpartyType.entries.any { it.wire == p.type }) }
    debtAdjustments.forEach { adj ->
        require(knownOrExternal(adj.currencyCode) && adj.counterpartyId in party)
        require(DebtAdjustmentKind.entries.any { it.wire == adj.kind })
    }
    val transfers = mutableMapOf<String, TransactionEntity>()
    val completed = mutableSetOf<String>()
    transactions.forEach { tx ->
        val type = requireNotNull(TxType.entries.find { it.wire == tx.type })
        require(tx.accountId in account)
        require(if (type.isDebt) tx.counterpartyId in party else tx.counterpartyId.isEmpty())
        if (type.isTransfer || type.isDebt) {
            require(tx.categoryId.isEmpty())
        } else {
            require(category[tx.categoryId]?.type == tx.type)
        }
        if (type.isTransfer) {
            require(tx.linkedId.isNotBlank() && tx.counterpartyAccountId in account && tx.accountId != tx.counterpartyAccountId)
            require(tx.linkedId !in completed)
            val other = transfers.putIfAbsent(tx.linkedId, tx)
            if (other != null) {
                require(other.type != tx.type)
                require(other.accountId == tx.counterpartyAccountId && other.counterpartyAccountId == tx.accountId)
                completed.add(tx.linkedId)
            }
        } else {
            require(tx.linkedId.isEmpty() && tx.counterpartyAccountId.isEmpty())
        }
    }
}

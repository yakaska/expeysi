package com.expeysi.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun financialFixture(): Map<String, ByteArray> {
    fun account(id: String) = """{"id":"$id","name":"Wallet","iconKey":"","colorKey":"default",
        "openingBalanceMinor":-9223372036854775808,"currencyCode":"RUB","balanceId":"b","deleted":0,"updatedAt":1}"""

    fun tx(id: String, type: String, account: String, other: String = "", category: String = "", party: String = "") =
        """{"id":"$id","type":"$type","amountMinor":9223372036854775807,"accountId":"$account",
        "categoryId":"$category","date":1,"note":"","linkedId":"${if (other.isEmpty()) "" else "link"}",
        "counterpartyAccountId":"$other","feeMinor":0,"counterpartyId":"$party","dueDate":null,
        "deleted":0,"updatedAt":1,"updatedBy":""}"""

    val transactions = listOf(
        tx("t1", "transfer_out", "a", "a2"),
        tx("t2", "transfer_in", "a2", "a"),
        tx("t3", "expense", "a", category = "c"),
        tx("t4", "debt_lend", "a", party = "p"),
    )
    return mapOf(
        "manifest.json" to """{"databaseVersion":11}""",
        "currencies.json" to """[{"code":"RUB","name":"Ruble","symbol":"R"}]""",
        "balances.json" to """[{"id":"b","name":"Base","currencyCode":"RUB",
            "iconKey":"","colorKey":"default","deleted":0,"updatedAt":1}]""",
        "accounts.json" to """[${account("a")},${account("a2")}]""",
        "categories.json" to """[{"id":"c","name":"Food","iconKey":"","type":"expense",
            "colorKey":"default","deleted":1,"updatedAt":1}]""",
        "transactions.json" to transactions.joinToString(",", "[", "]"),
        "counterparties.json" to """[{"id":"p","name":"Ann","type":"person",
            "note":"","archived":0,"deleted":0,"updatedAt":1}]""",
        "debt_adjustments.json" to """[{"id":"d","counterpartyId":"p","kind":"opening_balance",
            "amountMinor":-5,"currencyCode":"RUB","date":1,"note":"","countInStats":0,"deleted":0,"updatedAt":1}]""",
    ).mapValues { it.value.encodeToByteArray() }
}

class BackupDataTest {
    @Test
    fun remapsAllLinksAndPreservesIntegersAndDeletedRows() {
        val data = parseBackupData(financialFixture()).remap(emptySet(), 123)
        val (outgoing, incoming, expense, loan) = data.transactions
        assertEquals(Long.MIN_VALUE, data.accounts.first().openingBalanceMinor)
        assertEquals(Long.MAX_VALUE, loan.amountMinor)
        assertEquals(data.balances.single().id, data.accounts.first().balanceId)
        assertNotEquals("link", outgoing.linkedId)
        assertEquals(outgoing.linkedId, incoming.linkedId)
        assertEquals(outgoing.accountId, incoming.counterpartyAccountId)
        assertEquals(incoming.accountId, outgoing.counterpartyAccountId)
        assertEquals(data.categories.single().id, expense.categoryId)
        assertTrue(data.categories.single().deleted)
        assertEquals(data.counterparties.single().id, loan.counterpartyId)
        assertEquals(loan.counterpartyId, data.debtAdjustments.single().counterpartyId)
    }

    @Test
    fun rejectsMalformedFieldsDuplicatesAndDanglingLinks() {
        fun invalid(name: String, from: String, to: String) {
            val files = financialFixture().toMutableMap()
            val key = "$name.json"
            files[key] = files.getValue(key).decodeToString().replace(from, to).encodeToByteArray()
            assertThrows(IllegalArgumentException::class.java) { parseBackupData(files) }
        }
        invalid("manifest", "11", "12")
        invalid("accounts", "\"a2\"", "\"a\"")
        invalid("transactions", "9223372036854775807", "9223372036854775808")
        invalid("transactions", "9223372036854775807", "\"10\"")
        invalid("transactions", "9223372036854775807", "1.1")
        invalid("transactions", "\"p\"", "\"unknown\"")
        invalid("transactions", "\"c\"", "\"unknown\"")
        invalid("categories", "\"deleted\":1", "\"deleted\":2")
        invalid("balances", "\"id\":", "\"extra\":1,\"id\":")
        invalid("categories", "\"iconKey\":\"\",", "")
    }
}

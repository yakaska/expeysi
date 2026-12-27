package com.expeysi.core.backup

import kotlinx.serialization.Serializable

@Serializable
data class BackupManifest(
    val formatVersion: Int,
    val backupId: String,
    val createdAt: Long,
    val appVersion: String,
    val moneyScale: Int,
    val ledgers: List<LedgerSummary>,
) {
    fun fingerprint(): String {
        val bytes = kotlinx.serialization.json.Json.encodeToString(this).encodeToByteArray()
        return java.security.MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
    }
}

@Serializable
data class LedgerSummary(
    val sourceLedgerId: String,
    val archived: Boolean,
    val schemaVersion: Int,
    val entries: List<BackupEntry>,
)

@Serializable
data class BackupEntry(
    val path: String,
    val count: Int,
    val bytes: Long,
    val sha256: String,
)

data class BackupLedger(
    val ledger: Book,
    val accounts: Sequence<Account> = emptySequence(),
    val categories: Sequence<Category> = emptySequence(),
    val counterparties: Sequence<Party> = emptySequence(),
    val debts: Sequence<Debt> = emptySequence(),
    val events: Sequence<Event> = emptySequence(),
)

@Serializable
data class Revision(
    val id: String,
    val createdAt: Long,
    val createdBy: String,
    val updatedAt: Long,
    val updatedBy: String,
)

sealed interface BackupRecord {
    val revision: Revision
}

@Serializable
data class Book(
    override val revision: Revision,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
) : BackupRecord

@Serializable
data class Account(
    override val revision: Revision,
    val name: String,
    val currency: String,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
) : BackupRecord

@Serializable
data class Category(
    override val revision: Revision,
    val name: String,
    val direction: String,
    val role: String,
    val iconKey: String,
    val colorKey: String,
    val archived: Boolean,
) : BackupRecord

@Serializable
data class Party(
    override val revision: Revision,
    val name: String,
    val type: String,
    val note: String,
    val archived: Boolean,
) : BackupRecord

@Serializable
data class Debt(
    override val revision: Revision,
    val partyId: String,
    val currency: String,
    val side: String,
    val title: String,
    val dueDay: Long?,
    val note: String,
) : BackupRecord

@Serializable
data class Event(
    override val revision: Revision,
    val type: String,
    val date: Long,
    val note: String,
    val cash: List<Movement>,
    val allocations: List<Allocation>,
    val claims: List<Movement>,
) : BackupRecord

@Serializable
data class Movement(
    val id: String,
    val targetId: String,
    val amount: Long,
    val currency: String,
)

@Serializable
data class Allocation(
    val id: String,
    val categoryId: String,
    val amount: Long,
    val currency: String,
    val direction: String,
    val role: String,
)

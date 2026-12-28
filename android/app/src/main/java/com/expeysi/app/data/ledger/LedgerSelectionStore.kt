package com.expeysi.app.data.ledger

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class HomeVisibility(
    val balance: Boolean = true,
    val debts: Boolean = true,
    val summary: Boolean = true,
    val transactions: Boolean = true,
) {
    val anyVisible: Boolean get() = balance || debts || summary || transactions
}

/** Состояние раскрытия информационных карточек главного экрана. */
data class HomeExpanded(
    val balance: Boolean = false,
    val debts: Boolean = false,
    val summary: Boolean = false,
)

/**
 * Локальный выбор новой семьи и активной книги. Ключи привязаны к UID, поэтому
 * смена аккаунта не переносит чужой выбор; старый family_id из 0.2.0 не читается.
 */
@Singleton
class LedgerSelectionStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("ledger-selection", Context.MODE_PRIVATE)

    fun familyId(uid: String): String? = prefs.getString("family.$uid", null)

    fun invite(uid: String): String? = prefs.getString("invite.$uid", null)

    fun isVerified(uid: String, familyId: String): Boolean = prefs.getString("verified.$uid", null) == familyId

    fun saveFamily(uid: String, familyId: String, invite: String, verified: Boolean) {
        val edit = prefs.edit()
            .putString("family.$uid", familyId)
            .putString("invite.$uid", invite)
        if (verified) edit.putString("verified.$uid", familyId) else edit.remove("verified.$uid")
        edit.apply()
    }

    fun clearFamily(uid: String) {
        val familyId = familyId(uid)
        val edit = prefs.edit()
            .remove("family.$uid")
            .remove("invite.$uid")
            .remove("verified.$uid")
        if (familyId != null) edit.remove("active.$uid.$familyId")
        edit.apply()
    }

    fun currency(uid: String, family: String, book: UUID) = prefs.getString("currency.$uid.$family.$book", null)

    fun saveCurrency(uid: String, family: String, book: UUID, code: String) {
        prefs.edit().putString("currency.$uid.$family.$book", code).apply()
    }

    fun homeVisibility(uid: String, family: String, book: UUID): HomeVisibility {
        val hidden = prefs.getStringSet("home.$uid.$family.$book", null).orEmpty()
        return HomeVisibility(
            balance = "balance" !in hidden,
            debts = "debts" !in hidden,
            summary = "summary" !in hidden,
            transactions = "transactions" !in hidden,
        )
    }

    fun saveHomeVisibility(uid: String, family: String, book: UUID, visibility: HomeVisibility) {
        val hidden = buildSet {
            if (!visibility.balance) add("balance")
            if (!visibility.debts) add("debts")
            if (!visibility.summary) add("summary")
            if (!visibility.transactions) add("transactions")
        }
        val key = "home.$uid.$family.$book"
        val edit = prefs.edit()
        if (hidden.isEmpty()) edit.remove(key) else edit.putStringSet(key, hidden)
        edit.apply()
    }

    fun homeExpanded(uid: String, family: String, book: UUID): HomeExpanded {
        val expanded = prefs.getStringSet("home-expanded.$uid.$family.$book", null).orEmpty()
        return HomeExpanded(
            balance = "balance" in expanded,
            debts = "debts" in expanded,
            summary = "summary" in expanded,
        )
    }

    fun saveHomeExpanded(uid: String, family: String, book: UUID, expanded: HomeExpanded) {
        val open = buildSet {
            if (expanded.balance) add("balance")
            if (expanded.debts) add("debts")
            if (expanded.summary) add("summary")
        }
        val key = "home-expanded.$uid.$family.$book"
        val edit = prefs.edit()
        if (open.isEmpty()) edit.remove(key) else edit.putStringSet(key, open)
        edit.apply()
    }

    fun activeBook(uid: String, familyId: String): UUID? = prefs.getString("active.$uid.$familyId", null)
        ?.let { runCatching { UUID.fromString(it) }.getOrNull() }

    fun saveActiveBook(uid: String, familyId: String, id: UUID?) {
        val edit = prefs.edit()
        if (id == null) edit.remove("active.$uid.$familyId") else edit.putString("active.$uid.$familyId", id.toString())
        edit.apply()
    }
}

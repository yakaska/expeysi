package com.expeysi.app.data

import android.content.SharedPreferences
import androidx.core.content.edit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Последние контрагент и счёт, выбранные при создании долга.
 * Хранятся локально и раздельно для пользователя, семьи и книги.
 */
@Singleton
class DebtFormSelectionStore @Inject constructor(
    private val prefs: SharedPreferences,
) {
    fun partyId(userId: String, familyId: String, bookId: String): String? = prefs.getString(
        partyKey(userId, familyId, bookId),
        null,
    )

    fun accountId(userId: String, familyId: String, bookId: String): String? = prefs.getString(
        accountKey(userId, familyId, bookId),
        null,
    )

    /** Запоминает фактические контрагента и счёт; null для счёта очищает прежний выбор. */
    fun select(userId: String, familyId: String, bookId: String, partyId: String, accountId: String?) {
        prefs.edit {
            putString(partyKey(userId, familyId, bookId), partyId)
            if (accountId == null) {
                remove(accountKey(userId, familyId, bookId))
            } else {
                putString(accountKey(userId, familyId, bookId), accountId)
            }
        }
    }

    private fun partyKey(userId: String, familyId: String, bookId: String) = "last_debt_party:$userId:$familyId:$bookId"

    private fun accountKey(userId: String, familyId: String, bookId: String) = "last_debt_account:$userId:$familyId:$bookId"
}

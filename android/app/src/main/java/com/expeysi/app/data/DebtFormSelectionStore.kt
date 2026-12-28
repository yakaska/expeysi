package com.expeysi.app.data

import android.content.SharedPreferences
import androidx.core.content.edit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Последний выбор в формах операций и долгов.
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

    fun selection(userId: String, familyId: String, bookId: String, field: String): String? =
        prefs.getString("operation:$field:$userId:$familyId:$bookId", null)

    fun rememberSelection(userId: String, familyId: String, bookId: String, field: String, id: String) {
        prefs.edit {
            val key = if (field == "account") accountKey(userId, familyId, bookId) else "operation:$field:$userId:$familyId:$bookId"
            putString(key, id)
        }
    }

    fun select(userId: String, familyId: String, bookId: String, partyId: String, accountId: String?) {
        prefs.edit {
            putString(partyKey(userId, familyId, bookId), partyId)
            if (accountId != null) {
                putString(accountKey(userId, familyId, bookId), accountId)
            }
        }
    }

    private fun partyKey(userId: String, familyId: String, bookId: String) = "last_debt_party:$userId:$familyId:$bookId"

    private fun accountKey(userId: String, familyId: String, bookId: String) = "last_debt_account:$userId:$familyId:$bookId"
}

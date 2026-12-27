package com.expeysi.app.data.ledger

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import javax.inject.Inject

/** Результат проверки сохранённой семьи при восстановлении сессии. */
sealed interface FamilyRestore {
    data class Ready(val invite: LedgerInvite) : FamilyRestore
    data object Missing : FamilyRestore
    data object Incompatible : FamilyRestore
    data object AccessDenied : FamilyRestore
    data object Offline : FamilyRestore
}

interface LedgerFamilyGateway {
    suspend fun createFamily(userId: String): LedgerInvite
    suspend fun joinFamily(userId: String, invite: LedgerInvite)
    suspend fun restoreFamily(userId: String, familyId: String): FamilyRestore
    suspend fun leaveFamily(userId: String, familyId: String)
}

/**
 * Современная семья версии 2: создание семьи и первого участника одним batch,
 * вступление через секрет приглашения, без чтения содержимого посторонними.
 */
class FirestoreLedgerFamilyGateway @Inject constructor(
    private val firestore: FirebaseFirestore,
) : LedgerFamilyGateway {
    private fun familyRef(familyId: String) = firestore.collection("families").document(familyId)

    private fun memberRef(familyId: String, userId: String) = familyRef(familyId).collection("members").document(userId)

    override suspend fun createFamily(userId: String): LedgerInvite {
        if (userId.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
        val family = familyRef(firestore.collection("families").document().id)
        val secret = LedgerInviteCode.newSecret()
        try {
            firestore.runBatch { batch ->
                batch.set(
                    family,
                    mapOf(
                        "schemaVersion" to 2L,
                        "name" to "Family",
                        "creator" to userId,
                        "invite" to secret,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                batch.set(
                    memberRef(family.id, userId),
                    mapOf(
                        "invite" to secret,
                        "joinedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            throw LedgerFailureException(e.failure(), e)
        } catch (e: IOException) {
            throw LedgerFailureException(LedgerFailure.NO_CONNECTION, e)
        } catch (e: Exception) {
            throw LedgerFailureException(LedgerFailure.UNKNOWN, e)
        }
        return LedgerInvite(family.id, secret)
    }

    override suspend fun joinFamily(userId: String, invite: LedgerInvite) {
        if (userId.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
        val familyRef = familyRef(invite.familyId)
        val memberRef = memberRef(invite.familyId, userId)

        // Для modern-семьи не-член получает PERMISSION_DENIED; это ожидаемо.
        // Успешное чтение до вступления означает либо legacy-семью, либо уже членство.
        try {
            val snapshot = familyRef.get(Source.SERVER).await()
            if (!snapshot.exists()) throw LedgerFailureException(LedgerFailure.INVALID_INVITE)
            if (snapshot.getLong("schemaVersion") != 2L) {
                throw LedgerFailureException(LedgerFailure.INCOMPATIBLE_FAMILY)
            }
            if (snapshot.getString("invite") != invite.secret) {
                throw LedgerFailureException(LedgerFailure.INVALID_INVITE)
            }
            return
        } catch (e: LedgerFailureException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> Unit
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                FirebaseFirestoreException.Code.ABORTED,
                FirebaseFirestoreException.Code.INTERNAL,
                -> throw LedgerFailureException(LedgerFailure.NO_CONNECTION, e)
                else -> throw LedgerFailureException(LedgerFailure.UNKNOWN, e)
            }
        } catch (e: IOException) {
            throw LedgerFailureException(LedgerFailure.NO_CONNECTION, e)
        }

        try {
            memberRef.set(
                mapOf(
                    "invite" to invite.secret,
                    "joinedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            throw when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                    LedgerFailureException(LedgerFailure.INVALID_INVITE, e)
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                FirebaseFirestoreException.Code.ABORTED,
                FirebaseFirestoreException.Code.INTERNAL,
                -> LedgerFailureException(LedgerFailure.NO_CONNECTION, e)
                else -> LedgerFailureException(LedgerFailure.UNKNOWN, e)
            }
        } catch (e: IOException) {
            throw LedgerFailureException(LedgerFailure.NO_CONNECTION, e)
        }

        // После вступления документ семьи доступен участнику: ещё раз убеждаемся,
        // что это совместимая схема и тот самый секрет, и убираем членство при сбое.
        try {
            val snapshot = familyRef.get(Source.SERVER).await()
            val modern = snapshot.exists() && snapshot.getLong("schemaVersion") == 2L
            val secretMatches = snapshot.getString("invite") == invite.secret
            if (!modern || !secretMatches) {
                runCatching { memberRef.delete().await() }
                throw LedgerFailureException(LedgerFailure.INCOMPATIBLE_FAMILY)
            }
        } catch (e: LedgerFailureException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.failure() == LedgerFailure.NO_CONNECTION) throw LedgerFailureException(LedgerFailure.NO_CONNECTION, e)
            // Членство уже записано; проверка схемы не должна оставлять пользователя ни с чем.
            throw LedgerFailureException(LedgerFailure.UNKNOWN, e)
        } catch (e: IOException) {
            throw LedgerFailureException(LedgerFailure.NO_CONNECTION, e)
        }
    }

    override suspend fun restoreFamily(userId: String, familyId: String): FamilyRestore {
        if (userId.isBlank() || familyId.isBlank()) return FamilyRestore.Missing
        return try {
            val snapshot: DocumentSnapshot = familyRef(familyId).get(Source.SERVER).await()
            when {
                !snapshot.exists() -> FamilyRestore.Missing
                snapshot.getLong("schemaVersion") != 2L -> FamilyRestore.Incompatible
                else -> {
                    val secret = snapshot.getString("invite")
                    if (secret.isNullOrBlank()) {
                        FamilyRestore.Incompatible
                    } else {
                        FamilyRestore.Ready(LedgerInvite(familyId, secret))
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            when (e.code) {
                FirebaseFirestoreException.Code.PERMISSION_DENIED -> FamilyRestore.AccessDenied
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                FirebaseFirestoreException.Code.ABORTED,
                FirebaseFirestoreException.Code.INTERNAL,
                -> FamilyRestore.Offline
                else -> FamilyRestore.AccessDenied
            }
        } catch (_: IOException) {
            FamilyRestore.Offline
        }
    }

    override suspend fun leaveFamily(userId: String, familyId: String) {
        if (userId.isBlank() || familyId.isBlank()) return
        try {
            // Ошибка сети или уже снятое членство не должны отменять локальный выход.
            withTimeoutOrNull(LEAVE_TIMEOUT_MILLIS) {
                memberRef(familyId, userId).delete().await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Локальный выход уже выполнен менеджером; мутация SDK может дойти позже.
        }
    }

    private fun FirebaseFirestoreException.failure(): LedgerFailure = when (code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> LedgerFailure.ACCESS_DENIED
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        FirebaseFirestoreException.Code.ABORTED,
        FirebaseFirestoreException.Code.INTERNAL,
        -> LedgerFailure.NO_CONNECTION
        else -> LedgerFailure.UNKNOWN
    }

    private companion object {
        const val LEAVE_TIMEOUT_MILLIS = 10_000L
    }
}

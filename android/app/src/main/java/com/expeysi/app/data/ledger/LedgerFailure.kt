package com.expeysi.app.data.ledger

/** Причина отказа команды этапа 5; текст для пользователя выбирает ViewModel. */
enum class LedgerFailure {
    NO_CONNECTION,
    INVALID_INVITE,
    INCOMPATIBLE_FAMILY,
    ACCESS_DENIED,
    NOT_SIGNED_IN,
    NOT_ALLOWED,
    UNKNOWN,
}

class LedgerFailureException(
    val failure: LedgerFailure,
    cause: Throwable? = null,
) : Exception(cause)

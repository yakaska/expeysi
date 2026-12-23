package com.expeysi.app.data

import kotlinx.coroutines.flow.StateFlow

/** Источник текущего пользователя для сессии книг; не зависит от старой семьи 0.2.0. */
interface AccountSession {
    val currentUserId: StateFlow<String?>

    fun signOut()
}

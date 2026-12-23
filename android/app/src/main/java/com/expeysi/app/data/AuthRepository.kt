package com.expeysi.app.data

import android.content.Context
import com.expeysi.app.R
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepository @Inject constructor(
    private val auth: FirebaseAuth,
    @ApplicationContext private val context: Context,
) : AccountSession {
    private val _currentUserId = MutableStateFlow(auth.currentUser?.uid)
    override val currentUserId: StateFlow<String?> = _currentUserId.asStateFlow()

    private val _isSignedIn = MutableStateFlow(auth.currentUser != null)
    val isSignedIn: StateFlow<Boolean> = _isSignedIn.asStateFlow()

    init {
        // Восстановление сессии асинхронно: currentUser при создании репозитория
        // ещё может быть null, а слушатель выставляет фактическое состояние, как
        // только Firebase определит сессию или её потерю.
        auth.addAuthStateListener { firebaseAuth ->
            _isSignedIn.value = firebaseAuth.currentUser != null
            _currentUserId.value = firebaseAuth.currentUser?.uid
        }
    }

    val userId: String?
        get() = auth.currentUser?.uid

    val displayName: String
        get() = auth.currentUser?.displayName ?: auth.currentUser?.email ?: "Пользователь"

    suspend fun signInWithGoogle(idToken: String) {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        _isSignedIn.value = true
        _currentUserId.value = auth.currentUser?.uid
    }

    /** Выход из приложения и из Google-аккаунта, чтобы при следующем входе выбрать другой. */
    override fun signOut() {
        auth.signOut()
        _isSignedIn.value = false
        _currentUserId.value = null
        runCatching {
            val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(context.getString(R.string.default_web_client_id))
                .requestEmail()
                .build()
            GoogleSignIn.getClient(context, options).signOut()
        }
    }
}

package com.expeysi.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.ui.ledger.LedgerRoot
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.ThemeViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    // Ссылка приглашения только предзаполняет поле; вступление всегда по кнопке.
    private var pendingInvite by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingInvite = inviteLink(intent)
        setContent {
            val themeViewModel: ThemeViewModel = hiltViewModel()
            val fontChoice by themeViewModel.font.collectAsStateWithLifecycle()
            ExpeysiTheme(fontChoice = fontChoice) {
                LedgerRoot(initialInvite = pendingInvite)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingInvite = inviteLink(intent)
    }

    private fun inviteLink(intent: Intent?): String? {
        val data = intent?.data ?: return null
        if (data.scheme != "expeysi" || data.host != "join") return null
        return data.toString()
    }
}

package com.expeysi.app.ui.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expeysi.app.R

private const val RELEASE_URL = "https://github.com/yakaska/expeysi/releases/latest"

@Composable
fun CheckingScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.ledger_checking),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun UpdateRequiredScreen() {
    val uriHandler = LocalUriHandler.current
    GateMessage(
        icon = Icons.Outlined.SystemUpdate,
        title = stringResource(R.string.update_title),
        body = stringResource(R.string.update_body),
        primary = stringResource(R.string.update_open_release) to { uriHandler.openUri(RELEASE_URL) },
    )
}

@Composable
fun ConnectionRequiredScreen(
    onRetry: () -> Unit,
    onSignOut: () -> Unit,
    busy: Boolean,
) {
    GateMessage(
        icon = Icons.Outlined.CloudOff,
        title = stringResource(R.string.ledger_first_connection_title),
        body = stringResource(R.string.ledger_first_connection_body),
        primary = stringResource(R.string.common_retry) to onRetry,
        primaryEnabled = !busy,
        tertiary = stringResource(R.string.auth_sign_out_action) to onSignOut,
        tertiaryEnabled = !busy,
    )
}

@Composable
fun AccessDeniedScreen(
    onRetry: () -> Unit,
    onChooseAnotherFamily: () -> Unit,
    onSignOut: () -> Unit,
    busy: Boolean,
) {
    GateMessage(
        icon = Icons.Outlined.Lock,
        title = stringResource(R.string.ledger_access_denied_title),
        body = stringResource(R.string.ledger_access_denied_body),
        primary = stringResource(R.string.common_retry) to onRetry,
        primaryEnabled = !busy,
        secondary = stringResource(R.string.ledger_choose_another_family) to onChooseAnotherFamily,
        secondaryEnabled = !busy,
        tertiary = stringResource(R.string.auth_sign_out_action) to onSignOut,
        tertiaryEnabled = !busy,
    )
}

@Composable
fun LedgerUnavailableScreen(
    title: String,
    body: String,
    onBack: () -> Unit,
) {
    GateMessage(
        icon = Icons.Outlined.AutoStories,
        title = title,
        body = body,
        primary = stringResource(R.string.books_back_action) to onBack,
    )
}

@Composable
private fun GateMessage(
    icon: ImageVector,
    title: String,
    body: String,
    primary: Pair<String, () -> Unit>,
    primaryEnabled: Boolean = true,
    secondary: Pair<String, () -> Unit>? = null,
    secondaryEnabled: Boolean = true,
    tertiary: Pair<String, () -> Unit>? = null,
    tertiaryEnabled: Boolean = true,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )
            Button(
                onClick = primary.second,
                enabled = primaryEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp)
                    .height(52.dp),
            ) {
                Text(primary.first)
            }
            if (secondary != null) {
                OutlinedButton(
                    onClick = secondary.second,
                    enabled = secondaryEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .height(52.dp),
                ) {
                    Text(secondary.first)
                }
            }
            if (tertiary != null) {
                TextButton(
                    onClick = tertiary.second,
                    enabled = tertiaryEnabled,
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    Text(tertiary.first)
                }
            }
        }
    }
}

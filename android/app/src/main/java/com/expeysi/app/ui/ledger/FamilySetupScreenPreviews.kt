package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.ui.theme.ExpeysiTheme

@Preview(
    name = "Family setup · light",
    showBackground = true,
    widthDp = 360,
    heightDp = 880,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun FamilySetupLightPreview() {
    ExpeysiTheme(darkTheme = false) {
        FamilySetupScreen(
            initialInvite = null,
            busy = false,
            error = null,
            onCreate = {},
            onJoin = {},
            onSignOut = {},
            onClearError = {},
        )
    }
}

@Preview(
    name = "Family setup · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 880,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun FamilySetupDarkPreview() {
    ExpeysiTheme(darkTheme = true) {
        FamilySetupScreen(
            initialInvite = null,
            busy = false,
            error = null,
            onCreate = {},
            onJoin = {},
            onSignOut = {},
            onClearError = {},
        )
    }
}

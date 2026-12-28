package com.expeysi.app.ui.common

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.R
import com.expeysi.app.data.FontChoice
import com.expeysi.app.data.ThemeMode
import com.expeysi.app.ui.theme.ExpeysiTheme

private enum class PreviewLanguage {
    SYSTEM,
    ENGLISH,
    RUSSIAN,
}

@Composable
private fun <T> SelectionDialogPreview(
    darkTheme: Boolean,
    title: String,
    icon: ImageVector,
    options: List<T>,
    selectedOption: T,
    optionLabel: (T) -> String,
) {
    ExpeysiTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            AppSelectionDialogPanel(
                title = title,
                icon = icon,
                options = options,
                selectedOption = selectedOption,
                optionLabel = optionLabel,
                onOptionSelected = {},
                onDismissRequest = {},
            )
        }
    }
}

@Composable
private fun ThemeSelectionPreview(darkTheme: Boolean) {
    val labels = mapOf(
        ThemeMode.SYSTEM to stringResource(R.string.theme_system),
        ThemeMode.LIGHT to stringResource(R.string.theme_light),
        ThemeMode.DARK to stringResource(R.string.theme_dark),
    )
    SelectionDialogPreview(
        darkTheme = darkTheme,
        title = stringResource(R.string.drawer_theme),
        icon = Icons.Outlined.DarkMode,
        options = ThemeMode.entries,
        selectedOption = ThemeMode.SYSTEM,
        optionLabel = labels::getValue,
    )
}

@Composable
private fun LanguageSelectionPreview(darkTheme: Boolean) {
    val labels = mapOf(
        PreviewLanguage.SYSTEM to stringResource(R.string.language_system),
        PreviewLanguage.ENGLISH to stringResource(R.string.language_english),
        PreviewLanguage.RUSSIAN to stringResource(R.string.language_russian),
    )
    SelectionDialogPreview(
        darkTheme = darkTheme,
        title = stringResource(R.string.drawer_language),
        icon = Icons.Outlined.Language,
        options = PreviewLanguage.entries,
        selectedOption = PreviewLanguage.RUSSIAN,
        optionLabel = labels::getValue,
    )
}

@Composable
private fun FontSelectionPreview(darkTheme: Boolean) {
    val labels = mapOf(
        FontChoice.MANROPE to stringResource(R.string.drawer_font_manrope),
        FontChoice.INTER to stringResource(R.string.drawer_font_inter),
        FontChoice.GOLOS to stringResource(R.string.drawer_font_golos),
    )
    SelectionDialogPreview(
        darkTheme = darkTheme,
        title = stringResource(R.string.drawer_font),
        icon = Icons.Outlined.TextFields,
        options = FontChoice.entries,
        selectedOption = FontChoice.MANROPE,
        optionLabel = labels::getValue,
    )
}

@Preview(
    name = "Theme selection • Light",
    widthDp = 390,
    heightDp = 844,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun ThemeSelectionLightPreview() {
    ThemeSelectionPreview(darkTheme = false)
}

@Preview(
    name = "Theme selection • Dark",
    widthDp = 390,
    heightDp = 844,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ThemeSelectionDarkPreview() {
    ThemeSelectionPreview(darkTheme = true)
}

@Preview(
    name = "Language selection • Light",
    widthDp = 390,
    heightDp = 844,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun LanguageSelectionLightPreview() {
    LanguageSelectionPreview(darkTheme = false)
}

@Preview(
    name = "Language selection • Dark",
    widthDp = 390,
    heightDp = 844,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun LanguageSelectionDarkPreview() {
    LanguageSelectionPreview(darkTheme = true)
}

@Preview(
    name = "Font selection • Light",
    widthDp = 390,
    heightDp = 844,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun FontSelectionLightPreview() {
    FontSelectionPreview(darkTheme = false)
}

@Preview(
    name = "Font selection • Dark",
    widthDp = 390,
    heightDp = 844,
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun FontSelectionDarkPreview() {
    FontSelectionPreview(darkTheme = true)
}

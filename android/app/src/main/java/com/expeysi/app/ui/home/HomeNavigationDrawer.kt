package com.expeysi.app.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ThemeMode
import com.expeysi.app.ui.common.rememberClipboardCopy
import com.expeysi.app.ui.theme.ThemeViewModel

/** Дисплейный шрифт со стилизацией «под иврит» для имени приложения в шапке drawer. */
private val SholomFontFamily = FontFamily(Font(R.font.sholom))

/** Страница проекта на GitHub: открывается из блока «О приложении» в drawer. */
private const val GITHUB_URL = "https://github.com/yakaska/expeysi"

internal enum class HomeDestination(val title: Int, val icon: ImageVector) {
    HOME(R.string.drawer_home, Icons.Filled.Home),
    EXPENSES(R.string.drawer_expenses_report, Icons.Filled.ReceiptLong),
    INCOMES(R.string.drawer_incomes_report, Icons.Filled.Payments),
    TRANSFERS(R.string.drawer_transfers_report, Icons.Filled.SwapHoriz),
    ANALYSIS(R.string.analysis_title, Icons.Filled.PieChart),
    COMPARISON(R.string.drawer_category_comparison, Icons.AutoMirrored.Filled.CompareArrows),
    BOOKS(R.string.books_title, Icons.Filled.MenuBook),
    HISTORY(R.string.home_transaction_history, Icons.Filled.History),
    OPERATIONS(R.string.references_operations_tab, Icons.Filled.ReceiptLong),
    CATEGORIES(R.string.history_mode_categories, Icons.Filled.Category),
    ACCOUNTS(R.string.home_accounts, Icons.Filled.AccountBalanceWallet),
    DEBTS(R.string.references_debts_tab, Icons.Filled.Handshake),
}

@Composable
private fun DrawerLinks(selected: HomeDestination, onNavigate: (HomeDestination) -> Unit, vararg links: HomeDestination) {
    links.forEach { link ->
        NavigationDrawerItem(
            label = { Text(stringResource(link.title)) },
            selected = selected == link,
            icon = { Icon(link.icon, contentDescription = null) },
            onClick = { onNavigate(link) },
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
internal fun HomeNavigationDrawer(
    drawerState: DrawerState,
    selected: HomeDestination,
    onNavigate: (HomeDestination) -> Unit,
    familyCode: String? = null,
    content: @Composable () -> Unit,
) {
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showReminderPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Версия приложения — versionName из манифеста (задаётся в defaultConfig);
    // читается один раз на контекст, элемент без версии просто не показывается.
    val appVersionName = remember(context) { context.readAppVersionName() }
    val themeViewModel: ThemeViewModel = hiltViewModel()
    val themeMode by themeViewModel.mode.collectAsStateWithLifecycle()
    val reminderViewModel: ReminderViewModel = hiltViewModel()
    val reminderState by reminderViewModel.state.collectAsStateWithLifecycle()
    val permissionDeniedMessage = stringResource(R.string.reminder_permission_denied)
    // Состояние тоглера для TalkBack (merged в строку) и время форматируем только
    // при изменении входов: чтение настройки TIME_12_24 в каждой рекомпозиции лишнее.
    val reminderToggleStateDescription = stringResource(
        if (reminderState.enabled) R.string.common_on else R.string.common_off,
    )
    val reminderTimeLabel = remember(context, reminderState.hour, reminderState.minute) {
        formatDeviceTime(context, reminderState.hour, reminderState.minute)
    }
    // Разрешение на уведомления спрашиваем при включении тоглера на Android 13+;
    // отказ оставляет напоминание выключенным и объясняет это тостом.
    val requestNotificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            reminderViewModel.setEnabled(true)
        } else {
            Toast.makeText(context, permissionDeniedMessage, Toast.LENGTH_LONG).show()
        }
    }
    val onReminderToggle: (Boolean) -> Unit = { enabled ->
        when {
            !enabled -> reminderViewModel.setEnabled(false)
            else -> when (
                reminderToggleAction(
                    sdkInt = Build.VERSION.SDK_INT,
                    hasPostNotificationPermission = !reminderNeedsNotificationPermission(context),
                    notificationsEnabledInSystem = NotificationManagerCompat.from(context)
                        .areNotificationsEnabled(),
                )
            ) {
                ReminderToggleAction.ENABLE -> reminderViewModel.setEnabled(true)
                ReminderToggleAction.REQUEST_PERMISSION ->
                    requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                ReminderToggleAction.BLOCKED ->
                    Toast.makeText(context, permissionDeniedMessage, Toast.LENGTH_LONG).show()
            }
        }
    }
    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            // 3/4 ширины окна: узже Material-дефолта, но с запасом на самый длинный
            // пункт («Напоминание» рядом со Switch-бейджем) и увеличенный шрифт.
            ModalDrawerSheet(modifier = Modifier.fillMaxWidth(3f / 4f)) {
                // Подписи пунктов — bodyMedium (14sp): подпись самого длинного пункта
                // («Напоминание» рядом со Switch-бейджем) влезает в шторку даже на
                // Samsung, где One UI-шрифт шире Roboto. Заголовок шапки и секций
                // задаёт стиль явно, поэтому остаётся как был.
                CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodyMedium) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        FamilyHeader(familyCode)
                        if (selected != HomeDestination.BOOKS) {
                        DrawerSection(stringResource(R.string.drawer_section_reports))
                        DrawerLinks(
                            selected, onNavigate, HomeDestination.HOME, HomeDestination.EXPENSES,
                            HomeDestination.INCOMES, HomeDestination.TRANSFERS,
                        )
                        DrawerSection(stringResource(R.string.drawer_section_analytics))
                        DrawerLinks(selected, onNavigate, HomeDestination.ANALYSIS, HomeDestination.COMPARISON)
                        DrawerSection(stringResource(R.string.drawer_section_data))
                        DrawerLinks(selected, onNavigate, HomeDestination.BOOKS, HomeDestination.HISTORY, HomeDestination.OPERATIONS)
                        } else {
                            DrawerSection(stringResource(R.string.drawer_section_data))
                            DrawerLinks(selected, onNavigate, HomeDestination.BOOKS)
                        }
                        DrawerSection(stringResource(R.string.drawer_section_interface))
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_language)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.Translate, contentDescription = null) },
                            onClick = { showLanguagePicker = true },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_theme)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.DarkMode, contentDescription = null) },
                            onClick = { showThemePicker = true },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = {
                                // Время выбранного напоминания второй строкой: supporting-текста
                                // у NavigationDrawerItem в этой версии material3 нет. Время
                                // показывается в формате устройства (12/24-hour).
                                Column {
                                    Text(
                                        stringResource(R.string.drawer_reminder),
                                        maxLines = 1,
                                        // Многоточие вместо разрыва слова на экстремальных
                                        // масштабах шрифта; при обычных — не видно.
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        reminderTimeLabel,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            selected = false,
                            icon = { Icon(Icons.Filled.Alarm, contentDescription = null) },
                            onClick = { showReminderPicker = true },
                            badge = {
                                Switch(
                                    checked = reminderState.enabled,
                                    onCheckedChange = onReminderToggle,
                                    modifier = Modifier.semantics {
                                        // Строка целиком читается TalkBack как «Напоминание,
                                        // <время>, включено/выключено». Клик по строке остаётся
                                        // открытием выбора времени, тоглер-toggle — действием
                                        // самого Switch.
                                        stateDescription = reminderToggleStateDescription
                                    },
                                )
                            },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        if (selected != HomeDestination.BOOKS) {
                        DrawerSection(stringResource(R.string.drawer_section_misc))
                        DrawerLinks(selected, onNavigate, HomeDestination.CATEGORIES, HomeDestination.ACCOUNTS, HomeDestination.DEBTS)
                        }
                        DrawerSection(stringResource(R.string.drawer_section_about))
                        appVersionName?.let { version ->
                            DrawerInfoItem(
                                label = stringResource(R.string.drawer_about_version, version),
                                icon = Icons.Filled.Info,
                            )
                        }
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_about_github)) },
                            selected = false,
                            icon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                            onClick = { openGitHubRepository(context) },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
            }
        },
        content = content,
    )
    if (showLanguagePicker) {
        LanguagePickerDialog(onDismiss = { showLanguagePicker = false })
    }
    if (showThemePicker) {
        ThemePickerDialog(
            selectedMode = themeMode,
            onDismiss = { showThemePicker = false },
            onSelect = { selected ->
                showThemePicker = false
                themeViewModel.setMode(selected)
            },
        )
    }
    if (showReminderPicker) {
        ReminderTimePickerDialog(
            initialHour = reminderState.hour,
            initialMinute = reminderState.minute,
            onDismiss = { showReminderPicker = false },
            onSelect = { hour, minute ->
                showReminderPicker = false
                reminderViewModel.setTime(hour, minute)
            },
        )
    }
}

/** Диалог переключения языка: выбор применяется сразу, активити пересоздаётся. */
@Composable
private fun LanguagePickerDialog(onDismiss: () -> Unit) {
    // Пустой список локалей — «язык системы», иначе используем код языка.
    val activeLanguageTag = AppCompatDelegate.getApplicationLocales()
        .takeIf { !it.isEmpty }
        ?.get(0)
        ?.language
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.drawer_language)) },
        text = {
            Column {
                RadioOption(
                    label = stringResource(R.string.language_system),
                    selected = activeLanguageTag == null,
                    onClick = {
                        onDismiss()
                        applyLanguage(null)
                    },
                )
                RadioOption(
                    label = stringResource(R.string.language_english),
                    selected = activeLanguageTag == "en",
                    onClick = {
                        onDismiss()
                        applyLanguage("en")
                    },
                )
                RadioOption(
                    label = stringResource(R.string.language_russian),
                    selected = activeLanguageTag == "ru",
                    onClick = {
                        onDismiss()
                        applyLanguage("ru")
                    },
                )
            }
        },
        confirmButton = {},
    )
}

private fun applyLanguage(tag: String?) {
    AppCompatDelegate.setApplicationLocales(
        tag?.let(LocaleListCompat::forLanguageTags) ?: LocaleListCompat.getEmptyLocaleList(),
    )
}

/** Диалог выбора темы: «как в системе», светлая, тёмная; применяется сразу. */
@Composable
private fun ThemePickerDialog(
    selectedMode: ThemeMode,
    onDismiss: () -> Unit,
    onSelect: (ThemeMode) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.drawer_theme)) },
        text = {
            Column {
                RadioOption(
                    label = stringResource(R.string.theme_system),
                    selected = selectedMode == ThemeMode.SYSTEM,
                    onClick = { onSelect(ThemeMode.SYSTEM) },
                )
                RadioOption(
                    label = stringResource(R.string.theme_light),
                    selected = selectedMode == ThemeMode.LIGHT,
                    onClick = { onSelect(ThemeMode.LIGHT) },
                )
                RadioOption(
                    label = stringResource(R.string.theme_dark),
                    selected = selectedMode == ThemeMode.DARK,
                    onClick = { onSelect(ThemeMode.DARK) },
                )
            }
        },
        confirmButton = {},
    )
}

/** Диалог выбора времени напоминания: время применяется сразу, включённость не трогается. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onSelect: (hour: Int, minute: Int) -> Unit,
) {
    // Формат пикера должен совпадать с форматом часов устройства: 12-hour с AM/PM
    // или 24-hour — по настройке, а без неё по локали устройства.
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = deviceUses24Hour(LocalContext.current),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.drawer_reminder)) },
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(
                onClick = { onSelect(pickerState.hour, pickerState.minute) },
            ) { Text(stringResource(R.string.common_ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        },
    )
}

@Composable
private fun RadioOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.size(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun DrawerSection(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
    )
}

/**
 * Некликабельная строка drawer для информации без действия (например, версии):
 * разметка и цвета повторяют NavigationDrawerItem, но без обработки нажатий —
 * для TalkBack строка читается только текстом.
 */
@Composable
private fun DrawerInfoItem(label: String, icon: ImageVector) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            // Как у NavigationDrawerItem: 12dp — общий для items отступ, 16dp/24dp —
            // его внутренние отступы для иконки и текста.
            .padding(start = 28.dp, end = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Цвет иконки и текста — как у невыделенных NavigationDrawerItem.
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Открывает страницу проекта на GitHub в браузере; без браузера клик игнорируется. */
private fun openGitHubRepository(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, GITHUB_URL.toUri())
    runCatching { context.startActivity(intent) }
}

/** Версия приложения из манифеста (versionName); null — если прочитать не удалось. */
private fun Context.readAppVersionName(): String? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        packageManager
            .getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            .versionName
    } else {
        @Suppress("DEPRECATION")
        packageManager.getPackageInfo(packageName, 0).versionName
    }
}.getOrNull()

@Composable
private fun FamilyHeader(familyCode: String?) {
    val context = LocalContext.current
    val copiedMessage = stringResource(R.string.home_family_code_copied)
    val copyLabel = stringResource(R.string.common_copy)
    val copyToClipboard = rememberClipboardCopy(sensitive = true)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RectangleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.expeysi_icon),
                contentDescription = null,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape),
            )
            Spacer(Modifier.size(12.dp))
            Column {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall
                        .copy(fontFamily = SholomFontFamily),
                )
                familyCode?.let { code ->
                    Text(
                        stringResource(R.string.home_family_code, stringResource(R.string.drawer_invite_mask, code.takeLast(4))),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.clickable(
                            onClickLabel = copyLabel,
                        ) {
                            copyToClipboard(copyLabel, code)
                            if (Build.VERSION.SDK_INT < 33) Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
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

@Composable
fun HomeNavigationDrawer(
    drawerState: DrawerState,
    importing: Boolean,
    leavingFamily: Boolean,
    onHomeClick: () -> Unit,
    onAnalysisClick: () -> Unit,
    onCategoryComparisonClick: () -> Unit,
    onExpensesReportClick: () -> Unit,
    onIncomesReportClick: () -> Unit,
    onTransfersReportClick: () -> Unit,
    onBackupImportClick: () -> Unit,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onCategoriesClick: () -> Unit,
    onAccountsClick: () -> Unit,
    onDebtsClick: () -> Unit,
    onInviteClick: () -> Unit,
    onLeaveFamilyClick: () -> Unit,
    familyCode: String? = null,
    content: @Composable () -> Unit,
) {
    var showLeaveConfirmation by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showImportPicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showReminderPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // Версия приложения — versionName из манифеста (задаётся в defaultConfig);
    // читается один раз на контекст, элемент без версии просто не показывается.
    val appVersionName = remember(context) { context.readAppVersionName() }
    val copiedMessage = stringResource(R.string.home_family_code_copied)
    val copyLabel = stringResource(R.string.common_copy)
    val copyToClipboard = rememberClipboardCopy()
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
                                            stringResource(R.string.home_family_code, code),
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.clickable(
                                                onClickLabel = copyLabel,
                                            ) {
                                                copyToClipboard("family code", code)
                                                Toast.makeText(context, copiedMessage, Toast.LENGTH_SHORT).show()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        DrawerSection(stringResource(R.string.drawer_section_reports))
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_home)) },
                            selected = true,
                            icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                            onClick = onHomeClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_expenses_report)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.ReceiptLong, contentDescription = null) },
                            onClick = onExpensesReportClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_incomes_report)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.Payments, contentDescription = null) },
                            onClick = onIncomesReportClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_transfers_report)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null) },
                            onClick = onTransfersReportClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        DrawerSection(stringResource(R.string.drawer_section_analytics))
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.analysis_title)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.PieChart, contentDescription = null) },
                            onClick = onAnalysisClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_category_comparison)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.CompareArrows, contentDescription = null) },
                            onClick = onCategoryComparisonClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        DrawerSection(stringResource(R.string.drawer_section_data))
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_data_export)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.FileDownload, contentDescription = null) },
                            onClick = onExportClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_data_import)) },
                            selected = false,
                            icon = {
                                if (importing) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                } else {
                                    Icon(Icons.Filled.FileUpload, contentDescription = null)
                                }
                            },
                            onClick = { if (!importing) showImportPicker = true },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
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
                        DrawerSection(stringResource(R.string.drawer_section_misc))
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.debts_title)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.Handshake, contentDescription = null) },
                            onClick = onDebtsClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.history_mode_categories)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.Category, contentDescription = null) },
                            onClick = onCategoriesClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.home_accounts)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null) },
                            onClick = onAccountsClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        DrawerSection(stringResource(R.string.drawer_section_family))
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.drawer_invite)) },
                            selected = false,
                            icon = { Icon(Icons.Filled.QrCode2, contentDescription = null) },
                            onClick = onInviteClick,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        NavigationDrawerItem(
                            label = { Text(stringResource(R.string.family_leave_action)) },
                            selected = false,
                            icon = {
                                if (leavingFamily) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                                }
                            },
                            onClick = { if (!leavingFamily) showLeaveConfirmation = true },
                            colors = NavigationDrawerItemDefaults.colors(
                                unselectedTextColor = MaterialTheme.colorScheme.error,
                                unselectedIconColor = MaterialTheme.colorScheme.error,
                            ),
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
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
    if (showLeaveConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!leavingFamily) showLeaveConfirmation = false },
            title = { Text(stringResource(R.string.family_leave_action)) },
            text = { Text(stringResource(R.string.family_leave_confirmation)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirmation = false
                        onLeaveFamilyClick()
                    },
                    enabled = !leavingFamily,
                ) {
                    Text(stringResource(R.string.family_leave_action))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showLeaveConfirmation = false },
                    enabled = !leavingFamily,
                ) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
    if (showLanguagePicker) {
        LanguagePickerDialog(onDismiss = { showLanguagePicker = false })
    }
    if (showImportPicker) {
        AlertDialog(
            onDismissRequest = { showImportPicker = false },
            title = {
                Text(stringResource(R.string.drawer_data_import), style = MaterialTheme.typography.headlineSmall)
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ImportFormatOption(
                        icon = Icons.Filled.Archive,
                        title = stringResource(R.string.drawer_import_file),
                        description = stringResource(R.string.drawer_import_file_description),
                        isBackup = true,
                        onClick = {
                            showImportPicker = false
                            onBackupImportClick()
                        },
                    )
                    ImportFormatOption(
                        icon = Icons.Filled.TableChart,
                        title = stringResource(R.string.drawer_import_csv),
                        description = stringResource(R.string.drawer_import_csv_description),
                        isBackup = false,
                        onClick = {
                            showImportPicker = false
                            onImportClick()
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showImportPicker = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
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

@Composable
private fun ImportFormatOption(
    icon: ImageVector,
    title: String,
    description: String,
    isBackup: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = if (isBackup) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (isBackup) colors.onPrimaryContainer else colors.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isBackup) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
            }
        }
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

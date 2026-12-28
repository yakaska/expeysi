package com.expeysi.app.ui.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GroupRemove
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.StackedBarChart
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TextFormat
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.FontChoice
import com.expeysi.app.data.ThemeMode
import com.expeysi.app.ui.ledger.ConfirmDialog
import com.expeysi.app.ui.motion.MotionExpandable
import com.expeysi.app.ui.motion.motionChevron
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.app.ui.theme.ThemeViewModel
import kotlinx.coroutines.launch

/** Дисплейный шрифт со стилизацией «под иврит» для имени приложения в шапке drawer. */
private val SholomFontFamily = FontFamily(Font(R.font.sholom))

/** Страница проекта на GitHub: открывается из блока «О приложении» в drawer. */
private const val GITHUB_URL = "https://github.com/yakaska/expeysi"

// Общая геометрия строк drawer: отступы, иконки и ритм разделов.
private val DrawerHorizontalMargin = 12.dp
private val DrawerRowContentPadding = 12.dp
private val DrawerLeadingIconSize = 24.dp
private val DrawerIconTextGap = 16.dp
private val DrawerTrailingGap = 8.dp
private val DrawerMinRowHeight = 48.dp
private val DrawerRowVerticalPadding = 4.dp
private val DrawerSupportingTextGap = 2.dp
private val DrawerRoundedShape = RoundedCornerShape(16.dp)
private val DrawerSectionTitleInset = DrawerHorizontalMargin + DrawerRowContentPadding
private val DrawerSectionHeaderVerticalPadding = 8.dp
private val DrawerDividerVerticalPadding = 4.dp
private val DrawerDividerThickness = 1.5.dp

internal enum class HomeDestination(val title: Int, val icon: ImageVector) {
    HOME(R.string.drawer_home, Icons.Outlined.Home),
    TRANSFERS(R.string.drawer_transfers_report, Icons.Outlined.SwapHoriz),
    ANALYSIS(R.string.analysis_title, Icons.Outlined.PieChart),
    COMPARISON(R.string.drawer_category_comparison, Icons.Outlined.StackedBarChart),
    BOOKS(R.string.books_title, Icons.Outlined.AutoStories),
    HISTORY(R.string.home_transaction_history, Icons.Outlined.History),
    CATEGORIES(R.string.history_mode_categories, Icons.Outlined.Category),
    ACCOUNTS(R.string.home_accounts, Icons.Outlined.AccountBalanceWallet),
    DEBTS(R.string.references_debts_tab, Icons.Outlined.Handshake),
    COUNTERPARTIES(R.string.debts_section_parties, Icons.Outlined.People),
}

@Composable
private fun DrawerLinks(selected: HomeDestination, onNavigate: (HomeDestination) -> Unit, vararg links: HomeDestination) {
    links.forEach { link ->
        DrawerItem(
            icon = link.icon,
            title = stringResource(link.title),
            onClick = { onNavigate(link) },
            selected = selected == link,
        )
    }
}

@Composable
internal fun HomeNavigationDrawer(
    drawerState: DrawerState,
    selected: HomeDestination,
    onNavigate: (HomeDestination) -> Unit,
    onInvite: () -> Unit,
    onLeaveFamily: () -> Unit,
    onSignOut: () -> Unit,
    familyCode: String? = null,
    content: @Composable () -> Unit,
) {
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showFontPicker by remember { mutableStateOf(false) }
    var showReminderPicker by remember { mutableStateOf(false) }
    var familyActionsExpanded by remember { mutableStateOf(false) }
    var showLeaveFamilyConfirm by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    val drawerScope = rememberCoroutineScope()
    val drawerScrollState = rememberScrollState()

    // Раскрытая шапка — временное состояние: при закрытии шторки снова прячем
    // управление семьёй, чтобы финансовые разделы были сразу видны.
    LaunchedEffect(drawerState.currentValue) {
        if (drawerState.currentValue == DrawerValue.Closed) familyActionsExpanded = false
    }
    fun closeDrawerThen(action: () -> Unit) {
        drawerScope.launch {
            drawerState.close()
            action()
        }
    }
    val context = LocalContext.current
    // Версия приложения — versionName из манифеста (задаётся в defaultConfig);
    // читается один раз на контекст, элемент без версии просто не показывается.
    val appVersionName = remember(context) { context.readAppVersionName() }
    val themeViewModel: ThemeViewModel = hiltViewModel()
    val themeMode by themeViewModel.mode.collectAsStateWithLifecycle()
    val fontChoice by themeViewModel.font.collectAsStateWithLifecycle()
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
    val activeLanguageTag = AppCompatDelegate.getApplicationLocales()
        .takeIf { !it.isEmpty }
        ?.get(0)
        ?.language
    val currentLanguageLabel = stringResource(
        when (activeLanguageTag) {
            "en" -> R.string.language_english
            "ru" -> R.string.language_russian
            else -> R.string.drawer_system_value
        },
    )
    val currentThemeLabel = stringResource(
        when (themeMode) {
            ThemeMode.SYSTEM -> R.string.drawer_system_value
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.DARK -> R.string.theme_dark
        },
    )
    val currentFontLabel = stringResource(
        when (fontChoice) {
            FontChoice.MANROPE -> R.string.drawer_font_manrope
            FontChoice.INTER -> R.string.drawer_font_inter
            FontChoice.GOLOS -> R.string.drawer_font_golos
        },
    )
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
            ModalDrawerSheet(
                modifier = Modifier.fillMaxWidth(3f / 4f),
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodyMedium) {
                    Column(modifier = Modifier.verticalScroll(drawerScrollState)) {
                        FamilyHeader(
                            familyCode = familyCode,
                            expanded = familyActionsExpanded,
                            onToggle = { familyActionsExpanded = !familyActionsExpanded },
                        )
                        MotionExpandable(visible = familyActionsExpanded) {
                            FamilyAccountActions(
                                onInvite = { closeDrawerThen(onInvite) },
                                onLeaveFamily = { closeDrawerThen { showLeaveFamilyConfirm = true } },
                                onSignOut = { closeDrawerThen { showSignOutConfirm = true } },
                            )
                        }
                        DrawerSectionDivider()
                        if (selected != HomeDestination.BOOKS) {
                            DrawerSection(stringResource(R.string.drawer_section_reports))
                            DrawerLinks(
                                selected,
                                onNavigate,
                                HomeDestination.HOME,
                            )
                            DrawerSectionDivider()
                            DrawerSection(stringResource(R.string.drawer_section_analytics))
                            DrawerLinks(
                                selected,
                                onNavigate,
                                HomeDestination.ANALYSIS,
                                HomeDestination.COMPARISON,
                                HomeDestination.DEBTS,
                                HomeDestination.TRANSFERS,
                            )
                            DrawerSectionDivider()
                            DrawerSection(stringResource(R.string.drawer_section_finance_management))
                            DrawerLinks(
                                selected,
                                onNavigate,
                                HomeDestination.BOOKS,
                                HomeDestination.ACCOUNTS,
                                HomeDestination.CATEGORIES,
                                HomeDestination.HISTORY,
                                HomeDestination.COUNTERPARTIES,
                            )
                        } else {
                            DrawerSection(stringResource(R.string.drawer_section_finance_management))
                            DrawerLinks(selected, onNavigate, HomeDestination.BOOKS)
                        }
                        DrawerSectionDivider()
                        DrawerSection(stringResource(R.string.drawer_section_preferences))
                        DrawerItem(
                            icon = Icons.Outlined.Translate,
                            title = stringResource(R.string.drawer_language),
                            onClick = { closeDrawerThen { showLanguagePicker = true } },
                            trailing = { DrawerValueText(currentLanguageLabel) },
                        )
                        DrawerItem(
                            icon = Icons.Outlined.DarkMode,
                            title = stringResource(R.string.drawer_theme),
                            onClick = { closeDrawerThen { showThemePicker = true } },
                            trailing = { DrawerValueText(currentThemeLabel) },
                        )
                        DrawerItem(
                            icon = Icons.Outlined.TextFormat,
                            title = stringResource(R.string.drawer_font),
                            onClick = { closeDrawerThen { showFontPicker = true } },
                            trailing = { DrawerValueText(currentFontLabel) },
                        )
                        DrawerItem(
                            icon = Icons.Outlined.Alarm,
                            title = stringResource(R.string.drawer_reminder),
                            subtitle = reminderTimeLabel,
                            onClick = { closeDrawerThen { showReminderPicker = true } },
                            trailing = {
                                Switch(
                                    checked = reminderState.enabled,
                                    onCheckedChange = onReminderToggle,
                                    modifier = Modifier.semantics {
                                        stateDescription = reminderToggleStateDescription
                                    },
                                )
                            },
                        )
                        DrawerSectionDivider()
                        DrawerSection(stringResource(R.string.drawer_section_about))
                        DrawerItem(
                            icon = Icons.Outlined.Code,
                            title = stringResource(R.string.drawer_about_github),
                            onClick = { closeDrawerThen { openGitHubRepository(context) } },
                            trailing = {
                                Icon(
                                    Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                        )
                        appVersionName?.let { version ->
                            DrawerInfoItem(
                                label = stringResource(R.string.drawer_about_version, version),
                                icon = Icons.Outlined.Info,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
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
    if (showFontPicker) {
        FontPickerDialog(
            selectedFont = fontChoice,
            onDismiss = { showFontPicker = false },
            onSelect = { selected ->
                showFontPicker = false
                themeViewModel.setFont(selected)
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
    if (showLeaveFamilyConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.ledger_family_leave_title),
            text = stringResource(R.string.ledger_family_leave_confirmation),
            confirm = stringResource(R.string.family_leave_action),
            onConfirm = {
                showLeaveFamilyConfirm = false
                onLeaveFamily()
            },
            onDismiss = { showLeaveFamilyConfirm = false },
        )
    }
    if (showSignOutConfirm) {
        ConfirmDialog(
            title = stringResource(R.string.auth_sign_out_title),
            text = stringResource(R.string.auth_sign_out_confirmation),
            confirm = stringResource(R.string.auth_sign_out_action),
            onConfirm = {
                showSignOutConfirm = false
                onSignOut()
            },
            onDismiss = { showSignOutConfirm = false },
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

/** Диалог выбора гарнитуры: шрифт применяется сразу ко всему интерфейсу. */
@Composable
private fun FontPickerDialog(
    selectedFont: FontChoice,
    onDismiss: () -> Unit,
    onSelect: (FontChoice) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.drawer_font)) },
        text = {
            Column {
                RadioOption(
                    label = stringResource(R.string.drawer_font_manrope),
                    selected = selectedFont == FontChoice.MANROPE,
                    onClick = { onSelect(FontChoice.MANROPE) },
                )
                RadioOption(
                    label = stringResource(R.string.drawer_font_inter),
                    selected = selectedFont == FontChoice.INTER,
                    onClick = { onSelect(FontChoice.INTER) },
                )
                RadioOption(
                    label = stringResource(R.string.drawer_font_golos),
                    selected = selectedFont == FontChoice.GOLOS,
                    onClick = { onSelect(FontChoice.GOLOS) },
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
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = DrawerSectionTitleInset,
            end = DrawerSectionTitleInset,
            top = DrawerSectionHeaderVerticalPadding,
            bottom = DrawerSectionHeaderVerticalPadding,
        ),
    )
}

@Composable
private fun DrawerDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = DrawerDividerThickness,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun DrawerSectionDivider() {
    DrawerDivider(
        modifier = Modifier.padding(
            horizontal = DrawerHorizontalMargin,
            vertical = DrawerDividerVerticalPadding,
        ),
    )
}

/**
 * Базовый layout строки drawer: фиксированный контейнер ведущей иконки,
 * единый gap до текста, текстовый столбец через weight и общий trailing-слот.
 */
@Composable
private fun DrawerRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    onClick: (() -> Unit)?,
    titleStyle: TextStyle,
    titleColor: Color,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    supportingStyle: TextStyle = MaterialTheme.typography.bodySmall,
    supportingColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    trailingContent: (@Composable () -> Unit)? = null,
    selected: Boolean? = null,
    containerColor: Color = Color.Transparent,
    outerHorizontalPadding: Dp = DrawerHorizontalMargin,
) {
    val interactionModifier = when {
        onClick == null -> Modifier
        selected != null -> Modifier.selectable(selected = selected, onClick = onClick, role = Role.Tab)
        else -> Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = outerHorizontalPadding)
            .heightIn(min = DrawerMinRowHeight)
            .clip(DrawerRoundedShape)
            .background(containerColor)
            .then(interactionModifier)
            .padding(horizontal = DrawerRowContentPadding, vertical = DrawerRowVerticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(DrawerLeadingIconSize),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(DrawerLeadingIconSize),
            )
        }
        Spacer(Modifier.width(DrawerIconTextGap))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = titleStyle,
                color = titleColor,
            )
            if (supportingText != null) {
                Spacer(Modifier.height(DrawerSupportingTextGap))
                Text(
                    text = supportingText,
                    style = supportingStyle,
                    color = supportingColor,
                )
            }
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(DrawerTrailingGap))
            trailingContent()
        }
    }
}

/**
 * Единая строка drawer: навигация, настройки и внешние действия отличаются
 * только семантикой, цветом и trailing-слотом, но сохраняют общий ритм.
 */
@Composable
private fun DrawerItem(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    selected: Boolean? = null,
    iconTint: Color? = null,
    textColor: Color? = null,
) {
    val isSelected = selected == true
    val resolvedTextColor = textColor ?: if (isSelected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val resolvedIconTint = iconTint ?: if (isSelected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    DrawerRow(
        icon = icon,
        iconTint = resolvedIconTint,
        title = title,
        onClick = onClick,
        titleStyle = MaterialTheme.typography.bodyLarge,
        titleColor = resolvedTextColor,
        modifier = modifier,
        supportingText = subtitle,
        supportingStyle = MaterialTheme.typography.bodySmall,
        trailingContent = trailing,
        selected = selected,
        containerColor = if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
    )
}

@Composable
private fun DrawerValueText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = androidx.compose.ui.text.style.TextAlign.End,
    )
}

@Composable
private fun FamilyAccountActions(
    onInvite: () -> Unit,
    onLeaveFamily: () -> Unit,
    onSignOut: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = DrawerHorizontalMargin,
                end = DrawerHorizontalMargin,
                top = 2.dp,
                bottom = 8.dp,
            )
            .clip(DrawerRoundedShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        DrawerActionItem(
            icon = Icons.Outlined.PersonAdd,
            label = stringResource(R.string.invite_title),
            iconTint = MaterialTheme.colorScheme.primary,
            textColor = MaterialTheme.colorScheme.primary,
            onClick = onInvite,
        )
        DrawerActionItem(
            icon = Icons.Outlined.GroupRemove,
            label = stringResource(R.string.family_leave_action),
            iconTint = MaterialTheme.colorScheme.error,
            textColor = MaterialTheme.colorScheme.error,
            onClick = onLeaveFamily,
        )
        DrawerDivider(modifier = Modifier.padding(vertical = DrawerDividerVerticalPadding))
        DrawerActionItem(
            icon = Icons.AutoMirrored.Outlined.Logout,
            label = stringResource(R.string.auth_sign_out_action),
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            textColor = MaterialTheme.colorScheme.onSurface,
            onClick = onSignOut,
        )
    }
}

@Composable
private fun DrawerActionItem(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    DrawerRow(
        icon = icon,
        iconTint = iconTint,
        title = label,
        onClick = onClick,
        titleStyle = MaterialTheme.typography.bodyLarge,
        titleColor = textColor,
        // Внешний горизонтальный отступ уже даёт контейнер раскрытого блока.
        outerHorizontalPadding = 0.dp,
    )
}

/**
 * Некликабельная строка drawer для информации без действия (например, версии):
 * намеренно легче интерактивных пунктов — для TalkBack строка читается только текстом.
 */
@Composable
private fun DrawerInfoItem(label: String, icon: ImageVector) {
    DrawerRow(
        icon = icon,
        iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
        title = label,
        onClick = null,
        titleStyle = MaterialTheme.typography.bodyMedium,
        titleColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
private fun FamilyHeader(
    familyCode: String?,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val toggleLabel = stringResource(
        if (expanded) R.string.drawer_family_actions_collapse else R.string.drawer_family_actions_expand,
    )
    val stateLabel = stringResource(
        if (expanded) R.string.drawer_family_actions_expanded else R.string.drawer_family_actions_collapsed,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DrawerHorizontalMargin)
            .clip(DrawerRoundedShape)
            .clickable(
                onClickLabel = toggleLabel,
                role = Role.Button,
                onClick = onToggle,
            )
            .semantics { stateDescription = stateLabel }
            .padding(horizontal = DrawerRowContentPadding, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.expeysi_icon),
            contentDescription = null,
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall
                    .copy(fontFamily = SholomFontFamily),
                color = MaterialTheme.colorScheme.onSurface,
            )
            familyCode?.let { code ->
                Text(
                    stringResource(
                        R.string.home_family_code,
                        stringResource(R.string.drawer_invite_mask, code.takeLast(4)),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Outlined.ExpandMore,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(24.dp)
                .motionChevron(expanded),
        )
    }
}

@Composable
private fun DrawerPreviewContent(expanded: Boolean, darkTheme: Boolean) {
    ExpeysiTheme(darkTheme = darkTheme) {
        Column(
            modifier = Modifier
                .width(320.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .verticalScroll(rememberScrollState()),
        ) {
            FamilyHeader(
                familyCode = "preview-family-12345678",
                expanded = expanded,
                onToggle = {},
            )
            if (expanded) {
                FamilyAccountActions(onInvite = {}, onLeaveFamily = {}, onSignOut = {})
            }
            DrawerSectionDivider()
            DrawerSection(stringResource(R.string.drawer_section_reports))
            DrawerLinks(
                HomeDestination.HOME,
                {},
                HomeDestination.HOME,
            )
            DrawerSectionDivider()
            DrawerSection(stringResource(R.string.drawer_section_analytics))
            DrawerLinks(
                HomeDestination.HOME,
                {},
                HomeDestination.ANALYSIS,
                HomeDestination.COMPARISON,
                HomeDestination.DEBTS,
                HomeDestination.TRANSFERS,
            )
            DrawerSectionDivider()
            DrawerSection(stringResource(R.string.drawer_section_finance_management))
            DrawerLinks(
                HomeDestination.HOME,
                {},
                HomeDestination.BOOKS,
                HomeDestination.ACCOUNTS,
                HomeDestination.CATEGORIES,
                HomeDestination.HISTORY,
                HomeDestination.COUNTERPARTIES,
            )
            DrawerSectionDivider()
            DrawerSection(stringResource(R.string.drawer_section_preferences))
            DrawerItem(
                icon = Icons.Outlined.Translate,
                title = stringResource(R.string.drawer_language),
                onClick = {},
                trailing = { DrawerValueText(stringResource(R.string.language_russian)) },
            )
            DrawerItem(
                icon = Icons.Outlined.Alarm,
                title = stringResource(R.string.drawer_reminder),
                onClick = {},
                trailing = { Switch(checked = false, onCheckedChange = null) },
            )
        }
    }
}

@Preview(
    name = "Drawer \u00b7 light \u00b7 collapsed",
    showBackground = true,
    widthDp = 320,
    heightDp = 560,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DrawerLightCollapsedPreview() {
    DrawerPreviewContent(expanded = false, darkTheme = false)
}

@Preview(
    name = "Drawer \u00b7 light \u00b7 expanded",
    showBackground = true,
    widthDp = 320,
    heightDp = 640,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun DrawerLightExpandedPreview() {
    DrawerPreviewContent(expanded = true, darkTheme = false)
}

@Preview(
    name = "Drawer \u00b7 dark \u00b7 collapsed",
    showBackground = true,
    widthDp = 320,
    heightDp = 560,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DrawerDarkCollapsedPreview() {
    DrawerPreviewContent(expanded = false, darkTheme = true)
}

@Preview(
    name = "Drawer \u00b7 dark \u00b7 expanded",
    showBackground = true,
    widthDp = 320,
    heightDp = 640,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DrawerDarkExpandedPreview() {
    DrawerPreviewContent(expanded = true, darkTheme = true)
}

package com.expeysi.app.ui.ledger

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expeysi.app.R
import com.expeysi.app.data.ledger.BookCatalog
import com.expeysi.app.data.ledger.ImportPreview
import com.expeysi.app.ui.theme.ExpeysiMotion
import com.expeysi.app.ui.theme.ExpeysiSpacing
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BackupScreen(catalog: BookCatalog, onBack: () -> Unit, model: BackupViewModel = hiltViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream"), model::export)
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.inspect(uri)
    }
    var askStop by remember(state) { mutableStateOf(false) }
    fun back() {
        when (state) {
            is BackupState.Ready -> onBack()
            is BackupState.Working -> askStop = true
            else -> model.cancel()
        }
    }
    BackHandler(enabled = state !is BackupState.Ready) { back() }
    if (askStop && state is BackupState.Working) {
        ConfirmDialog(
            title = stringResource(R.string.backup_stop_title),
            text = stringResource(R.string.backup_stop_body),
            confirm = stringResource(R.string.backup_stop),
            onConfirm = {
                askStop = false
                model.cancel()
            },
            onDismiss = { askStop = false },
        )
    }
    val title = when (state) {
        is BackupState.Review -> R.string.backup_preview
        is BackupState.Unlock -> R.string.backup_unlock
        else -> R.string.backup_title
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = ::back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            val ready = state as? BackupState.Ready
            val working = state as? BackupState.Working
            val saving = working?.label == R.string.backup_saving
            if (ready != null || saving) {
                BackupHome(
                    catalog = catalog,
                    message = ready?.message ?: 0,
                    lastSavedAt = ready?.lastSavedAt ?: working?.lastSavedAt,
                    syncState = backupSyncState(catalog),
                    saving = saving,
                    model = model,
                    save = {
                        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm", Locale.ROOT))
                        create.launch("Expeysi_$stamp.expeisy")
                    },
                    open = { open.launch(arrayOf("*/*")) },
                )
            } else {
                when (val current = state) {
                    is BackupState.Unlock -> UnlockBackup(current.failed) { model.inspect(current.uri, it) }
                    is BackupState.Review -> BackupReview(current.preview, model::confirm, model::cancel)
                    is BackupState.Working -> {
                        Column(
                            Modifier.align(Alignment.Center).padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(stringResource(current.label), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = ::back) { Text(stringResource(R.string.common_cancel)) }
                        }
                    }
                    is BackupState.Ready -> Unit
                }
            }
        }
    }
}

private enum class BackupSyncState { SUCCESS, IN_PROGRESS, ERROR }

private fun backupSyncState(catalog: BookCatalog): BackupSyncState {
    if (catalog.catalogIssue != null || catalog.bookIssue != null) return BackupSyncState.ERROR
    if (!catalog.catalogLoaded) return BackupSyncState.IN_PROGRESS
    val observed = catalog.readingBookId ?: catalog.activeBookId
    if (observed != null && !catalog.bookLoaded) return BackupSyncState.IN_PROGRESS
    return BackupSyncState.SUCCESS
}

@Composable
private fun BackupHome(
    catalog: BookCatalog,
    message: Int,
    lastSavedAt: Long?,
    syncState: BackupSyncState?,
    saving: Boolean,
    model: BackupViewModel,
    save: () -> Unit,
    open: () -> Unit,
) {
    var protect by rememberSaveable { mutableStateOf(false) }
    // Пароли не попадают в сохранённое состояние Android.
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val valid = !protect || (password.codePointCount(0, password.length) >= 8 && password == confirmation)
    val mismatch = confirmation.isNotEmpty() && password != confirmation
    val canSave = catalog.catalogLoaded && (catalog.active.isNotEmpty() || catalog.archived.isNotEmpty()) && valid
    fun saveFile() {
        if (!saving && canSave && model.prepare(password.takeIf { protect }, confirmation)) {
            focus.clearFocus()
            password = ""
            confirmation = ""
            save()
        }
    }
    fun openFile() {
        if (saving) return
        focus.clearFocus()
        password = ""
        confirmation = ""
        open()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ExpeysiSpacing.ScreenHorizontal)
            .padding(top = ExpeysiSpacing.BlockGap, bottom = ExpeysiSpacing.ScreenBottom),
        verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.BlockGap),
    ) {
        if (message != 0) {
            val success = message == R.string.backup_saved || message == R.string.backup_imported
            Notice(stringResource(message), error = !success)
        }
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(ExpeysiSpacing.CardPadding)) {
                val lastSaved = if (lastSavedAt != null) lastBackupLabel(lastSavedAt) else null
                BackupSectionHeader(
                    icon = Icons.Outlined.FileUpload,
                    title = stringResource(R.string.backup_create),
                    subtitle = lastSaved,
                )
                Spacer(Modifier.height(ExpeysiSpacing.BlockGap))
                if (catalog.catalogLoaded) {
                    BackupBooksSummary(active = catalog.active.size, archived = catalog.archived.size)
                } else {
                    Caption(stringResource(R.string.books_loading))
                }
                Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                Caption(stringResource(R.string.backup_scope))
                Spacer(Modifier.height(ExpeysiSpacing.InnerGap))
                BackupSyncStatus(state = syncState)
                HorizontalDivider(
                    modifier = Modifier.padding(top = ExpeysiSpacing.BlockGap, bottom = ExpeysiSpacing.InnerGap),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                BackupPasswordToggle(
                    checked = protect,
                    enabled = !saving,
                    onCheckedChange = {
                        protect = it
                        password = ""
                        confirmation = ""
                        focus.clearFocus()
                    },
                )
                AnimatedVisibility(
                    visible = protect,
                    enter = expandVertically(
                        animationSpec = ExpeysiMotion.standard(PASSWORD_REVEAL_MS),
                        expandFrom = Alignment.Top,
                    ) + fadeIn(animationSpec = ExpeysiMotion.enter(PASSWORD_REVEAL_MS)),
                    exit = shrinkVertically(
                        animationSpec = ExpeysiMotion.standard(PASSWORD_REVEAL_MS),
                        shrinkTowards = Alignment.Top,
                    ) + fadeOut(animationSpec = ExpeysiMotion.exit(PASSWORD_REVEAL_MS)),
                ) {
                    Column(
                        Modifier.padding(top = ExpeysiSpacing.CompactGap),
                        verticalArrangement = Arrangement.spacedBy(ExpeysiSpacing.CardGroupGap),
                    ) {
                        Text(
                            text = stringResource(R.string.backup_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        SecretField(
                            R.string.backup_password,
                            password,
                            { password = it },
                            enabled = !saving,
                        )
                        SecretField(
                            R.string.backup_confirm,
                            confirmation,
                            { confirmation = it },
                            mismatch,
                            ::saveFile,
                            enabled = !saving,
                        )
                        if (mismatch) {
                            Text(
                                text = stringResource(R.string.backup_mismatch),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                Button(
                    onClick = ::saveFile,
                    enabled = canSave && !saving,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = if (saving) {
                        ButtonDefaults.buttonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.primary,
                            disabledContentColor = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                    }
                    Text(stringResource(R.string.backup_export))
                }
            }
        }
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().padding(ExpeysiSpacing.CardPadding)) {
                BackupSectionHeader(
                    icon = Icons.Outlined.FileDownload,
                    title = stringResource(R.string.backup_restore),
                )
                Spacer(Modifier.height(ExpeysiSpacing.CardGroupGap))
                Caption(stringResource(R.string.backup_restore_body))
                Spacer(Modifier.height(ExpeysiSpacing.BlockGap))
                OutlinedButton(
                    onClick = ::openFile,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary,
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (saving) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Icon(Icons.Outlined.FolderOpen, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(ExpeysiSpacing.InnerGap))
                    Text(stringResource(R.string.backup_open))
                }
            }
        }
    }
}

private const val PASSWORD_REVEAL_MS = 200

@Composable
private fun lastBackupLabel(millis: Long): String {
    val zone = ZoneId.systemDefault()
    val locale = Locale.getDefault()
    val moment = Instant.ofEpochMilli(millis).atZone(zone)
    val today = LocalDate.now(zone)
    val date = when (moment.toLocalDate()) {
        today -> stringResource(R.string.home_today)
        today.minusDays(1) -> stringResource(R.string.home_yesterday)
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(moment)
    }
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(moment)
    return stringResource(R.string.backup_last_saved, date, time)
}

@Composable
private fun BackupSectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.TextGap),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Medium,
                ),
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BackupBooksSummary(
    active: Int,
    archived: Int,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val stacked = maxWidth < 280.dp || fontScale > 1.15f
        val container = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
        if (stacked) {
            Column(container.padding(horizontal = 14.dp, vertical = 12.dp)) {
                BackupBookCount(Icons.Outlined.AutoStories, active, stringResource(R.string.backup_active))
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = ExpeysiSpacing.CardGroupGap),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                BackupBookCount(Icons.Outlined.Archive, archived, stringResource(R.string.backup_archived_count))
            }
        } else {
            Row(
                modifier = container.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackupBookCount(
                    Icons.Outlined.AutoStories,
                    active,
                    stringResource(R.string.backup_active),
                    Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(32.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                BackupBookCount(
                    Icons.Outlined.Archive,
                    archived,
                    stringResource(R.string.backup_archived_count),
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BackupBookCount(
    icon: ImageVector,
    count: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 20.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BackupSyncStatus(state: BackupSyncState?, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (state) {
            BackupSyncState.SUCCESS -> {
                Icon(
                    Icons.Outlined.CheckCircleOutline,
                    null,
                    Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.tertiary,
                )
                Text(stringResource(R.string.backup_sync_done), style = style, color = MaterialTheme.colorScheme.tertiary)
            }
            BackupSyncState.IN_PROGRESS -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                )
                Text(stringResource(R.string.backup_sync_progress), style = style, color = MaterialTheme.colorScheme.primary)
            }
            BackupSyncState.ERROR -> {
                Icon(
                    Icons.Outlined.ErrorOutline,
                    null,
                    Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.error,
                )
                Text(stringResource(R.string.backup_sync_error), style = style, color = MaterialTheme.colorScheme.error)
            }
            null -> Text(
                stringResource(R.string.backup_sync_hint),
                style = style,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BackupPasswordToggle(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ExpeysiSpacing.TextGap),
    ) {
        Icon(
            Icons.Outlined.Lock,
            null,
            Modifier.size(22.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.backup_protect),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        )
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun UnlockBackup(failed: Boolean, inspect: (CharArray) -> Unit) {
    var password by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun submit() {
        if (password.isNotEmpty()) {
            focus.clearFocus()
            inspect(password.toCharArray())
            password = ""
        }
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BackupHeading(Icons.Outlined.Lock, stringResource(R.string.backup_encrypted))
        Caption(stringResource(R.string.backup_unlock_body))
        SecretField(R.string.backup_password, password, { password = it }, failed && password.isEmpty(), ::submit)
        if (failed) Notice(stringResource(R.string.backup_bad_password), error = true)
        Button(onClick = ::submit, enabled = password.isNotEmpty(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(R.string.backup_preview))
        }
    }
}

@Composable
private fun BackupReview(preview: ImportPreview, confirm: () -> Unit, cancel: () -> Unit) {
    val manifest = preview.manifest
    val previous = preview.previous
    val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    var askAgain by remember { mutableStateOf(false) }
    val action = when {
        previous == null -> R.string.backup_import
        previous.finished == null -> R.string.backup_resume
        else -> R.string.backup_again
    }
    if (askAgain) {
        ConfirmDialog(
            title = stringResource(R.string.backup_repeat_title),
            text = stringResource(R.string.backup_repeat_body),
            confirm = stringResource(action),
            onConfirm = {
                askAgain = false
                confirm()
            },
            onDismiss = { askAgain = false },
        )
    }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                BackupHeading(Icons.Outlined.Description, stringResource(R.string.backup_date, date.format(Date(manifest.createdAt))))
                Spacer(Modifier.height(10.dp))
                Caption(stringResource(R.string.backup_independent))
            }
            if (preview.cloud == null) item { Notice(stringResource(R.string.backup_read_only), error = true) }
            if (previous != null) {
                item {
                    val time = previous.finished
                    Notice(
                        if (time == null) {
                            stringResource(R.string.backup_interrupted)
                        } else {
                            stringResource(R.string.backup_previous, date.format(Date(time)), previous.names.values.joinToString())
                        },
                    )
                }
            }
            item { Text(stringResource(R.string.backup_count, manifest.ledgers.size), style = MaterialTheme.typography.titleMedium) }
            items(manifest.ledgers, key = { it.sourceLedgerId }) { book ->
                val name = preview.attempt.names.getValue(book.sourceLedgerId)
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (book.archived) Icons.Outlined.Archive else Icons.Outlined.AutoStories, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (book.archived) stringResource(R.string.backup_archived, name) else name, style = MaterialTheme.typography.titleMedium)
                            val entries = book.entries
                            Caption(stringResource(R.string.backup_details, entries[1].count, entries[5].count, entries[4].count))
                        }
                    }
                }
            }
        }
        Surface(tonalElevation = 2.dp) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (preview.cloud != null) {
                    Button(
                        onClick = { if (previous?.finished != null) askAgain = true else confirm() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(action)) }
                }
                TextButton(onClick = cancel, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (preview.cloud == null) R.string.common_back else R.string.common_cancel))
                }
            }
        }
    }
}

@Composable
private fun SecretField(
    label: Int,
    value: String,
    change: (String) -> Unit,
    error: Boolean = false,
    done: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = change,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(label)) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        isError = error,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    stringResource(if (visible) R.string.backup_hide else R.string.backup_show),
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = if (done == null) ImeAction.Next else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { done?.invoke() }),
    )
}

@Composable
private fun BackupHeading(icon: ImageVector, title: String) {
    BackupSectionHeader(icon = icon, title = title)
}

@Composable
private fun Caption(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Notice(text: String, error: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(16.dp),
        color = if (error) colors.errorContainer else colors.secondaryContainer,
        contentColor = if (error) colors.onErrorContainer else colors.onSecondaryContainer,
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(if (error) Icons.Outlined.Info else Icons.Outlined.CheckCircle, null, Modifier.size(22.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.ui.common.EntityPreview
import com.expeysi.app.ui.common.SaveButton
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.common.asString
import com.expeysi.app.ui.icons.CategoryIcon
import com.expeysi.app.ui.icons.CategoryPalette
import com.expeysi.app.ui.icons.ColorGrid
import com.expeysi.app.ui.icons.IconCatalog
import com.expeysi.app.ui.icons.IconGrid
import com.expeysi.core.ledger.Direction

private const val DEFAULT_CATEGORY_ICON = "category"
private const val DEFAULT_CATEGORY_COLOR = "orange"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryFormScreen(
    category: CategorySummary?,
    busy: Boolean,
    error: UiText?,
    onBack: () -> Unit,
    onClearError: () -> Unit,
    onCreate: (name: String, direction: Direction, iconKey: String, colorKey: String) -> Unit,
    onUpdate: (name: String, direction: Direction, iconKey: String, colorKey: String) -> Unit,
    initialDirection: Direction? = null,
    onDelete: (() -> Unit)? = null,
) {
    val editing = category != null
    val locked = category?.isSystem == true || category?.used == true
    var name by rememberSaveable(category?.id) { mutableStateOf(category?.name.orEmpty()) }
    var direction by remember(category?.id, initialDirection) {
        mutableStateOf(category?.direction ?: initialDirection ?: Direction.EXPENSE)
    }
    var iconKey by rememberSaveable(category?.id) {
        mutableStateOf(category?.iconKey?.ifBlank { DEFAULT_CATEGORY_ICON } ?: DEFAULT_CATEGORY_ICON)
    }
    var colorKey by rememberSaveable(category?.id) {
        mutableStateOf(category?.colorKey?.ifBlank { DEFAULT_CATEGORY_COLOR } ?: DEFAULT_CATEGORY_COLOR)
    }
    var showNameError by remember { mutableStateOf(false) }
    // Подтверждение удаления категории из шапки формы.
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val nameError = showNameError && name.isBlank()
    val errorText = error?.asString()

    if (showDeleteConfirm && category != null) {
        ConfirmDialog(
            title = stringResource(R.string.category_delete_title),
            text = stringResource(R.string.category_delete_body, category.name),
            confirm = stringResource(R.string.common_delete),
            onConfirm = {
                showDeleteConfirm = false
                onDelete?.invoke()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }

    fun clearErrors() {
        if (error != null) onClearError()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(if (editing) R.string.category_title_edit else R.string.category_title_new),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    // Удаление доступно только не используемым в операциях несистемным категориям.
                    if (category != null && onDelete != null && category.canDelete) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.common_delete),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            SaveButton(
                enabled = name.isNotBlank() && !busy,
                onClick = {
                    if (name.isBlank()) {
                        showNameError = true
                    } else if (editing) {
                        onUpdate(name.trim(), direction, iconKey, colorKey)
                    } else {
                        onCreate(name.trim(), direction, iconKey, colorKey)
                    }
                },
                onDisabledClick = { if (name.isBlank()) showNameError = true },
                textRes = if (editing) R.string.common_save else R.string.category_create_action,
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(16.dp),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (busy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            EntityPreview(name = name) {
                CategoryIcon(iconKey = iconKey, colorKey = colorKey, size = 48.dp)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.category_direction_title), style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = direction == Direction.EXPENSE,
                        onClick = {
                            direction = Direction.EXPENSE
                            clearErrors()
                        },
                        enabled = !locked && !busy,
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    ) {
                        Text(stringResource(R.string.operation_type_expense))
                    }
                    SegmentedButton(
                        selected = direction == Direction.INCOME,
                        onClick = {
                            direction = Direction.INCOME
                            clearErrors()
                        },
                        enabled = !locked && !busy,
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    ) {
                        Text(stringResource(R.string.operation_type_income))
                    }
                }
                if (category?.isSystem == true) {
                    Text(
                        text = stringResource(R.string.category_system_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (category?.used == true) {
                    Text(
                        text = stringResource(R.string.category_used_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (it.isNotBlank()) showNameError = false
                    clearErrors()
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.common_name)) },
                isError = nameError,
                supportingText = { if (nameError) Text(stringResource(R.string.common_name_error)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            if (errorText != null) {
                Text(
                    text = errorText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.common_icon), style = MaterialTheme.typography.titleSmall)
                IconGrid(
                    iconKeys = IconCatalog.availableKeys,
                    selectedColor = CategoryPalette.color(colorKey),
                    selectedKey = iconKey,
                    onSelect = {
                        iconKey = it
                        clearErrors()
                    },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.common_color), style = MaterialTheme.typography.titleSmall)
                ColorGrid(
                    colorKeys = CategoryPalette.availableKeys,
                    selectedKey = colorKey,
                    onSelect = {
                        colorKey = it
                        clearErrors()
                    },
                )
            }
        }
    }
}

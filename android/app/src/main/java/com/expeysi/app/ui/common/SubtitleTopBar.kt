package com.expeysi.app.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import com.expeysi.app.R

/**
 * Верхняя панель с заголовком и кликабельным подзаголовком со стрелкой —
 * общий паттерн ленты «Операции» (выбор периода) и «Долгов» (меню
 * сортировки). Панель только сообщает о тапе через [onSubtitleClick];
 * выпадающее меню, если оно есть, передаётся слотом [subtitleMenu] —
 * так оно привязывается к строке подзаголовка.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleTopBar(
    title: String,
    subtitle: String,
    subtitleDescription: String,
    onSubtitleClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitleMenu: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable(onClick = onSubtitleClick),
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = subtitleDescription,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    subtitleMenu()
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.common_back),
                )
            }
        },
        actions = actions,
    )
}

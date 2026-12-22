package com.expeysi.app.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/**
 * Действия пунктов раскрытого меню FAB. Пункт закрывает меню и выполняет своё
 * действие, только если меню действительно раскрыто.
 */
class ExpandableFabMenuScope internal constructor(
    private val isExpanded: () -> Boolean,
    private val collapse: () -> Unit,
) {
    fun closeAndRun(action: () -> Unit) {
        if (isExpanded()) {
            collapse()
            action()
        }
    }
}

/**
 * Общий каркас экранов с круглой FAB: нажатие раскрывает вверх меню действий,
 * затемняет фон и закрывается по Back или тапу по фону. Анимация, отступы и
 * семантика одинаковы для «Долгов» и «Главной».
 *
 * @param showFab показывать ли саму кнопку; при false меню и затемнение недоступны.
 * @param menuEnabled разрешено ли раскрытие меню; при false нажатие уходит в [onFabClick].
 */
@Composable
fun ExpandableFabScaffold(
    topBar: @Composable () -> Unit,
    fabIcon: ImageVector,
    fabContentDescription: @Composable (expanded: Boolean) -> String,
    actions: @Composable (ExpandableFabMenuScope) -> Unit,
    showFab: Boolean = true,
    menuEnabled: Boolean = true,
    onFabClick: () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    var expanded by rememberSaveable(showFab, menuEnabled) { mutableStateOf(false) }
    val visibility = remember(showFab, menuEnabled) { MutableTransitionState(expanded) }
    visibility.targetState = expanded
    val menuActive = expanded || visibility.currentState || !visibility.isIdle
    val rotation by animateFloatAsState(if (expanded) 45f else 0f, label = "fabRotation")
    BackHandler(enabled = menuActive) { expanded = false }
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = if (menuActive) Modifier.clearAndSetSemantics {} else Modifier,
            topBar = topBar,
            // Резервируем место над кнопкой для Snackbar.
            floatingActionButton = { Spacer(Modifier.size(56.dp)) },
            snackbarHost = snackbarHost,
            content = content,
        )
        if (!showFab) return@Box
        if (menuActive) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .clearAndSetSemantics {}
                    .clickable(interactionSource = null, indication = null) { expanded = false },
            )
        }
        Box(
            modifier = Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(16.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            if (menuEnabled) {
                AnimatedVisibility(
                    visibleState = visibility,
                    modifier = Modifier.padding(bottom = 68.dp),
                    enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState(), reverseScrolling = true),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        actions(
                            ExpandableFabMenuScope(
                                isExpanded = { expanded },
                                collapse = { expanded = false },
                            ),
                        )
                    }
                }
            }
            FloatingActionButton(
                onClick = {
                    if (!menuEnabled) {
                        onFabClick()
                    } else if (expanded || visibility.isIdle) {
                        expanded = !expanded
                    }
                },
                shape = CircleShape,
            ) {
                Icon(
                    fabIcon,
                    contentDescription = fabContentDescription(expanded),
                    modifier = Modifier.rotate(rotation),
                )
            }
        }
    }
}

/** Пункт раскрытого меню FAB: подпись и круглая иконка цвета [color] на surfaceContainerHigh. */
@Composable
fun FabMenuItem(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = color,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .weight(1f, fill = false)
                .background(surface, CircleShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
        Icon(
            icon,
            contentDescription = null,
            tint = color,
            modifier = Modifier
                .size(40.dp)
                .background(surface, CircleShape)
                .padding(8.dp),
        )
    }
}

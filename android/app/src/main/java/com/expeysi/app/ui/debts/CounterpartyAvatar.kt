package com.expeysi.app.ui.debts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.expeysi.app.data.db.CounterpartyEntity

/** Размер аватара контрагента в строке списка долгов. */
private val avatarSize = 44.dp

/**
 * Аватар контрагента: инициалы на детерминированном контейнерном цвете
 * (одинаковом для одного контрагента во всех списках).
 */
@Composable
fun CounterpartyAvatar(counterparty: CounterpartyEntity) {
    val colors = MaterialTheme.colorScheme
    val (container, foreground) = when (Math.floorMod(counterparty.id.hashCode(), 3)) {
        0 -> colors.primaryContainer to colors.onPrimaryContainer
        1 -> colors.secondaryContainer to colors.onSecondaryContainer
        else -> colors.tertiaryContainer to colors.onTertiaryContainer
    }
    val initials = counterpartyInitials(counterparty.name)
    Box(
        modifier = Modifier.size(avatarSize).background(container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (initials.isEmpty()) {
            Icon(
                Icons.Filled.Person,
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.labelLarge,
                color = foreground,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

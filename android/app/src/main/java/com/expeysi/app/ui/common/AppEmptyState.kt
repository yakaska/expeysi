package com.expeysi.app.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Родитель управляет прокруткой и решает, когда данные уже загружены. */
@Composable
internal fun AppEmptyState(
    @DrawableRes illustration: Int,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    addAction: Boolean = false,
    compact: Boolean = false,
    horizontal: Boolean = false,
) {
    @Composable
    fun Details() {
        val alignment = if (horizontal) TextAlign.Start else TextAlign.Center
        Text(
            text = title,
            style = if (compact || horizontal) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = alignment,
        )
        if (body != null) {
            Spacer(Modifier.height(if (horizontal) 4.dp else 6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = alignment,
            )
        }
        if (onAction != null && actionLabel != null) {
            Spacer(Modifier.height(if (compact) 12.dp else 20.dp))
            Button(onClick = onAction) {
                if (addAction) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(actionLabel, textAlign = TextAlign.Center)
            }
        }
    }

    val bitmap = ImageBitmap.imageResource(illustration)
    if (horizontal) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(bitmap, contentDescription = null, modifier = Modifier.size(64.dp), filterQuality = FilterQuality.None)
            Column(Modifier.weight(1f)) { Details() }
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (compact) 12.dp else 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier.size(if (compact) 80.dp else 136.dp),
                filterQuality = FilterQuality.None,
            )
            Spacer(Modifier.height(if (compact) 8.dp else 16.dp))
            Details()
        }
    }
}

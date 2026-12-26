package com.expeysi.app.ui.fab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.expeysi.app.ui.theme.ExpeysiTheme

private val previewActions = listOf(
    ExpeysiFabAction("new_debt", "Новый долг", Icons.Filled.Handshake, accent = ExpeysiFabAccent.Tertiary, onClick = {}),
    ExpeysiFabAction("transfer", "Перевод", Icons.Filled.SwapHoriz, accent = ExpeysiFabAccent.Primary, onClick = {}),
    ExpeysiFabAction("income", "Доход", Icons.Filled.Payments, accent = ExpeysiFabAccent.Income, onClick = {}),
    ExpeysiFabAction("expense", "Расход", Icons.Filled.ReceiptLong, accent = ExpeysiFabAccent.Expense, onClick = {}),
)

@Composable
private fun ExpeysiFabPreview(
    expanded: Boolean,
    dark: Boolean,
    arrow: Boolean = false,
    extendedLabel: String? = null,
    actions: List<ExpeysiFabAction> = previewActions,
) {
    ExpeysiTheme(darkTheme = dark) {
        val state = remember(expanded) {
            ExpeysiFabState(initialExpanded = expanded)
        }
        val listState = rememberLazyListState()
        val scrollState = remember(listState, arrow) {
            if (arrow) {
                ExpeysiFabScrollState(
                    listState = listState,
                    policy = FabScrollPolicy(56f, 24f).apply {
                        setViewport(1_000)
                        onScroll(1_200f)
                    },
                )
            } else {
                null
            }
        }
        ExpeysiFabHost(
            state = state,
            actions = actions,
            scrollState = scrollState,
            collapsedContentDescription = "Добавить операцию",
            extendedLabel = extendedLabel,
            resetExpandedOnStart = false,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(24.dp),
            ) {
                Text("Preview content", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Preview(name = "FAB collapsed", widthDp = 393, heightDp = 852)
@Composable
private fun FabCollapsedPreview() {
    ExpeysiFabPreview(expanded = false, dark = false)
}

@Preview(name = "Speed Dial expanded light", widthDp = 393, heightDp = 852)
@Composable
private fun SpeedDialExpandedLightPreview() {
    ExpeysiFabPreview(expanded = true, dark = false)
}

@Preview(name = "Speed Dial expanded dark", widthDp = 393, heightDp = 852)
@Composable
private fun SpeedDialExpandedDarkPreview() {
    ExpeysiFabPreview(expanded = true, dark = true)
}

@Preview(name = "Speed Dial narrow large font", widthDp = 320, heightDp = 640, fontScale = 1.6f)
@Composable
private fun SpeedDialNarrowLargePreview() {
    ExpeysiFabPreview(expanded = true, dark = false)
}

@Preview(name = "Extended FAB collapsed", widthDp = 393, heightDp = 300)
@Composable
private fun ExtendedFabCollapsedPreview() {
    ExpeysiFabPreview(
        expanded = false,
        dark = false,
        extendedLabel = "Новый долг",
        actions = listOf(
            ExpeysiFabAction("new_debt", "Новый долг", Icons.Filled.Add, onClick = {}),
        ),
    )
}

@Preview(name = "Scroll to top light", widthDp = 393, heightDp = 300)
@Composable
private fun ScrollToTopLightPreview() {
    ExpeysiFabPreview(expanded = false, dark = false, arrow = true)
}

@Preview(name = "Scroll to top dark", widthDp = 393, heightDp = 300, uiMode = 0x20)
@Composable
private fun ScrollToTopDarkPreview() {
    ExpeysiFabPreview(expanded = false, dark = true, arrow = true)
}

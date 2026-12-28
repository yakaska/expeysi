package com.expeysi.app.ui.ledger

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.Dp
import com.expeysi.app.ui.theme.ExpeysiSpacing

internal fun ledgerListPadding(bottom: Dp = ExpeysiSpacing.ScreenBottom): PaddingValues =
    PaddingValues(
        start = ExpeysiSpacing.ScreenHorizontal,
        top = ExpeysiSpacing.ScreenTop,
        end = ExpeysiSpacing.ScreenHorizontal,
        bottom = bottom,
    )

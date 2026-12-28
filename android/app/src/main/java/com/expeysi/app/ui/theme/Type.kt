package com.expeysi.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.expeysi.app.R

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private fun interStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    letterSpacing: Float = 0f,
) = TextStyle(
    fontFamily = InterFontFamily,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = letterSpacing.sp,
)

val ExpeysiTypography = Typography(
    displayLarge = interStyle(40, 48, FontWeight.Bold, -1.0f),
    displayMedium = interStyle(36, 44, FontWeight.Bold, -0.8f),
    displaySmall = interStyle(32, 40, FontWeight.SemiBold, -0.6f),
    headlineLarge = interStyle(28, 36, FontWeight.SemiBold, -0.5f),
    headlineMedium = interStyle(24, 32, FontWeight.SemiBold, -0.4f),
    headlineSmall = interStyle(22, 28, FontWeight.SemiBold, -0.3f),
    titleLarge = interStyle(20, 26, FontWeight.SemiBold, -0.3f),
    titleMedium = interStyle(16, 22, FontWeight.SemiBold, -0.2f),
    titleSmall = interStyle(14, 20, FontWeight.SemiBold),
    bodyLarge = interStyle(16, 24, FontWeight.Normal),
    bodyMedium = interStyle(14, 20, FontWeight.Normal),
    bodySmall = interStyle(12, 16, FontWeight.Normal, 0.1f),
    labelLarge = interStyle(14, 20, FontWeight.Medium),
    labelMedium = interStyle(12, 16, FontWeight.Medium, 0.1f),
    labelSmall = interStyle(11, 16, FontWeight.Medium, 0.2f),
)

object ExpeysiTextStyles {
    /** Название строки операции: bodyLarge с Medium, как требует иерархия главной. */
    val operationTitle = ExpeysiTypography.bodyLarge.copy(fontWeight = FontWeight.Medium)
}

/**
 * Семантические стили для денежных сумм. В отличие от общей шкалы,
 * всегда включают табличные цифры (tnum), чтобы разряды не «прыгали».
 */
object ExpeysiFinanceTypography {
    val balanceLarge = financeStyle(32, 40, FontWeight.SemiBold)
    val balanceMedium = financeStyle(24, 32, FontWeight.SemiBold)
    val amountLarge = financeStyle(20, 26, FontWeight.SemiBold)
    val amountMedium = financeStyle(16, 22, FontWeight.SemiBold)
    val amountSmall = financeStyle(14, 20, FontWeight.Medium)
    val amountInput = financeStyle(36, 44, FontWeight.SemiBold)

    private fun financeStyle(size: Int, lineHeight: Int, weight: FontWeight) = TextStyle(
        fontFamily = InterFontFamily,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        fontWeight = weight,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
    )
}

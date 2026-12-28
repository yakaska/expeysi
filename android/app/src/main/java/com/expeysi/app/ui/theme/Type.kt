package com.expeysi.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.expeysi.app.R
import com.expeysi.app.data.FontChoice

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val ManropeFontFamily = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
)

val GolosTextFontFamily = FontFamily(
    Font(R.font.golos_regular, FontWeight.Normal),
    Font(R.font.golos_medium, FontWeight.Medium),
    Font(R.font.golos_semibold, FontWeight.SemiBold),
    Font(R.font.golos_bold, FontWeight.Bold),
)

fun expeysiFontFamily(choice: FontChoice): FontFamily = when (choice) {
    FontChoice.MANROPE -> ManropeFontFamily
    FontChoice.INTER -> InterFontFamily
    FontChoice.GOLOS -> GolosTextFontFamily
}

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

private fun manropeStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    letterSpacing: Float = 0f,
) = TextStyle(
    fontFamily = ManropeFontFamily,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = letterSpacing.sp,
)

private fun golosStyle(
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    letterSpacing: Float = 0f,
) = TextStyle(
    fontFamily = GolosTextFontFamily,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = letterSpacing.sp,
)

/** Исходная шкала Inter: сохраняем её без изменений для переключателя гарнитуры. */
private val InterTypography = Typography(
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

/**
 * Шкала Manrope построена под её более открытые метрики: заголовки экранов
 * выразительнее, основной текст набран Medium, а второстепенный — Regular.
 */
private val ManropeTypography = Typography(
    displayLarge = manropeStyle(40, 48, FontWeight.Bold, -1.0f),
    displayMedium = manropeStyle(36, 44, FontWeight.Bold, -0.8f),
    displaySmall = manropeStyle(32, 40, FontWeight.Bold, -0.6f),
    headlineLarge = manropeStyle(28, 36, FontWeight.Bold, -0.5f),
    headlineMedium = manropeStyle(24, 32, FontWeight.Bold, -0.4f),
    headlineSmall = manropeStyle(18, 26, FontWeight.SemiBold, -0.2f),
    // 22sp — предел, при котором длинное имя книги в TopAppBar ещё помещается
    // рядом с обычными действиями; для отдельных заголовков экрана это также
    // сохраняет компактность по сравнению с крупными финансовыми показателями.
    titleLarge = manropeStyle(22, 28, FontWeight.Bold, -0.3f),
    titleMedium = manropeStyle(16, 22, FontWeight.SemiBold, -0.2f),
    titleSmall = manropeStyle(14, 20, FontWeight.SemiBold),
    bodyLarge = manropeStyle(15, 22, FontWeight.Medium),
    bodyMedium = manropeStyle(14, 20, FontWeight.Normal),
    bodySmall = manropeStyle(12, 16, FontWeight.Normal, 0.1f),
    labelLarge = manropeStyle(14, 20, FontWeight.SemiBold),
    labelMedium = manropeStyle(12, 16, FontWeight.Medium, 0.1f),
    labelSmall = manropeStyle(11, 16, FontWeight.Normal, 0.2f),
)

/**
 * Golos Text любит естественные интервалы: основная шкала без отрицательного
 * letterSpacing, а небольшое сжатие оставлено только самым крупным суммам.
 */
private val GolosTypography = Typography(
    displayLarge = golosStyle(40, 48, FontWeight.SemiBold),
    displayMedium = golosStyle(36, 44, FontWeight.SemiBold),
    displaySmall = golosStyle(32, 38, FontWeight.SemiBold, -0.2f),
    headlineLarge = golosStyle(28, 36, FontWeight.SemiBold),
    headlineMedium = golosStyle(24, 32, FontWeight.SemiBold),
    headlineSmall = golosStyle(18, 24, FontWeight.SemiBold),
    // 22sp сохраняет заголовок экрана компактным и позволяет длинному имени
    // книги в TopAppBar поместиться рядом с действиями.
    titleLarge = golosStyle(22, 28, FontWeight.SemiBold),
    titleMedium = golosStyle(16, 22, FontWeight.SemiBold),
    titleSmall = golosStyle(14, 20, FontWeight.SemiBold),
    bodyLarge = golosStyle(14, 20, FontWeight.Normal),
    bodyMedium = golosStyle(13, 18, FontWeight.Normal),
    bodySmall = golosStyle(12, 16, FontWeight.Normal),
    labelLarge = golosStyle(14, 20, FontWeight.Medium),
    labelMedium = golosStyle(12, 16, FontWeight.Medium),
    labelSmall = golosStyle(12, 16, FontWeight.Normal),
)

fun expeysiTypography(choice: FontChoice): Typography = when (choice) {
    FontChoice.MANROPE -> ManropeTypography
    FontChoice.INTER -> InterTypography
    FontChoice.GOLOS -> GolosTypography
}

@Immutable
data class ExpeysiFinanceTextStyles(
    val balanceLarge: TextStyle,
    val balanceMedium: TextStyle,
    val amountLarge: TextStyle,
    val amountMedium: TextStyle,
    val amountSmall: TextStyle,
    val amountInput: TextStyle,
)

@Immutable
data class ExpeysiTextStyleTokens(
    val finance: ExpeysiFinanceTextStyles,
    val operationTitle: TextStyle,
    val chipLabel: TextStyle,
)

private fun financeStyle(
    family: FontFamily,
    size: Int,
    lineHeight: Int,
    weight: FontWeight,
    letterSpacing: Float = 0f,
) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    fontWeight = weight,
    letterSpacing = letterSpacing.sp,
    fontFeatureSettings = "tnum",
)

private fun expeysiFinanceTypographies(choice: FontChoice): ExpeysiFinanceTextStyles {
    val family = expeysiFontFamily(choice)
    return when (choice) {
        FontChoice.INTER -> ExpeysiFinanceTextStyles(
            balanceLarge = financeStyle(family, 32, 40, FontWeight.SemiBold),
            balanceMedium = financeStyle(family, 24, 32, FontWeight.SemiBold),
            amountLarge = financeStyle(family, 20, 26, FontWeight.SemiBold),
            amountMedium = financeStyle(family, 16, 22, FontWeight.SemiBold),
            amountSmall = financeStyle(family, 14, 20, FontWeight.Medium),
            amountInput = financeStyle(family, 36, 44, FontWeight.SemiBold),
        )

        FontChoice.MANROPE -> ExpeysiFinanceTextStyles(
            balanceLarge = financeStyle(family, 32, 40, FontWeight.Bold, -0.6f),
            balanceMedium = financeStyle(family, 26, 34, FontWeight.Bold, -0.4f),
            amountLarge = financeStyle(family, 20, 26, FontWeight.SemiBold, -0.2f),
            amountMedium = financeStyle(family, 16, 22, FontWeight.SemiBold, -0.2f),
            amountSmall = financeStyle(family, 14, 20, FontWeight.Medium),
            amountInput = financeStyle(family, 36, 44, FontWeight.Bold, -0.6f),
        )

        FontChoice.GOLOS -> ExpeysiFinanceTextStyles(
            balanceLarge = financeStyle(family, 32, 38, FontWeight.SemiBold, -0.2f),
            balanceMedium = financeStyle(family, 26, 32, FontWeight.SemiBold, -0.2f),
            amountLarge = financeStyle(family, 20, 26, FontWeight.SemiBold),
            amountMedium = financeStyle(family, 16, 22, FontWeight.SemiBold),
            amountSmall = financeStyle(family, 14, 20, FontWeight.Medium),
            amountInput = financeStyle(family, 36, 44, FontWeight.SemiBold),
        )
    }
}

internal fun expeysiTextStyleTokens(choice: FontChoice): ExpeysiTextStyleTokens {
    val typography = expeysiTypography(choice)
    return ExpeysiTextStyleTokens(
        finance = expeysiFinanceTypographies(choice),
        operationTitle = when (choice) {
            FontChoice.GOLOS -> typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            else -> typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
        },
        // У Inter сохраняем прежний вид компактных селекторов, у Manrope — более лёгкие chips.
        chipLabel = when (choice) {
            FontChoice.INTER -> typography.labelLarge
            FontChoice.MANROPE -> typography.labelMedium.copy(fontSize = 13.sp, lineHeight = 18.sp)
            FontChoice.GOLOS -> typography.labelMedium.copy(fontSize = 13.sp, lineHeight = 18.sp)
        },
    )
}

internal val LocalExpeysiTextStyleTokens = staticCompositionLocalOf {
    expeysiTextStyleTokens(FontChoice.MANROPE)
}

/** Название строки операции: bodyLarge с Medium, как требует иерархия главной. */
object ExpeysiTextStyles {
    val operationTitle: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalExpeysiTextStyleTokens.current.operationTitle

    val chipLabel: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalExpeysiTextStyleTokens.current.chipLabel
}

/**
 * Семантические стили для денежных сумм. В отличие от общей шкалы,
 * всегда включают табличные цифры (tnum), чтобы разряды не «прыгали».
 */
object ExpeysiFinanceTypography {
    val balanceLarge: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalExpeysiTextStyleTokens.current.finance.balanceLarge

    val balanceMedium: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalExpeysiTextStyleTokens.current.finance.balanceMedium

    val amountLarge: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalExpeysiTextStyleTokens.current.finance.amountLarge

    val amountMedium: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalExpeysiTextStyleTokens.current.finance.amountMedium

    val amountSmall: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalExpeysiTextStyleTokens.current.finance.amountSmall

    val amountInput: TextStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalExpeysiTextStyleTokens.current.finance.amountInput
}

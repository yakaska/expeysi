package com.expeysi.app.ui.ledger

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.expeysi.app.R
import com.expeysi.app.data.ledger.AccountSummary
import com.expeysi.app.data.ledger.CategorySummary
import com.expeysi.app.data.ledger.DebtSummary
import com.expeysi.app.data.ledger.PartySummary
import com.expeysi.app.ui.common.UiText
import com.expeysi.app.ui.theme.ExpeysiTheme
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

private val rpAnnaId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002001")
private val rpLongPartyId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002002")
private val rpCardId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002011")
private val rpCashId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002012")
private val rpExpenseCategoryId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002021")
private val rpIncomeCategoryId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002022")
private val rpKitchenId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002031")
private val rpCottageId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002032")
private val rpLunchId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002033")
private val rpRentId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002034")
private val rpTripId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002035")
private val rpLargeDebtId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002036")
private val rpUnnamedDebtId: UUID = UUID.fromString("00000000-0000-0000-0000-000000002037")
private val rpLongDebt1Id: UUID = UUID.fromString("00000000-0000-0000-0000-000000002041")
private val rpLongDebt2Id: UUID = UUID.fromString("00000000-0000-0000-0000-000000002042")
private val rpLongDebt3Id: UUID = UUID.fromString("00000000-0000-0000-0000-000000002043")

private val rpOpenedAt: Long = LocalDate.of(2026, 1, 10)
    .atStartOfDay(ZoneId.systemDefault())
    .toInstant()
    .toEpochMilli()

private val rpAnna = PartySummary(rpAnnaId, "Анна Петрова", "PERSON", "", false)
private val rpLongParty = PartySummary(
    id = rpLongPartyId,
    name = "Константин Александрович Воронцов-Свиридов",
    type = "PERSON",
    note = "",
    archived = false,
)
private val rpCard = AccountSummary(
    id = rpCardId,
    name = "Карта",
    currency = "RUB",
    iconKey = "credit_card",
    colorKey = "blue",
    archived = false,
    balanceMinor = 12_500_000L,
    used = true,
)
private val rpCash = AccountSummary(
    id = rpCashId,
    name = "Наличные",
    currency = "RUB",
    iconKey = "payments",
    colorKey = "green",
    archived = false,
    balanceMinor = 4_500_000L,
    used = true,
)
private val rpLongCard = rpCard.copy(name = "Карта для ежедневных расходов и крупных покупок")
private val rpLongCash = rpCash.copy(name = "Наличные в кошельке")
private val rpAccounts = listOf(rpCard, rpCash)
private val rpLongAccounts = listOf(rpLongCard, rpLongCash)
private val rpCategories = listOf(
    CategorySummary(
        id = rpExpenseCategoryId,
        name = "Продукты",
        direction = Direction.EXPENSE,
        role = CategoryRole.NONE,
        iconKey = "shopping_cart",
        colorKey = "orange",
        archived = false,
        used = true,
    ),
    CategorySummary(
        id = rpIncomeCategoryId,
        name = "Возврат долга",
        direction = Direction.INCOME,
        role = CategoryRole.NONE,
        iconKey = "payments",
        colorKey = "green",
        archived = false,
        used = true,
    ),
)

private fun rpDebt(
    id: UUID,
    partyId: UUID = rpAnnaId,
    side: DebtSide,
    balanceMinor: Long,
    title: String,
    currency: String = "RUB",
    openingDate: Long = rpOpenedAt,
): DebtSummary = DebtSummary(
    id = id,
    partyId = partyId,
    currency = currency,
    originalSide = side,
    title = title,
    dueDate = null,
    note = "",
    balanceMinor = if (side == DebtSide.RECEIVABLE) balanceMinor else -balanceMinor,
    partial = false,
    overdue = false,
    closed = false,
    currentSide = side,
    openingDate = openingDate,
)

private val rpKitchen = rpDebt(
    id = rpKitchenId,
    side = DebtSide.RECEIVABLE,
    balanceMinor = 125_000_000L,
    title = "Ремонт кухни",
)
private val rpCottage = rpDebt(
    id = rpCottageId,
    side = DebtSide.RECEIVABLE,
    balanceMinor = 48_000_000L,
    title = "Поездка на дачу",
    openingDate = rpOpenedAt + 1_000L,
)
private val rpLunch = rpDebt(
    id = rpLunchId,
    side = DebtSide.RECEIVABLE,
    balanceMinor = 13_500_000L,
    title = "Обед в кафе",
    openingDate = rpOpenedAt + 2_000L,
)
private val rpSingleDebts = listOf(rpKitchen)
private val rpMultiDebts = listOf(rpKitchen, rpCottage, rpLunch)
private val rpRent = rpDebt(
    id = rpRentId,
    side = DebtSide.PAYABLE,
    balanceMinor = 85_000_000L,
    title = "Аренда квартиры",
)
private val rpRentDebts = listOf(rpRent)
private val rpTrip = rpDebt(
    id = rpTripId,
    side = DebtSide.RECEIVABLE,
    balanceMinor = 2_500_000L,
    title = "Поездка в Казань",
    currency = "USD",
)
private val rpTripDebts = listOf(rpTrip)
private val rpLargeAmountMinor = 123_456_789_012_345L
private val rpLargeDebt = rpDebt(
    id = rpLargeDebtId,
    side = DebtSide.RECEIVABLE,
    balanceMinor = rpLargeAmountMinor,
    title = "Крупный ремонт",
    openingDate = rpOpenedAt + 3_000L,
)
private val rpLargeDebts = listOf(rpLargeDebt)
private val rpUnnamedDebt = rpDebt(
    id = rpUnnamedDebtId,
    side = DebtSide.RECEIVABLE,
    balanceMinor = 125_000_000L,
    title = "",
)
private val rpUnnamedDebts = listOf(rpUnnamedDebt)
private val rpLongDebts = listOf(
    rpDebt(
        id = rpLongDebt1Id,
        partyId = rpLongPartyId,
        side = DebtSide.RECEIVABLE,
        balanceMinor = 125_000_000L,
        title = "Ремонт кухни и покупка новой техники",
    ),
    rpDebt(
        id = rpLongDebt2Id,
        partyId = rpLongPartyId,
        side = DebtSide.RECEIVABLE,
        balanceMinor = 48_000_000L,
        title = "Поездка на дачу вместе с друзьями и аренда домика",
        openingDate = rpOpenedAt + 1_000L,
    ),
    rpDebt(
        id = rpLongDebt3Id,
        partyId = rpLongPartyId,
        side = DebtSide.RECEIVABLE,
        balanceMinor = 13_500_000L,
        title = "",
        openingDate = rpOpenedAt + 2_000L,
    ),
)

private val rpSingleFullPaymentText = formatMoneyField(125_000_000L)
private val rpSingleFullShares = mapOf(rpKitchenId.toString() to formatMoneyField(125_000_000L))
private val rpSinglePartialPaymentText = formatMoneyField(50_000_000L)
private val rpSinglePartialShares = mapOf(rpKitchenId.toString() to formatMoneyField(50_000_000L))
private val rpUnnamedFullPaymentText = formatMoneyField(125_000_000L)
private val rpUnnamedFullShares = mapOf(rpUnnamedDebtId.toString() to formatMoneyField(125_000_000L))
private val rpUnnamedPartialPaymentText = formatMoneyField(50_000_000L)
private val rpUnnamedPartialShares = mapOf(rpUnnamedDebtId.toString() to formatMoneyField(50_000_000L))
private val rpMultiPaymentText = formatMoneyField(150_000_000L)
private val rpMultiShares = mapOf(
    rpKitchenId.toString() to formatMoneyField(125_000_000L),
    rpCottageId.toString() to formatMoneyField(25_000_000L),
)
private val rpMultiSelectedIds = setOf(rpKitchenId.toString(), rpCottageId.toString())
private val rpOneSelectedPaymentText = formatMoneyField(50_000_000L)
private val rpOneSelectedShares = mapOf(rpKitchenId.toString() to formatMoneyField(50_000_000L))
private val rpOneSelectedIds = setOf(rpKitchenId.toString())
private val rpLongPaymentText = formatMoneyField(150_000_000L)
private val rpLongShares = mapOf(
    rpLongDebt1Id.toString() to formatMoneyField(125_000_000L),
    rpLongDebt2Id.toString() to formatMoneyField(25_000_000L),
)
private val rpLongSelectedIds = setOf(rpLongDebt1Id.toString(), rpLongDebt2Id.toString())
private val rpLargePaymentText = formatMoneyField(rpLargeAmountMinor)
private val rpLargeShares = mapOf(rpLargeDebtId.toString() to formatMoneyField(rpLargeAmountMinor))

@Composable
private fun RepaymentPreview(
    debt: DebtSummary,
    debts: List<DebtSummary>,
    accounts: List<AccountSummary> = rpAccounts,
    party: PartySummary? = rpAnna,
    categories: List<CategorySummary> = rpCategories,
    busy: Boolean = false,
    error: UiText? = null,
    dark: Boolean = false,
    initiallyPaymentText: String = "",
    initiallyCreditText: String? = null,
    initiallyShareTexts: Map<String, String> = emptyMap(),
    initiallySelectedDebtIds: Set<String>? = null,
    initiallySurplusMode: Boolean = false,
    initiallyNote: String = "",
    initiallyNoteOpen: Boolean = false,
    initiallyEditingShareId: String? = null,
    initiallyAmountEditing: Boolean = false,
    initiallyLocalErrorRes: Int? = null,
) {
    ExpeysiTheme(darkTheme = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            RepaymentFormScreen(
                debt = debt,
                party = party,
                debts = debts,
                accounts = accounts,
                categories = categories,
                busy = busy,
                error = error,
                onBack = {},
                onClearError = {},
                onSave = { _, _, _, _, _, _ -> },
                initiallyPaymentText = initiallyPaymentText,
                initiallyCreditText = initiallyCreditText,
                initiallyShareTexts = initiallyShareTexts,
                initiallySelectedDebtIds = initiallySelectedDebtIds,
                initiallySurplusMode = initiallySurplusMode,
                initiallyNote = initiallyNote,
                initiallyNoteOpen = initiallyNoteOpen,
                initiallyEditingShareId = initiallyEditingShareId,
                initiallyAmountEditing = initiallyAmountEditing,
                initiallyLocalErrorRes = initiallyLocalErrorRes,
            )
        }
    }
}

@Preview(
    name = "Repayment · empty amount, incoming · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentEmptyAmountLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
    )
}

@Preview(
    name = "Repayment · incoming, paid in full · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentSingleFullLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        initiallyPaymentText = rpSingleFullPaymentText,
        initiallyShareTexts = rpSingleFullShares,
    )
}

@Preview(
    name = "Repayment · incoming, partial · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentSinglePartialLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        initiallyPaymentText = rpSinglePartialPaymentText,
        initiallyShareTexts = rpSinglePartialShares,
    )
}

@Preview(
    name = "Repayment · unnamed single, empty amount · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentUnnamedSingleEmptyLightPreview() {
    RepaymentPreview(
        debt = rpUnnamedDebt,
        debts = rpUnnamedDebts,
    )
}

@Preview(
    name = "Repayment · unnamed single, partial · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentUnnamedSinglePartialLightPreview() {
    RepaymentPreview(
        debt = rpUnnamedDebt,
        debts = rpUnnamedDebts,
        initiallyPaymentText = rpUnnamedPartialPaymentText,
        initiallyShareTexts = rpUnnamedPartialShares,
    )
}

@Preview(
    name = "Repayment · unnamed single, paid in full · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentUnnamedSingleFullLightPreview() {
    RepaymentPreview(
        debt = rpUnnamedDebt,
        debts = rpUnnamedDebts,
        initiallyPaymentText = rpUnnamedFullPaymentText,
        initiallyShareTexts = rpUnnamedFullShares,
    )
}

@Preview(
    name = "Repayment · several debts, 2 of 3 · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1120,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentMultipleLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpMultiDebts,
        initiallyPaymentText = rpMultiPaymentText,
        initiallyShareTexts = rpMultiShares,
        initiallySelectedDebtIds = rpMultiSelectedIds,
    )
}

@Preview(
    name = "Repayment · several debts, none selected · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1120,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentNoneSelectedLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpMultiDebts,
        initiallySelectedDebtIds = emptySet(),
    )
}

@Preview(
    name = "Repayment · one debt of several selected · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1120,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentOneSelectedOfSeveralLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpMultiDebts,
        initiallyPaymentText = rpOneSelectedPaymentText,
        initiallyShareTexts = rpOneSelectedShares,
        initiallySelectedDebtIds = rpOneSelectedIds,
    )
}

@Preview(
    name = "Repayment · manual share editing · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1220,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentManualShareLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpMultiDebts,
        initiallyPaymentText = rpMultiPaymentText,
        initiallyShareTexts = rpMultiShares,
        initiallySelectedDebtIds = rpMultiSelectedIds,
        initiallyEditingShareId = rpCottageId.toString(),
    )
}

@Preview(
    name = "Repayment · outgoing · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentOutgoingLightPreview() {
    RepaymentPreview(
        debt = rpRent,
        debts = rpRentDebts,
        initiallyPaymentText = formatMoneyField(30_000_000L),
        initiallyShareTexts = mapOf(rpRentId.toString() to formatMoneyField(30_000_000L)),
    )
}

@Preview(
    name = "Repayment · long amount · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentLongAmountLightPreview() {
    RepaymentPreview(
        debt = rpLargeDebt,
        debts = rpLargeDebts,
        initiallyPaymentText = rpLargePaymentText,
        initiallyShareTexts = rpLargeShares,
    )
}

@Preview(
    name = "Repayment · amount editing · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentAmountEditingLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        initiallyPaymentText = rpSinglePartialPaymentText,
        initiallyShareTexts = rpSinglePartialShares,
        initiallyAmountEditing = true,
    )
}

@Preview(
    name = "Repayment · comment expanded · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1280,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentCommentExpandedLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpMultiDebts,
        initiallyPaymentText = rpMultiPaymentText,
        initiallyShareTexts = rpMultiShares,
        initiallySelectedDebtIds = rpMultiSelectedIds,
        initiallyNote = "Вторая часть за ремонт: после покупки смесителя и плитки. Верну после зарплаты.",
        initiallyNoteOpen = true,
    )
}

@Preview(
    name = "Repayment · filled comment, collapsed · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentCommentFilledLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        initiallyPaymentText = rpSinglePartialPaymentText,
        initiallyShareTexts = rpSinglePartialShares,
        initiallyNote = "Вторая часть за ремонт: после покупки смесителя и плитки.",
    )
}

@Preview(
    name = "Repayment · validation error · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentValidationErrorLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        initiallyLocalErrorRes = R.string.repayment_error_payment,
    )
}

@Preview(
    name = "Repayment · several debts · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1120,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun RepaymentMultipleDarkPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpMultiDebts,
        dark = true,
        initiallyPaymentText = rpMultiPaymentText,
        initiallyShareTexts = rpMultiShares,
        initiallySelectedDebtIds = rpMultiSelectedIds,
    )
}

@Preview(
    name = "Repayment · compact 320dp · light · 1.3×",
    showBackground = true,
    widthDp = 320,
    heightDp = 1240,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentCompactLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpMultiDebts,
        initiallyPaymentText = rpMultiPaymentText,
        initiallyShareTexts = rpMultiShares,
        initiallySelectedDebtIds = rpMultiSelectedIds,
    )
}

@Preview(
    name = "Repayment · long names · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1220,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentLongNamesLightPreview() {
    RepaymentPreview(
        debt = rpLongDebts[0],
        debts = rpLongDebts,
        accounts = rpLongAccounts,
        party = rpLongParty,
        initiallyPaymentText = rpLongPaymentText,
        initiallyShareTexts = rpLongShares,
        initiallySelectedDebtIds = rpLongSelectedIds,
    )
}

@Preview(
    name = "Repayment · cross-currency · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1200,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentCrossCurrencyLightPreview() {
    RepaymentPreview(
        debt = rpTrip,
        debts = rpTripDebts,
        initiallyPaymentText = formatMoneyField(12_000_000L),
        initiallyCreditText = formatMoneyField(1_500_000L),
    )
}

@Preview(
    name = "Repayment · saving · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1000,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun RepaymentSavingDarkPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        busy = true,
        dark = true,
        initiallyPaymentText = rpSinglePartialPaymentText,
        initiallyShareTexts = rpSinglePartialShares,
    )
}

@Preview(
    name = "Repayment · no accounts · dark · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 980,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun RepaymentNoAccountsDarkPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        accounts = emptyList(),
        error = UiText.Res(R.string.operation_need_account),
        dark = true,
        initiallyCreditText = "",
    )
}

@Preview(
    name = "Repayment · overpayment, counter-debt · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1180,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentOverpayLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        initiallyPaymentText = formatMoneyField(200_000_000L),
        initiallyShareTexts = rpSingleFullShares,
    )
}

@Preview(
    name = "Repayment · overpayment, income category · light · 1.3×",
    showBackground = true,
    widthDp = 360,
    heightDp = 1280,
    fontScale = 1.3f,
    locale = "ru",
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Composable
private fun RepaymentSurplusLightPreview() {
    RepaymentPreview(
        debt = rpKitchen,
        debts = rpSingleDebts,
        initiallyPaymentText = formatMoneyField(200_000_000L),
        initiallyShareTexts = rpSingleFullShares,
        initiallySurplusMode = true,
    )
}

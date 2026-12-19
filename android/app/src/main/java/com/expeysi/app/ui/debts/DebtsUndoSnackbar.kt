package com.expeysi.app.ui.debts

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import com.expeysi.app.ui.common.AmountFormat
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Длительность снекбара отмены: около 5 секунд, как у обычного снекбара. */
private const val UNDO_TIMEOUT_MS = 5_000L

/**
 * Единый снекбар отмены долгового события: экран контрагента и хост
 * MainActivity показывают события через него, без дублей логики — строки
 * берутся из [messageRes], закрытие дополнительно называет сумму, кнопка
 * действия «Отменить» общая.
 *
 * Закрытие ([DebtUndoEvent.Closed]) показывает «Долг в размере… закрыт»:
 * сумма и валюта — точные значения из момента закрытия (сами в событии),
 * формат — [AmountFormat.withCurrency] с неразрывными группами разрядов и
 * неразрывной связью суммы со знаком валюты; строка резолвится по локали
 * приложения, как и остальные сообщения. Символ валюты берётся из
 * [currencySymbols]; без символа — код валюты, как и на остальных экранах.
 *
 * Осязание: на появление закрытия и на тап «Отменить» — ровно по одному
 * отклику LongPress на событие: повторов нет (эффект живёт на одно событие).
 *
 * Плашка только с действием «Отменить», без крестика: прячется сама по
 * тайм-ауту [undoSnackbarTimeoutMs] — около [UNDO_TIMEOUT_MS], а с API 29
 * увеличенный рекомендованным системой таймаутом доступности для управления
 * и текста (настройка «Время для действий»), чтобы TalkBack-пользователи
 * успели добраться до кнопки. Само прерывание по тайм-ауту снимает плашку —
 * [SnackbarHostState] документированно убирает снекбар при отмене
 * вызывающего корутины, а Mutex сериализует показы: очередь — событие ждёт
 * либо новое заменяет текущее — не теряется. Результат сохраняется: тап по
 * «Отменить» до тайм-аута применяет [onUndo] — отменяет ровно то действие,
 * о котором событие (поздние правки записи отсечёт проверка в модели).
 * Любое завершение, включая тайм-аут, снимает событие с учёта [onConsume].
 */
@Composable
fun DebtsUndoSnackbarEffect(
    debtEvent: DebtUndoEvent?,
    snackbarHostState: SnackbarHostState,
    currencySymbols: Map<String, String>,
    onUndo: (DebtUndoEvent) -> Unit,
    onConsume: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val timeoutMs = remember(context) { undoSnackbarTimeoutMs(context) }
    val undoLabel = stringResource(R.string.common_undo)
    val message = when (val event = debtEvent) {
        is DebtUndoEvent.Closed -> stringResource(
            event.messageRes(),
            AmountFormat.withCurrency(
                abs(event.amountMinor),
                currencySymbols[event.currencyCode] ?: event.currencyCode,
            ),
        )
        null -> ""
        else -> stringResource(event.messageRes())
    }

    LaunchedEffect(debtEvent, timeoutMs) {
        val event = debtEvent ?: return@LaunchedEffect
        if (event is DebtUndoEvent.Closed) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        val result = withTimeoutOrNull(timeoutMs) {
            snackbarHostState.showSnackbar(
                message = message.orEmpty(),
                actionLabel = undoLabel,
                withDismissAction = false,
                duration = SnackbarDuration.Indefinite,
            )
        }
        // null — тайм-аут: плашку сняло само прерывание, отмена не тапалась.
        if (result == SnackbarResult.ActionPerformed) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onUndo(event)
        }
        onConsume()
    }
}

/**
 * Тайм-аут снекбара отмены: базовые ~5 секунд, а с API 29 — рекомендованный
 * системой таймаут доступности по флагам управления и текста: максимум из
 * базы и пользовательской настройки «Время для действий».
 */
private fun undoSnackbarTimeoutMs(context: Context): Long {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return UNDO_TIMEOUT_MS
    val manager = context.getSystemService(AccessibilityManager::class.java)
        ?: return UNDO_TIMEOUT_MS
    return manager
        .getRecommendedTimeoutMillis(
            UNDO_TIMEOUT_MS.toInt(),
            AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT,
        )
        .toLong()
}

/**
 * Единая верстка снекбара отмены: слот snackbarHost'а Scaffold'а экрана
 * контрагента и оверлей хоста MainActivity показывают через неё одну
 * оформленную плашку — стили в одном месте. Плашка — «карточка»: форма
 * [MaterialTheme.shapes.large] (16dp), поля 16dp по бокам и 16dp от низа —
 * над FAB, который оба хоста ставят под снекбаром (Scaffold экрана
 * контрагента и запас [FabReservedSpace] у хоста). Текст onSurface на
 * surfaceContainerHigh, действие «Отменить» — primary: оформлена по теме,
 * а не инверсными цветами — светлый фон снекбара в тёмной теме резал глаз.
 * navigationBarsPadding: Scaffold сам отступы для снекбара не даёт (как
 * и для FAB) — плашка встаёт выше навигации, а нижнее поле 16dp — над ней.
 */
@Composable
fun DebtsUndoSnackbarHost(
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = snackbarHostState, modifier = modifier) { data ->
        Snackbar(
            snackbarData = data,
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            actionColor = MaterialTheme.colorScheme.primary,
        )
    }
}

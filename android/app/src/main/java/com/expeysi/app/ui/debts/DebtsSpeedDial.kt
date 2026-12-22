package com.expeysi.app.ui.debts

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Paid
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.expeysi.app.R
import kotlinx.coroutines.delay

/**
 * Один пункт кругового speed dial: подпись, иконка направления и действие.
 * Подписи динамические, их отдаёт вызывающий код через ресурсы. Оверлей
 * рисует пункт нейтрально (подпись и иконка — onSurface): финансовые и
 * тематические акценты не применяются; иконку направления вызывающий код
 * задаёт сам (вверх — дал в долг, вниз — взял в долг), а монету погашения
 * (`Paid`) оверлей заменяет нейтральной галочкой — по роли пункта погашения,
 * а не по переводимой строке подписи.
 */
internal data class DebtDialAction(
    val label: String,
    val icon: ImageVector,
    /** Акцент от вызывающего кода. Оверлей его не применяет: поле оставлено
     *  для совместимости существующих вызовов. */
    val accent: Color,
    val onClick: () -> Unit,
)

/**
 * Иконка пункта в оверлее: направления рисуются как задал вызывающий код
 * (вверх — дал в долг, вниз — взял в долг), а монета погашения
 * (`Icons.Filled.Paid`) заменяется нейтральной галочкой независимо от того,
 * какую иконку передал вызывающий код. Роль пункта погашения узнаётся по
 * самой монете-маркеру: строковые подписи переводятся и логике служить
 * не могут.
 */
private fun dialOverlayIcon(action: DebtDialAction): ImageVector =
    if (action.icon == Icons.Filled.Paid) {
        Icons.Filled.Check
    } else {
        action.icon
    }

/** Затенение оверлея: сплошной чёрный скрим 70% поверх всего содержимого окна. */
private const val ScrimAlpha = 0.70f

/** Пилюля подписи и круглая мини-кнопка: единый размер всех пунктов. */
private val ItemSize = 40.dp

/** Одинаковые промежутки: между пунктами и от крайнего пункта до кнопки. */
private val ItemGap = DebtStyle.inset

/** Зазор между пилюлей подписи и круглой мини-кнопкой внутри одного пункта. */
private val LabelCircleGap = DebtStyle.gap

/** Половина разницы квадратов главной кнопки и мини, (56 − 40) / 2: внутренний
 *  отступ мини-кнопки, выравнивающий её центр на оси центра главной кнопки. */
private val CenterParity = 8.dp

/** Стаггер появления и ухода пунктов меню. */
private const val StaggerMillis = 40

/** Холд оверлея после закрытия: каскад ухода, затухание скрима и обратный
 *  поворот крестика должны доиграть до снятия оверлея с экрана. */
private const val OverlayReleaseMillis = 280

/**
 * Состояние кругового диал: открыто ли меню и прямоугольник главной кнопки
 * в координатах окна — источник геометрии оверлея. Экран, где живёт диал,
 * поднимает состояние один раз [rememberDebtsDialState] и передаёт его
 * и кнопке-якорю в слоте Scaffold'а, и оверлею на корне экрана: обе части
 * читают одну геометрию и один флаг вместо своего дубликата состояния.
 */
internal class DebtsDialState(open: Boolean) {
    var open: Boolean by mutableStateOf(open)

    /** Прямоугольник главной кнопки в координатах окна ([boundsInWindow]). */
    var fabRect: Rect by mutableStateOf(Rect.Zero)

    companion object {
        /** Поворотный и процессный перезапуск: открытое меню не сворачивается.
         *  Геометрия не сохраняется — она переизмеряется сама, а вот флаг
         *  открытия восстанавливается. */
        val Saver = listSaver<DebtsDialState, Boolean>(
            save = { listOf(it.open) },
            restore = { DebtsDialState(it[0]) },
        )
    }
}

/** Состояние диал с пережитием конфигурационных изменений. */
@Composable
internal fun rememberDebtsDialState(): DebtsDialState =
    rememberSaveable(saver = DebtsDialState.Saver) { DebtsDialState(false) }

/**
 * Главная круглая кнопка диал: якорь оверлея в слоте Scaffold'а. Кнопка
 * отдаётся в слот «как есть» (без своих отступов и инсетов): место внутри
 * слота Scaffold вычисляет сам — 16dp от правого края и 16dp над нижним
 * системным инсетом. Прямоугольник кнопки измеряется в координатах окна
 * ([boundsInWindow]) и раздаётся оверлею через [DebtsDialState]; на время
 * открытия оригинал прячется визуально: его роль играет копия в оверлее.
 * Альфа не влияет на layout, поэтому место в слоте и измеренный якорь
 * остаются прежними.
 */
@Composable
internal fun DebtsSpeedDial(
    state: DebtsDialState,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    FloatingActionButton(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            state.open = true
        },
        shape = CircleShape,
        // Пара «круглого» акцентного действия, как у тонированной кнопки
        // погашения и выделенного сегмента переключателя: secondaryContainer
        // фон, onSecondaryContainer содержимое. Тёмная тема красит
        // primaryContainer в плотный яркий синий, слишком яркий для акцента.
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .onGloballyPositioned { state.fabRect = it.boundsInWindow() }
            .graphicsLayer { alpha = if (state.open) 0f else 1f }
            .semantics {
                if (state.open) invisibleToUser()
            },
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = stringResource(R.string.debts_dial_open_cd),
        )
    }
}

/**
 * Полноэкранный оверлей диал в том же окне, что и экран: рисуется последним
 * ребёнком корня экрана, поверх Scaffold'а. Сабокно Popup заменено из-за
 * платформенной подгонки субокон под рамки окна и системные инсеты:
 * координатные патчи позиции субокна неустойчивы между API и устройствами,
 * а оверлей в том же окне живёт в едином пространстве координат Compose
 * вместе с измеренной кнопкой — инсеты в расчёт не входят вовсе.
 *
 * Холд оверлея после закрытия: пока скрим, пункты и поворот крестика
 * доигрывают уход, содержимое остаётся примонтированным; Back в это время
 * просто глотается, навигацию не трогая.
 *
 * Пункты выпускаются из кнопки: ближний к ней выходит первым, дальше —
 * каскад по 40 мс, каждый пункт затухает со сдвигом. В списке [actions]
 * порядок от дальнего к ближнему: последним элементом должен идти
 * пункт погашения, если он есть, иначе «Дал в долг».
 */
@Composable
internal fun DebtsSpeedDialOverlay(
    actions: List<DebtDialAction>,
    state: DebtsDialState,
) {
    // Оверлей живёт чуть дольше открытого меню: пока скрим, пункты и поворот
    // крестика доигрывают уход, содержимое остаётся примонтированным.
    var overlayShown by remember { mutableStateOf(false) }
    LaunchedEffect(state.open) {
        if (state.open) {
            overlayShown = true
        } else if (overlayShown) {
            delay(OverlayReleaseMillis.toLong())
            overlayShown = false
        }
    }
    // Back при открытом меню сворачивает его, а не покидает экран; обработчик
    // включён на весь холд: во время открытого меню Back закрывает диал,
    // а во время каскада ухода — проглатывается, навигацию не трогая.
    BackHandler(enabled = overlayShown) { state.open = false }
    if (overlayShown) {
        DialOverlay(
            actions = actions,
            open = state.open,
            fabRect = state.fabRect,
            onClose = { state.open = false },
            onSelect = { action ->
                state.open = false
                action.onClick()
            },
        )
    }
}

/**
 * Оверлей целиком: тёмный скрим поверх всего экрана (тапы мимо пунктов
 * закрывают), колонка пунктов над копией главной кнопки и сама
 * копия с крестиком. Анимации ручные: оверлей монтируется уже в открытом
 * состоянии, встроенный AnimatedVisibility при таком монтировании не
 * проиграл бы вход.
 *
 * Инвариант выравнивания оверлея: вся геометрия живёт в едином пространстве —
 * координатах одного окна. Границы подложки и прямоугольник кнопки измерены
 * одним и тем же [boundsInWindow], поэтому отступы колонки — чистое
 * вычитание двух прямоугольников этого пространства: скрим закрывает экран
 * до системных панелей включительно, копия ложится пиксель в пиксель на
 * оригинал без всяких компенсаций. До первого измерения подложки (и пока
 * кнопка не измерена) оверлей прозрачен: копия не мелькает не на месте.
 * В RTL «концом» колонки становится левый край, поэтому там расстояние
 * считается через левую границу кнопки.
 */
@Composable
private fun DialOverlay(
    actions: List<DebtDialAction>,
    open: Boolean,
    fabRect: Rect,
    onClose: () -> Unit,
    onSelect: (DebtDialAction) -> Unit,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    // Скрим затухает к нулю и обратно; пока оверлей холдится после закрытия,
    // он уже прозрачен, но ещё на экране.
    val scrimProgress = remember { Animatable(0f) }
    LaunchedEffect(open) {
        scrimProgress.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec = tween(durationMillis = if (open) 160 else 200),
        )
    }
    // Границы подложки в координатах окна: подложка — корень экрана, её
    // пространству принадлежит и измеренная кнопка.
    var overlayRect by remember { mutableStateOf(Rect.Zero) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayRect = it.boundsInWindow() },
    ) {
        if (overlayRect != Rect.Zero && fabRect != Rect.Zero) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = scrimProgress.value }
                    .background(Color.Black.copy(alpha = ScrimAlpha))
                    // Внешний тап закрывает; из дерева доступности скрим убран:
                    // роль закрытия играет сама кнопка-крестик.
                    .clickable(onClick = onClose)
                    .clearAndSetSemantics {},
            )
            // Отступы колонки: от «конечного» края подложки до «конечного»
            // края кнопки и от нижнего края подложки до низа кнопки — оба
            // расстояния живут в одних координатах, поэтому вычитание
            // само снимает любые инсеты Scaffold'а и системных панелей.
            val padEndPx = if (layoutDirection == LayoutDirection.Ltr) {
                overlayRect.right - fabRect.right
            } else {
                fabRect.left - overlayRect.left
            }
            val padBottom = overlayRect.bottom - fabRect.bottom
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = with(density) { padEndPx.coerceAtLeast(0f).toDp() },
                        bottom = with(density) { padBottom.coerceAtLeast(0f).toDp() },
                    ),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(ItemGap),
            ) {
                actions.forEachIndexed { index, action ->
                    DialOverlayItem(
                        action = action,
                        open = open,
                        // Ближний к кнопке пункт приходит и уходит первым,
                        // дальше каскад по 40 мс к верху меню.
                        lagMillis = (actions.lastIndex - index) * StaggerMillis,
                        onSelect = { onSelect(action) },
                    )
                }
                DialFabCopy(open = open, onClick = onClose)
            }
        }
    }
}

/**
 * Пункт меню с каскадной анимацией: затухание плюс сдвиг из-под предыдущего
 * пункта, место в колонке резервируется всегда, поэтому пункты не сдвигают
 * копию главной кнопки. Пилюля и мини-кнопка разделены зазором
 * [LabelCircleGap]; отступ [CenterParity] на «конечном» крае мини-кнопки
 * остаётся центровкой: центр мини-кнопки встаёт на ось центра главной
 * кнопки. Пункт нейтральный: подпись и иконка onSurface на заливке
 * поверхности, пилюли без обводки; финансовые и тематические акценты
 * не применяются. Скрытый пункт не кликабелен и не озвучивается.
 */
@Composable
private fun DialOverlayItem(
    action: DebtDialAction,
    open: Boolean,
    lagMillis: Int,
    onSelect: () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(open) {
        if (lagMillis > 0) delay(lagMillis.toLong())
        progress.animateTo(
            targetValue = if (open) 1f else 0f,
            animationSpec = tween(durationMillis = if (open) 180 else 150),
        )
    }
    val revealed = progress.value > 0f
    val haptics = LocalHapticFeedback.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(LabelCircleGap),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(ItemSize)
            .graphicsLayer {
                alpha = progress.value
                translationY = (1f - progress.value) * (ItemSize.toPx() / 2f)
            }
            .then(
                if (revealed) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect()
                        },
                    )
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            ),
    ) {
        Surface(
            modifier = Modifier.height(ItemSize),
            shape = DebtStyle.pill,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            // Уровень тонирования FAB: пункт держится над scrim так же.
            // Пилюля без обводки: плоская нейтральная заливка, ни outline.
            shadowElevation = 3.dp,
        ) {
            Box(modifier = Modifier.fillMaxHeight(), contentAlignment = Alignment.Center) {
                Text(
                    text = action.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = ItemGap),
                )
            }
        }
        Surface(
            modifier = Modifier
                .padding(end = CenterParity)
                .size(ItemSize),
            shape = DebtStyle.pill,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            // Та же плоская нейтральная заливка без обводки, что у пилюли.
            shadowElevation = 3.dp,
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                // Монета погашения не рисуется: у пункта погашения всегда
                // нейтральная галочка, что бы ни передал вызывающий код.
                Icon(
                    dialOverlayIcon(action),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Копия главной кнопки: лежит на её месте (оригинал скрыт — альфа 0 на время
 * открытия, плюс скрим под оверлеем), плюс плавно поворачивается в крестик
 * при каждом открытии и обратно — к снятию оверлея иконка уже совпадает
 * с плюсом оригинала.
 */
@Composable
private fun DialFabCopy(
    open: Boolean,
    onClick: () -> Unit,
) {
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(open) {
        rotation.animateTo(
            targetValue = if (open) 45f else 0f,
            animationSpec = tween(durationMillis = 180),
        )
    }
    FloatingActionButton(
        onClick = onClick,
        shape = CircleShape,
        // Та же пара, что у оригинала: копия совпадает с главной кнопкой
        // не только геометрией, но и цветом — secondaryContainer фон и
        // onSecondaryContainer содержимое, как у кнопки погашения.
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = stringResource(R.string.debts_dial_close_cd),
            modifier = Modifier.rotate(rotation.value),
        )
    }
}

package com.expeysi.app.data.ledger

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import androidx.room.withTransaction
import com.expeysi.app.data.AccountSession
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.DebtShare
import com.expeysi.core.ledger.DebtSide
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.Exchange
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.Admission
import com.expeysi.sync.Kind
import com.expeysi.sync.MissingReference
import com.expeysi.sync.Temporary
import com.google.firebase.firestore.FirebaseFirestoreException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/** Состояния входа и семейного контекста этапа 5. */
sealed interface SessionState {
    data object SignedOut : SessionState
    data object Checking : SessionState
    data object UpdateRequired : SessionState
    data object FirstConnection : SessionState
    data object AccessDenied : SessionState
    data object FamilyRequired : SessionState

    data class Family(
        val familyId: String,
        val invite: LedgerInvite,
        val catalog: BookCatalog = BookCatalog(),
    ) : SessionState
}

/**
 * Единственный владелец активной сессии книг: проверка версии, выбор семьи,
 * одна база UID+семья, каталог и ровно одна наблюдаемая книга. Старый
 * SyncEngine 0.2.0 этим менеджером не запускается и его family_id не читается.
 */
@Singleton
class LedgerSessionManager @Inject constructor(
    private val accounts: AccountSession,
    private val session: LedgerSession,
    private val families: LedgerFamilyGateway,
    private val databases: LedgerDatabaseProvider,
    private val selection: LedgerSelectionStore,
    @ApplicationContext private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val control = Mutex()
    private val _state = MutableStateFlow<SessionState>(SessionState.Checking)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val journalSource = MutableStateFlow<Pair<UUID, LedgerDatabase>?>(null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun eventDetails(book: UUID, id: UUID) = journalSource.flatMapLatest { source ->
        if (source == null || source.first != book) {
            flowOf(null)
        } else {
            val db = source.second
            db.invalidationTracker.createFlow("EventRow", "CashRow", "AllocationRow", "ClaimRow").mapLatest {
                db.withTransaction {
                    val dao = db.dao()
                    val row = dao.event(book, id)?.takeUnless { it.revision.deleted }
                    dao.project(book, listOfNotNull(row))
                }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun journal(filter: JournalFilter, cursor: JournalCursor?) = journalSource.flatMapLatest { source ->
        if (source == null || source.first != filter.book) {
            flowOf(null)
        } else {
            val db = source.second
            db.invalidationTracker.createFlow("EventRow", "CashRow", "AllocationRow", "ClaimRow")
                .mapLatest { db.journal(filter, cursor) }
        }
    }

    // При null остаётся подписка только на каталог.
    private val observedBook = MutableStateFlow<UUID?>(null)
    private val retryTicks = MutableStateFlow(0)
    private val observeGeneration = AtomicLong(0)
    private var sessionJob: Job? = null
    private var currentUid: String? = null

    init {
        scope.launch {
            accounts.currentUserId.collect { uid -> onUserChanged(uid) }
        }
    }

    private suspend fun onUserChanged(uid: String?) {
        control.withLock {
            stopLocked()
            currentUid = uid
            if (uid == null) {
                _state.value = SessionState.SignedOut
            } else {
                startLocked(uid)
            }
        }
    }

    private fun startLocked(uid: String) {
        _state.value = SessionState.Checking
        observedBook.value = null
        sessionJob = scope.launch { runSession(uid) }
    }

    private suspend fun stopLocked() {
        observedBook.value = null
        sessionJob?.cancelAndJoin()
        sessionJob = null
        journalSource.value = null
        databases.close()
    }

    private suspend fun runSession(uid: String) {
        try {
            val admission = try {
                session.access(appVersionCode())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _state.value = SessionState.AccessDenied
                return
            }
            when (admission) {
                Admission.UPDATE -> {
                    _state.value = SessionState.UpdateRequired
                    return
                }
                Admission.FIRST_CONNECTION -> {
                    _state.value = SessionState.FirstConnection
                    return
                }
                Admission.ALLOW -> Unit
            }

            val familyId = selection.familyId(uid)
            if (familyId == null) {
                _state.value = SessionState.FamilyRequired
                return
            }
            val storedInvite = selection.invite(uid)
            val verified = selection.isVerified(uid, familyId)
            when (val restored = families.restoreFamily(uid, familyId)) {
                is FamilyRestore.Ready -> {
                    selection.saveFamily(uid, familyId, restored.invite.secret, verified = true)
                    enterFamily(uid, restored.invite)
                }
                FamilyRestore.Missing, FamilyRestore.Incompatible -> {
                    selection.clearFamily(uid)
                    _state.value = SessionState.FamilyRequired
                }
                FamilyRestore.AccessDenied -> _state.value = SessionState.AccessDenied
                FamilyRestore.Offline -> {
                    // Офлайн допустим только для уже подтверждённой ранее семьи.
                    if (verified && storedInvite != null && storedInvite.length >= 16) {
                        enterFamily(uid, LedgerInvite(familyId, storedInvite))
                    } else {
                        _state.value = SessionState.FirstConnection
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            // Ошибка доступа/конфигурации не должна оставлять старое состояние семьи.
            _state.value = SessionState.AccessDenied
        }
    }

    private suspend fun enterFamily(uid: String, invite: LedgerInvite) = coroutineScope {
        val familyId = invite.familyId
        val database = databases.open(uid, familyId)
        val dao = database.dao()
        val savedActive = selection.activeBook(uid, familyId)
        val initial = BookCatalog(
            activeBookId = savedActive,
            catalogLoaded = dao.cursor(CATALOG_SCOPE, Kind.BOOK.path)?.complete == true,
            bookLoaded = savedActive?.let { bookLoaded(dao, it) } ?: false,
        )
        _state.value = SessionState.Family(familyId, invite, initial)
        observedBook.value = null

        launch {
            dao.observeBooks().collect { rows -> reconcileBooks(uid, familyId, rows) }
        }

        combine(observedBook, retryTicks) { bookId, _ -> bookId }.collectLatest { bookId ->
            val generation = observeGeneration.incrementAndGet()
            journalSource.value = bookId?.let { it to database }
            val loaded = bookId?.let { bookLoaded(dao, it) } ?: false
            // Смена книги сразу очищает прежние справочники, долги и подписки.
            updateCatalog {
                it.copy(
                    bookLoaded = loaded,
                    bookIssue = null,
                    catalogIssue = null,
                    dataBook = null,
                    currencies = emptyList(),
                    currency = null,
                    accounts = emptyList(),
                    categories = emptyList(),
                    operations = emptyList(),
                    parties = emptyList(),
                    debts = emptyList(),
                    debtEvents = emptyList(),
                )
            }
            coroutineScope {
                if (bookId != null) {
                    launch {
                        dao.observeCurrencies(bookId).distinctUntilChanged().collect { codes ->
                            updateCatalog {
                                val saved = selection.currency(uid, familyId, bookId)
                                it.copy(
                                    dataBook = bookId,
                                    currencies = codes,
                                    currency = saved?.takeIf(codes::contains) ?: codes.firstOrNull(),
                                )
                            }
                        }
                    }
                    launch {
                        dao.observeAccounts(bookId).collect { rows ->
                            updateCatalog { it.copy(accounts = rows.map { row -> row.summary() }) }
                        }
                    }
                    launch {
                        dao.observeCategories(bookId).collect { rows ->
                            updateCatalog { it.copy(categories = rows.map { row -> row.summary() }) }
                        }
                    }
                    launch {
                        dao.observeParties(bookId).collect { rows ->
                            updateCatalog { it.copy(parties = rows.map { row -> row.summary() }) }
                        }
                    }
                    launch {
                        dao.observeOperations(bookId, 50).distinctUntilChanged().collect { rows ->
                            val operations = database.withTransaction {
                                rows.chunked(100).flatMap { batch ->
                                    dao.project(bookId, batch).map {
                                        OperationSummary(it.id, it.type, it.date, it.note, it.accountMovements, it.categoryAllocations, it.updatedAt)
                                    }
                                }
                            }
                            updateCatalog { it.copy(operations = operations) }
                        }
                    }
                    launch {
                        val store = LedgerStore(database, bookId)
                        combine(dao.observeDebtEvents(bookId), dao.observeDebts(bookId)) { events, debts -> events to debts }
                            .distinctUntilChanged()
                            .collect { (rows, debtRows) ->
                                val events = rows.mapNotNull { row -> store.read(row.id)?.takeIf { !it.header.deleted } }
                                val debtEvents = events.map { it.debtEventSummary() }
                                val debts = debtSummaries(bookId, events, debtRows, LocalDate.now())
                                updateCatalog { it.copy(debts = debts, debtEvents = debtEvents) }
                            }
                    }
                }
                val code = appVersionCode()
                try {
                    val result = session.observe(code, uid, familyId, bookId) { error ->
                        onSyncStatus(bookId, error, generation)
                    }
                    when (result) {
                        Admission.UPDATE -> _state.value = SessionState.UpdateRequired
                        Admission.FIRST_CONNECTION -> _state.value = SessionState.FirstConnection
                        Admission.ALLOW -> Unit
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    onSyncStatus(bookId, e, generation)
                }
            }
        }
    }

    private fun updateCatalog(transform: (BookCatalog) -> BookCatalog) {
        _state.update { current ->
            if (current is SessionState.Family) {
                current.copy(catalog = transform(current.catalog))
            } else {
                current
            }
        }
    }

    /** Статус приходит только от текущей наблюдаемой книги; устаревший колбэк игнорируется. */
    private fun onSyncStatus(bookId: UUID?, error: Throwable?, generation: Long) {
        // Колбэк отменённой/предыдущей подписки не должен менять состояние новой книги.
        if (observedBook.value != bookId || observeGeneration.get() != generation) return
        updateCatalog { catalog ->
            if (error == null) {
                if (bookId == null) {
                    catalog.copy(catalogLoaded = true, catalogIssue = null, bookIssue = null)
                } else {
                    catalog.copy(catalogLoaded = true, catalogIssue = null, bookLoaded = true, bookIssue = null)
                }
            } else {
                val issue = error.toLoadIssue()
                if (bookId == null) {
                    catalog.copy(catalogIssue = issue)
                } else {
                    catalog.copy(
                        catalogIssue = if (catalog.catalogLoaded) null else issue,
                        bookIssue = issue,
                    )
                }
            }
        }
    }

    private suspend fun reconcileBooks(uid: String, familyId: String, rows: List<BookRow>) {
        var stateChanged = false
        var activeChanged = false
        var savedActive: UUID? = null
        var desiredObserved: UUID? = null
        _state.update { current ->
            if (current !is SessionState.Family || current.familyId != familyId) return@update current
            stateChanged = true
            val active = rows.filter { !it.revision.deleted && !it.archived }.map { it.summary() }
            val archived = rows.filter { !it.revision.deleted && it.archived }.map { it.summary() }
            val trash = rows.filter { it.revision.deleted }.map { it.summary() }
            val previous = current.catalog
            val activeId = previous.activeBookId?.takeIf { id -> active.any { it.id == id } }
            val readingId = previous.readingBookId?.takeIf { id -> rows.any { it.id == id && !it.revision.deleted } }
            if (activeId != previous.activeBookId) {
                activeChanged = true
                savedActive = activeId
            }
            desiredObserved = readingId ?: activeId
            current.copy(
                catalog = previous.copy(
                    localReady = true,
                    active = active,
                    archived = archived,
                    trash = trash,
                    activeBookId = activeId,
                    readingBookId = readingId,
                ),
            )
        }
        if (!stateChanged) return
        if (activeChanged) selection.saveActiveBook(uid, familyId, savedActive)
        val target = desiredObserved
        if (observedBook.value != target) observedBook.value = target
    }

    private fun bookLoaded(dao: LedgerDao, book: UUID): Boolean = Kind.entries
        .filter { it != Kind.BOOK }
        .all { dao.cursor(book.toString(), it.path)?.complete == true }

    private fun Throwable.toLoadIssue(): LoadIssue = when (this) {
        is Temporary, is IOException -> LoadIssue.NO_CONNECTION
        is FirebaseFirestoreException -> when (code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> LoadIssue.ACCESS_DENIED
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.ABORTED,
            FirebaseFirestoreException.Code.INTERNAL,
            -> LoadIssue.NO_CONNECTION
            else -> LoadIssue.ERROR
        }
        is MissingReference -> LoadIssue.ERROR
        else -> LoadIssue.ERROR
    }

    private fun appVersionCode(): Long = try {
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))
    } catch (_: Exception) {
        0L
    }

    fun retry() {
        if (_state.value is SessionState.Family) {
            // В семье повторяем только наблюдение, не сбрасывая открытую книгу и экран.
            retryTicks.update { it + 1 }
            return
        }
        scope.launch {
            control.withLock {
                val uid = currentUid ?: return@withLock
                stopLocked()
                startLocked(uid)
            }
        }
    }

    suspend fun createFamily(): LedgerInvite {
        val uid = currentUid ?: throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
        val invite = families.createFamily(uid)
        control.withLock {
            if (currentUid != uid || accounts.currentUserId.value != uid) {
                throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
            }
            stopLocked()
            selection.saveFamily(uid, invite.familyId, invite.secret, verified = true)
            startLocked(uid)
        }
        return invite
    }

    suspend fun joinFamily(rawCode: String) {
        val invite = LedgerInviteCode.parse(rawCode) ?: throw LedgerFailureException(LedgerFailure.INVALID_INVITE)
        val uid = currentUid ?: throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
        families.joinFamily(uid, invite)
        control.withLock {
            if (currentUid != uid || accounts.currentUserId.value != uid) {
                throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
            }
            stopLocked()
            selection.saveFamily(uid, invite.familyId, invite.secret, verified = true)
            startLocked(uid)
        }
    }

    /** Сначала останавливаем подписки и закрываем базу, затем удаляем членство. */
    suspend fun leaveFamily() {
        val stopped = control.withLock {
            val uid = currentUid ?: return@withLock null
            val familyId = selection.familyId(uid) ?: return@withLock null
            stopLocked()
            selection.clearFamily(uid)
            _state.value = SessionState.FamilyRequired
            uid to familyId
        } ?: return
        families.leaveFamily(stopped.first, stopped.second)
    }

    suspend fun forgetFamily() {
        control.withLock {
            val uid = currentUid ?: return@withLock
            stopLocked()
            selection.clearFamily(uid)
            startLocked(uid)
        }
    }

    suspend fun signOut() {
        control.withLock {
            stopLocked()
            currentUid = null
        }
        accounts.signOut()
        _state.value = SessionState.SignedOut
    }

    internal suspend fun writeFamilySnapshot(output: OutputStream) = withContext(Dispatchers.IO) {
        val uid = accounts.currentUserId.value ?: throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
        val family = _state.value as? SessionState.Family ?: throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        val version = requireNotNull(context.packageManager.getPackageInfo(context.packageName, 0).versionName)
        val manifest = session.writeSnapshot(uid, family.familyId, output, version)
        if (accounts.currentUserId.value != uid || (_state.value as? SessionState.Family)?.familyId != family.familyId) {
            throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        }
        manifest
    }

    suspend fun createBook(
        name: String,
        iconKey: String,
        colorKey: String,
        seedAccounts: Boolean,
        currency: String,
        categories: List<Template>,
        accountNames: List<String>,
    ): UUID {
        val uid = currentUid ?: throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
        val family = _state.value as? SessionState.Family ?: throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        if (name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        if (seedAccounts && (currency.isBlank() || accountNames.size != 2)) {
            throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        }
        val id = UUID.randomUUID()
        val database = databases.open(uid, family.familyId)
        try {
            val created = LedgerStore(database, id).create(
                name = name.trim(),
                user = uid,
                time = System.currentTimeMillis(),
                categories = categories,
                currency = if (seedAccounts) currency else null,
                accountNames = if (seedAccounts) accountNames else emptyList(),
                iconKey = iconKey,
                colorKey = colorKey,
            )
            if (!created) throw LedgerFailureException(LedgerFailure.UNKNOWN)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LedgerFailureException) {
            throw e
        } catch (e: Throwable) {
            throw LedgerFailureException(LedgerFailure.UNKNOWN, e)
        }
        return id
    }

    private suspend fun <T> bookCommand(id: UUID, block: suspend (LedgerStore, String, Long) -> T): T {
        val uid = currentUid ?: throw LedgerFailureException(LedgerFailure.NOT_SIGNED_IN)
        val family = _state.value as? SessionState.Family ?: throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        val database = databases.open(uid, family.familyId)
        return try {
            block(LedgerStore(database, id), uid, System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: LedgerFailureException) {
            throw e
        } catch (e: Throwable) {
            throw LedgerFailureException(LedgerFailure.NOT_ALLOWED, e)
        }
    }

    suspend fun updateBook(id: UUID, name: String, iconKey: String, colorKey: String) {
        if (name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        bookCommand(id) { store, uid, now -> store.updateBook(name.trim(), iconKey, colorKey, uid, now) }
    }

    suspend fun archiveBook(id: UUID) = bookCommand(id) { store, uid, now -> store.archiveBook(uid, now) }

    suspend fun restoreArchivedBook(id: UUID) = bookCommand(id) { store, uid, now -> store.restoreArchivedBook(uid, now) }

    suspend fun trashBook(id: UUID) = bookCommand(id) { store, uid, now -> store.trashBook(uid, now) }

    suspend fun restoreTrashedBook(id: UUID) = bookCommand(id) { store, uid, now -> store.restoreTrashedBook(uid, now) }

    suspend fun createAccount(
        bookId: UUID,
        name: String,
        currency: String,
        iconKey: String,
        colorKey: String,
        openingMinor: Long,
    ): UUID {
        if (name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        val id = UUID.randomUUID()
        bookCommand(bookId) { store, uid, now ->
            store.createAccount(id, name.trim(), currency, iconKey, colorKey, uid, now, openingMinor)
        }
        return id
    }

    suspend fun updateAccount(bookId: UUID, accountId: UUID, name: String, iconKey: String, colorKey: String) {
        if (name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        bookCommand(bookId) { store, uid, now ->
            store.updateAccount(accountId, name.trim(), iconKey, colorKey, uid, now)
        }
    }

    suspend fun archiveAccount(bookId: UUID, accountId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.archiveAccount(accountId, uid, now)
    }

    suspend fun restoreArchivedAccount(bookId: UUID, accountId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.restoreArchivedAccount(accountId, uid, now)
    }

    suspend fun deleteAccount(bookId: UUID, accountId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.deleteAccount(accountId, uid, now)
    }

    suspend fun createCategory(
        bookId: UUID,
        name: String,
        direction: Direction,
        iconKey: String,
        colorKey: String,
    ): UUID {
        if (name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        val id = UUID.randomUUID()
        bookCommand(bookId) { store, uid, now ->
            store.createCategory(id, name.trim(), direction, iconKey, colorKey, uid, now)
        }
        return id
    }

    suspend fun updateCategory(
        bookId: UUID,
        categoryId: UUID,
        name: String,
        direction: Direction,
        iconKey: String,
        colorKey: String,
    ) {
        if (name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        bookCommand(bookId) { store, uid, now ->
            store.updateCategory(categoryId, name.trim(), direction, iconKey, colorKey, uid, now)
        }
    }

    suspend fun archiveCategory(bookId: UUID, categoryId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.archiveCategory(categoryId, uid, now)
    }

    suspend fun restoreArchivedCategory(bookId: UUID, categoryId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.restoreArchivedCategory(categoryId, uid, now)
    }

    suspend fun deleteCategory(bookId: UUID, categoryId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.deleteCategory(categoryId, uid, now)
    }

    suspend fun saveIncome(
        bookId: UUID,
        eventId: UUID?,
        accountId: UUID,
        amount: LedgerMoney,
        categoryId: UUID,
        date: LocalDate,
        note: String,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = bookCommand(bookId) { store, uid, now ->
        store.saveIncome(eventId, accountId, amount, categoryId, date, note, uid, now, clock)
    }

    suspend fun saveExpense(
        bookId: UUID,
        eventId: UUID?,
        accountId: UUID,
        amount: LedgerMoney,
        parts: List<AllocationPart>,
        date: LocalDate,
        note: String,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = bookCommand(bookId) { store, uid, now ->
        store.saveExpense(eventId, accountId, amount, parts, date, note, uid, now, clock)
    }

    suspend fun saveTransfer(
        bookId: UUID,
        eventId: UUID?,
        sourceAccountId: UUID,
        targetAccountId: UUID,
        exchange: Exchange,
        sourceFee: LedgerMoney,
        targetFee: LedgerMoney,
        date: LocalDate,
        note: String,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = bookCommand(bookId) { store, uid, now ->
        store.saveTransfer(eventId, sourceAccountId, targetAccountId, exchange, sourceFee, targetFee, date, note, uid, now, clock)
    }

    suspend fun deleteOperation(bookId: UUID, eventId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.deleteOperation(eventId, uid, now)
    }

    /** Создаёт контрагента активной книги; пустое имя отклоняется, одинаковые имена допустимы. */
    suspend fun createParty(bookId: UUID, name: String, type: String, note: String): UUID {
        if (name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        val id = UUID.randomUUID()
        bookCommand(bookId) { store, uid, now -> store.createParty(id, name.trim(), type, note, uid, now) }
        return id
    }

    suspend fun updateParty(bookId: UUID, id: UUID, name: String, type: String, note: String) {
        if (name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        bookCommand(bookId) { store, uid, now -> store.updateParty(id, name.trim(), type, note, uid, now) }
    }

    suspend fun archiveParty(bookId: UUID, id: UUID) = bookCommand(bookId) { store, uid, now ->
        store.archiveParty(id, uid, now)
    }

    suspend fun restoreArchivedParty(bookId: UUID, id: UUID) = bookCommand(bookId) { store, uid, now ->
        store.restoreArchivedParty(id, uid, now)
    }

    suspend fun deleteParty(bookId: UUID, id: UUID) = bookCommand(bookId) { store, uid, now ->
        store.deleteParty(id, uid, now)
    }

    suspend fun createDebt(
        bookId: UUID,
        partyId: UUID?,
        newParty: NewParty?,
        currency: String,
        originalSide: DebtSide,
        title: String,
        dueDate: LocalDate?,
        note: String,
        openingAmount: LedgerMoney,
        accountId: UUID?,
        paymentAmount: LedgerMoney?,
        date: LocalDate,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): CreatedDebt {
        if (newParty != null && newParty.name.isBlank()) throw LedgerFailureException(LedgerFailure.NOT_ALLOWED)
        val party = newParty?.copy(name = newParty.name.trim())
        return bookCommand(bookId) { store, uid, now ->
            store.createDebt(
                partyId,
                party,
                currency,
                originalSide,
                title,
                dueDate,
                note,
                openingAmount,
                accountId,
                paymentAmount,
                date,
                uid,
                now,
                clock,
            )
        }
    }

    suspend fun updateDebt(bookId: UUID, debtId: UUID, title: String, dueDate: LocalDate?, note: String) = bookCommand(bookId) { store, uid, now ->
        store.updateDebt(debtId, title, dueDate, note, uid, now)
    }

    suspend fun editDebtIssue(
        bookId: UUID,
        debtId: UUID,
        eventId: UUID,
        amount: LedgerMoney,
        accountId: UUID?,
        paymentAmount: LedgerMoney?,
        date: LocalDate,
        note: String,
        title: String? = null,
        dueDate: LocalDate? = null,
        clock: java.time.LocalTime? = null,
    ) = bookCommand(bookId) { store, uid, now ->
        store.editDebtIssue(
            debtId, eventId, amount, accountId, paymentAmount, date, note, uid, now,
            clock, title, dueDate,
        )
    }

    suspend fun saveRepayment(
        bookId: UUID,
        eventId: UUID?,
        accountId: UUID,
        payment: LedgerMoney,
        shares: List<DebtShare>,
        surplus: AllocationPart?,
        date: LocalDate,
        note: String,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = bookCommand(bookId) { store, uid, now ->
        store.saveRepayment(eventId, accountId, payment, shares, surplus, date, note, uid, now, clock)
    }

    suspend fun saveWriteOff(
        bookId: UUID,
        eventId: UUID?,
        debtId: UUID,
        amount: LedgerMoney,
        categoryId: UUID?,
        date: LocalDate,
        note: String,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = bookCommand(bookId) { store, uid, now ->
        store.saveWriteOff(eventId, debtId, amount, categoryId, date, note, uid, now, clock)
    }

    suspend fun saveOffset(
        bookId: UUID,
        eventId: UUID?,
        firstDebtId: UUID,
        firstAmount: LedgerMoney,
        secondDebtId: UUID,
        secondAmount: LedgerMoney,
        date: LocalDate,
        note: String,
        clock: java.time.LocalTime = java.time.LocalTime.MIDNIGHT,
    ): UUID = bookCommand(bookId) { store, uid, now ->
        store.saveOffset(eventId, firstDebtId, firstAmount, secondDebtId, secondAmount, date, note, uid, now, clock)
    }

    suspend fun deleteDebtEvent(bookId: UUID, eventId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.deleteDebtEvent(eventId, uid, now)
    }

    suspend fun removeDebt(bookId: UUID, debtId: UUID) = bookCommand(bookId) { store, uid, now ->
        store.removeDebt(debtId, uid, now)
    }

    fun homeVisibility(bookId: UUID): HomeVisibility {
        val uid = currentUid ?: return HomeVisibility()
        val family = _state.value as? SessionState.Family ?: return HomeVisibility()
        return selection.homeVisibility(uid, family.familyId, bookId)
    }

    fun setHomeVisibility(bookId: UUID, visibility: HomeVisibility) {
        val uid = currentUid ?: return
        val family = _state.value as? SessionState.Family ?: return
        if (uid != accounts.currentUserId.value || family.catalog.readingBookId != bookId) return
        selection.saveHomeVisibility(uid, family.familyId, bookId, visibility)
    }

    fun homeExpanded(bookId: UUID): HomeExpanded {
        val uid = currentUid ?: return HomeExpanded()
        val family = _state.value as? SessionState.Family ?: return HomeExpanded()
        return selection.homeExpanded(uid, family.familyId, bookId)
    }

    fun setHomeExpanded(bookId: UUID, expanded: HomeExpanded) {
        val uid = currentUid ?: return
        val family = _state.value as? SessionState.Family ?: return
        if (uid != accounts.currentUserId.value || family.catalog.readingBookId != bookId) return
        selection.saveHomeExpanded(uid, family.familyId, bookId, expanded)
    }

    fun chooseCurrency(book: UUID, code: String) {
        val uid = currentUid ?: return
        val family = _state.value as? SessionState.Family ?: return
        if (book != family.catalog.dataBook || code !in family.catalog.currencies) return
        selection.saveCurrency(uid, family.familyId, book, code)
        updateCatalog { if (it.dataBook == book && code in it.currencies) it.copy(currency = code) else it }
    }

    /** Открыть книгу: активная становится локально выбранной, архивная — только чтение. */
    fun showBook(id: UUID) {
        val current = _state.value as? SessionState.Family ?: return
        val uid = currentUid ?: return
        val active = current.catalog.active.any { it.id == id }
        val archived = current.catalog.archived.any { it.id == id }
        if (!active && !archived) return
        _state.update { state ->
            if (state !is SessionState.Family || state.familyId != current.familyId) {
                state
            } else {
                val chosen = if (active) id else state.catalog.activeBookId
                state.copy(catalog = state.catalog.copy(activeBookId = chosen, readingBookId = id))
            }
        }
        if (active) selection.saveActiveBook(uid, current.familyId, id)
        if (observedBook.value != id) observedBook.value = id
    }

    fun closeBook() {
        val current = _state.value as? SessionState.Family ?: return
        if (current.catalog.readingBookId == null) return
        var target: UUID? = null
        var changed = false
        _state.update { state ->
            if (state !is SessionState.Family || state.familyId != current.familyId || state.catalog.readingBookId == null) {
                state
            } else {
                changed = true
                target = state.catalog.activeBookId
                state.copy(catalog = state.catalog.copy(readingBookId = null))
            }
        }
        if (changed) {
            val next = target
            if (observedBook.value != next) observedBook.value = next
        }
    }

    /** Останавливает внутреннюю область; используется в тестах после сценария. */
    internal suspend fun shutdown() {
        control.withLock { stopLocked() }
        scope.cancel()
    }

    private companion object {
        const val CATALOG_SCOPE = "catalog"
    }
}

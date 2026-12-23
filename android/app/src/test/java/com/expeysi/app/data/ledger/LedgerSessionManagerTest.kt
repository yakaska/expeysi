package com.expeysi.app.data.ledger

import android.app.Application
import android.content.Context
import com.expeysi.app.data.AccountSession
import com.expeysi.core.ledger.AllocationPart
import com.expeysi.core.ledger.AllocationRole
import com.expeysi.core.ledger.CategoryRole
import com.expeysi.core.ledger.Direction
import com.expeysi.core.ledger.EventType
import com.expeysi.core.ledger.LedgerMoney
import com.expeysi.sync.Kind
import com.expeysi.sync.Stream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LedgerSessionManagerTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var cloud: MemoryCloud
    private lateinit var gateway: FakeGateway
    private lateinit var accounts: FakeAccounts
    private lateinit var provider: LedgerDatabaseProvider
    private lateinit var selection: LedgerSelectionStore
    private var manager: LedgerSessionManager? = null
    private val userA = "user-a-${UUID.randomUUID()}"
    private val userB = "user-b-${UUID.randomUUID()}"

    private class FakeAccounts(initial: String) : AccountSession {
        override val currentUserId = MutableStateFlow<String?>(initial)
        override fun signOut() {
            currentUserId.value = null
        }
    }

    private class FakeGateway : LedgerFamilyGateway {
        data class Family(val schema: Long, val invite: String, val members: MutableSet<String>)
        val families = mutableMapOf<String, Family>()

        @Volatile var offline = false
        var restoreCalls = 0

        override suspend fun createFamily(userId: String): LedgerInvite {
            if (offline) throw LedgerFailureException(LedgerFailure.NO_CONNECTION)
            val id = "fam" + UUID.randomUUID().toString().replace("-", "")
            val secret = LedgerInviteCode.newSecret()
            families[id] = Family(2, secret, mutableSetOf(userId))
            return LedgerInvite(id, secret)
        }

        override suspend fun joinFamily(userId: String, invite: LedgerInvite) {
            if (offline) throw LedgerFailureException(LedgerFailure.NO_CONNECTION)
            val family = families[invite.familyId]
            if (family == null || family.schema != 2L) {
                throw LedgerFailureException(LedgerFailure.INCOMPATIBLE_FAMILY)
            }
            if (family.invite != invite.secret) throw LedgerFailureException(LedgerFailure.INVALID_INVITE)
            family.members.add(userId)
        }

        override suspend fun restoreFamily(userId: String, familyId: String): FamilyRestore {
            restoreCalls++
            if (offline) return FamilyRestore.Offline
            val family = families[familyId] ?: return FamilyRestore.Missing
            if (family.schema != 2L) return FamilyRestore.Incompatible
            if (userId !in family.members) return FamilyRestore.AccessDenied
            return FamilyRestore.Ready(LedgerInvite(familyId, family.invite))
        }

        override suspend fun leaveFamily(userId: String, familyId: String) {
            families[familyId]?.members?.remove(userId)
        }

        fun add(id: String, schema: Long, members: Set<String>): LedgerInvite {
            val invite = LedgerInvite(id, LedgerInviteCode.newSecret())
            families[id] = Family(schema, invite.secret, members.toMutableSet())
            return invite
        }
    }

    @Before
    fun prepare() {
        cloud = MemoryCloud()
        gateway = FakeGateway()
        provider = LedgerDatabaseProvider(app)
        selection = LedgerSelectionStore(app)
        for (name in listOf("ledger-version", "ledger-selection", "expeysi_prefs")) {
            app.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
        accounts = FakeAccounts(userA)
    }

    @After
    fun tearDown() = runBlocking(Dispatchers.IO) {
        manager?.shutdown()
        manager = null
    }

    private fun create(): LedgerSessionManager {
        val session = LedgerSession(
            versionCache = app.getSharedPreferences("ledger-version", Context.MODE_PRIVATE),
            fetchMinimum = { 4L },
            databases = provider,
            cloud = { cloud },
        )
        return LedgerSessionManager(accounts, session, gateway, provider, selection, app).also { manager = it }
    }

    private suspend fun awaitFamily(): SessionState.Family = withTimeout(8_000) {
        manager!!.state.first { it is SessionState.Family } as SessionState.Family
    }

    private suspend fun awaitState(predicate: (SessionState) -> Boolean): SessionState = withTimeout(8_000) {
        manager!!.state.first(predicate)
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeout(8_000) {
            while (!condition()) delay(10)
        }
    }

    private fun content(book: UUID): List<Stream> = Kind.entries.filter { it != Kind.BOOK }.map { Stream(it, book) }

    private suspend fun createFamilyAndBook(): Pair<String, UUID> {
        create()
        awaitState { it is SessionState.FamilyRequired }
        val invite = manager!!.createFamily()
        awaitFamily()
        val book = manager!!.createBook(
            name = "First",
            iconKey = "wallet",
            colorKey = "orange",
            seedAccounts = true,
            currency = "RUB",
            categories = seedTemplates(app),
            accountNames = listOf("Cash", "Card"),
        )
        waitUntil { cloud.has(Stream(Kind.BOOK), book) }
        awaitState { it is SessionState.Family && it.catalog.active.any { b -> b.id == book } }
        waitUntil { provider.open(userA, invite.familyId).dao().firstBook() == null }
        return invite.familyId to book
    }

    @Test
    fun l02SwitchCancelsOldSubscriptionAndKeepsLocalSelection() = runBlocking(Dispatchers.IO) {
        create()
        awaitState { it is SessionState.FamilyRequired }
        val invite = manager!!.createFamily()
        awaitFamily()
        val first = manager!!.createBook("A", "wallet", "orange", true, "RUB", seedTemplates(app), listOf("Cash", "Card"))
        val second = manager!!.createBook("B", "star", "blue", false, "RUB", seedTemplates(app), emptyList())
        waitUntil { cloud.has(Stream(Kind.BOOK), first) && cloud.has(Stream(Kind.BOOK), second) }
        awaitState { it is SessionState.Family && it.catalog.active.size == 2 }

        manager!!.showBook(first)
        awaitState { it is SessionState.Family && it.catalog.activeBookId == first && it.catalog.readingBookId == first }
        waitUntil { cloud.active.containsAll(content(first) + Stream(Kind.BOOK)) }
        assertTrue(cloud.active.none { it.book == second })
        assertEquals(first, selection.activeBook(userA, invite.familyId))

        manager!!.showBook(second)
        awaitState { it is SessionState.Family && it.catalog.activeBookId == second && it.catalog.readingBookId == second }
        waitUntil { cloud.active.containsAll(content(second)) && cloud.active.none { it.book == first } }
        assertEquals(second, selection.activeBook(userA, invite.familyId))

        manager!!.closeBook()
        awaitState { it is SessionState.Family && it.catalog.readingBookId == null && it.catalog.activeBookId == second }
        // РќР° СЃРїРёСЃРєРµ РѕСЃС‚Р°С‘С‚СЃСЏ РїРѕРґРїРёСЃРєР° РЅР° РєР°С‚Р°Р»РѕРі Рё РІС‹Р±СЂР°РЅРЅСѓСЋ РєРЅРёРіСѓ, РЅРѕ РЅРµ РЅР° РІСЃРµ РєРЅРёРіРё.
        waitUntil { cloud.active.containsAll(content(second)) && cloud.active.none { it.book == first } }
    }

    @Test
    fun referencesFollowObservedBookAndAreClearedOnSwitch() = runBlocking(Dispatchers.IO) {
        create()
        awaitState { it is SessionState.FamilyRequired }
        val invite = manager!!.createFamily()
        awaitFamily()
        val first = manager!!.createBook("First", "wallet", "orange", true, "RUB", seedTemplates(app), listOf("Cash", "Card"))
        val second = manager!!.createBook("Second", "star", "blue", false, "RUB", seedTemplates(app), emptyList())
        waitUntil { cloud.has(Stream(Kind.BOOK), first) && cloud.has(Stream(Kind.BOOK), second) }
        awaitState { it is SessionState.Family && it.catalog.active.size == 2 }

        manager!!.showBook(first)
        awaitState {
            it is SessionState.Family &&
                it.catalog.readingBookId == first &&
                it.catalog.accounts.size == 2 &&
                it.catalog.categories.size == 13
        }
        assertEquals(2, provider.open(userA, invite.familyId).dao().accounts(first).size)
        manager!!.createAccount(first, "Extra", "USD", "savings", "green", 0)
        awaitState { it is SessionState.Family && it.catalog.accounts.size == 3 }
        assertEquals(3, provider.open(userA, invite.familyId).dao().accounts(first).size)

        // Переключение книги очищает справочники прежней книги и загружает только новую.
        manager!!.showBook(second)
        awaitState {
            it is SessionState.Family &&
                it.catalog.readingBookId == second &&
                it.catalog.accounts.isEmpty() &&
                it.catalog.categories.size == 13
        }
        assertEquals(3, provider.open(userA, invite.familyId).dao().accounts(first).size)
        assertEquals(0, provider.open(userA, invite.familyId).dao().accounts(second).size)

        manager!!.showBook(first)
        awaitState { it is SessionState.Family && it.catalog.readingBookId == first && it.catalog.accounts.size == 3 }
        Unit
    }

    @Test
    fun operationsFollowObservedBookAndKeepOpeningOut() = runBlocking(Dispatchers.IO) {
        val (familyId, first) = createFamilyAndBook()
        manager!!.showBook(first)
        awaitState {
            it is SessionState.Family &&
                it.catalog.readingBookId == first &&
                it.catalog.accounts.size == 2 &&
                it.catalog.categories.size == 13 &&
                it.catalog.operations.isEmpty()
        }
        val dao = provider.open(userA, familyId).dao()
        // Начальный остаток нового счёта — не операция и в список операций не попадает.
        manager!!.createAccount(first, "Opening", "RUB", "wallet", "orange", 5_000_000)
        awaitState { it is SessionState.Family && it.catalog.accounts.size == 3 }
        assertTrue((manager!!.state.value as SessionState.Family).catalog.operations.isEmpty())

        val cash = dao.accounts(first).single { it.name == "Cash" }
        val food = dao.categories(first).first { it.role == CategoryRole.NONE && it.direction == Direction.EXPENSE }
        val date = LocalDate.of(2026, 12, 22)
        val amount = LedgerMoney(12_000_000, "RUB")
        val id = manager!!.saveExpense(first, null, cash.id, amount, listOf(AllocationPart(food.id, amount)), date, "From manager")
        waitUntil { manager!!.state.value.let { it is SessionState.Family && it.catalog.operations.size == 1 } }
        val created = (manager!!.state.value as SessionState.Family).catalog.operations.single()
        assertEquals(id, created.id)
        assertEquals(EventType.EXPENSE, created.type)
        assertEquals(date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), created.date)
        assertEquals("From manager", created.note)
        assertEquals(listOf(OperationMovement(cash.id, -12_000_000, "RUB")), created.accountMovements)
        assertEquals(
            listOf(OperationAllocation(food.id, 12_000_000, "RUB", Direction.EXPENSE, AllocationRole.REGULAR)),
            created.categoryAllocations,
        )
        assertTrue(created.updatedAt > 0L)

        // Правка через менеджер обновляет наблюдение; id сохраняется, версия растёт.
        val editedAmount = LedgerMoney(15_000_000, "RUB")
        manager!!.saveExpense(first, id, cash.id, editedAmount, listOf(AllocationPart(food.id, editedAmount)), date, "Edited")
        waitUntil {
            manager!!.state.value.let {
                it is SessionState.Family && it.catalog.operations.singleOrNull()?.note == "Edited"
            }
        }
        val edited = (manager!!.state.value as SessionState.Family).catalog.operations.single()
        assertEquals(id, edited.id)
        assertEquals(-15_000_000L, edited.accountMovements.single().amountMinor)
        assertTrue(edited.updatedAt > created.updatedAt)

        // Вторая книга: переключение очищает операции прежней книги, возврат — восстанавливает.
        val second = manager!!.createBook("Second", "star", "blue", false, "RUB", seedTemplates(app), emptyList())
        waitUntil { cloud.has(Stream(Kind.BOOK), second) }
        awaitState { it is SessionState.Family && it.catalog.active.size == 2 }
        manager!!.showBook(second)
        awaitState {
            it is SessionState.Family &&
                it.catalog.readingBookId == second &&
                it.catalog.accounts.isEmpty() &&
                it.catalog.operations.isEmpty()
        }
        manager!!.showBook(first)
        awaitState { it is SessionState.Family && it.catalog.readingBookId == first && it.catalog.operations.size == 1 }

        // Удаление исключает операцию из наблюдения и из остатка.
        manager!!.deleteOperation(first, id)
        awaitState { it is SessionState.Family && it.catalog.operations.isEmpty() }
        assertEquals(0L, dao.balance(first, cash.id))
    }

    @Test
    fun pendingSyncSurvivesBookSwitchAndIsSentOnRetry() = runBlocking(Dispatchers.IO) {
        val (familyId, first) = createFamilyAndBook()
        manager!!.showBook(first)
        waitUntil { cloud.active.containsAll(content(first)) }
        val firstPublishes = cloud.publishCount(Stream(Kind.BOOK), first)
        assertTrue(firstPublishes >= 1)

        cloud.offline = true
        val second = manager!!.createBook("Offline", "star", "purple", false, "RUB", seedTemplates(app), emptyList())
        awaitState { it is SessionState.Family && it.catalog.active.any { b -> b.id == second } }
        val dao = provider.open(userA, familyId).dao()
        waitUntil { dao.book(second)?.revision?.pendingSync == true }
        assertFalse(cloud.has(Stream(Kind.BOOK), second))

        manager!!.showBook(first)
        awaitState { it is SessionState.Family && it.catalog.activeBookId == first && it.catalog.readingBookId == first }
        assertTrue("pending РЅРµ С‚РµСЂСЏРµС‚СЃСЏ РїСЂРё СЃРјРµРЅРµ РєРЅРёРіРё", dao.book(second)?.revision?.pendingSync == true)
        assertEquals(second, dao.firstBook()?.id)

        cloud.offline = false
        manager!!.retry()
        waitUntil { cloud.has(Stream(Kind.BOOK), second) }
        waitUntil { dao.book(second)?.revision?.pendingSync == false }
        assertEquals(1, cloud.rowsFor(Stream(Kind.BOOK)).count { it.id == second })
        // Подтверждённая книга не отправляется повторно при retry/смене подписки.
        assertEquals(firstPublishes, cloud.publishCount(Stream(Kind.BOOK), first))
    }

    @Test
    fun accountSwitchAndLeaveStopSubscriptionsAndDoNotLeakData() = runBlocking(Dispatchers.IO) {
        val (familyId, book) = createFamilyAndBook()
        manager!!.showBook(book)
        waitUntil { cloud.active.containsAll(content(book)) }
        assertNotNull(provider.currentUserId())

        manager!!.signOut()
        awaitState { it is SessionState.SignedOut }
        waitUntil { cloud.active.isEmpty() }
        assertNull(provider.currentUserId())
        assertNull(selection.familyId(userB))

        // Р”СЂСѓРіРѕР№ Р°РєРєР°СѓРЅС‚ РЅРµ РЅР°СЃР»РµРґСѓРµС‚ СЃРµРјСЊСЋ, РєРЅРёРіСѓ Рё РѕС‚РєСЂС‹С‚С‹Рµ РїРѕРґРїРёСЃРєРё РїСЂРµРґС‹РґСѓС‰РµРіРѕ.
        accounts.currentUserId.value = userB
        awaitState { it is SessionState.FamilyRequired }
        assertNull(selection.familyId(userB))
        assertTrue(cloud.active.isEmpty())

        // Р’РѕР·РІСЂР°С‚ РїСЂРµР¶РЅРµРіРѕ Р°РєРєР°СѓРЅС‚Р° РІРѕСЃСЃС‚Р°РЅР°РІР»РёРІР°РµС‚ С‚РѕР»СЊРєРѕ РµРіРѕ Р»РѕРєР°Р»СЊРЅС‹Р№ РІС‹Р±РѕСЂ.
        accounts.currentUserId.value = userA
        val restored = awaitFamily()
        assertEquals(familyId, restored.familyId)
        assertEquals(book, restored.catalog.activeBookId)
        waitUntil { cloud.active.containsAll(content(book)) }

        manager!!.leaveFamily()
        awaitState { it is SessionState.FamilyRequired }
        waitUntil { cloud.active.isEmpty() }
        assertNull(provider.currentUserId())
        assertNull(selection.familyId(userA))
        assertNull(selection.activeBook(userA, familyId))
        assertFalse(userA in requireNotNull(gateway.families[familyId]).members)
        assertTrue(cloud.active.isEmpty())
    }

    @Test
    fun legacyAndOldFamilyIdsAreNeverConnectedAutomatically() = runBlocking(Dispatchers.IO) {
        val legacyId = "legacy" + UUID.randomUUID().toString().replace("-", "")
        val legacyInvite = gateway.add(legacyId, schema = 1, members = setOf(userA))
        app.getSharedPreferences("expeysi_prefs", Context.MODE_PRIVATE)
            .edit().putString("family_id", legacyId).commit()

        create()
        awaitState { it is SessionState.FamilyRequired }
        assertEquals(0, gateway.restoreCalls)
        assertTrue(cloud.active.isEmpty())

        // Р”Р°Р¶Рµ РµСЃР»Рё СЃРѕРІСЂРµРјРµРЅРЅС‹Р№ СѓРєР°Р·Р°С‚РµР»СЊ РІС‹Р±РѕСЂР° РїРѕРІСЂРµР¶РґС‘РЅ Рё РІРµРґС‘С‚ РЅР° legacy-СЃРµРјСЊСЋ,
        // РѕРЅР° РЅРµ РїРѕРґРєР»СЋС‡Р°РµС‚СЃСЏ Рё Р»РѕРєР°Р»СЊРЅС‹Р№ РІС‹Р±РѕСЂ РѕС‡РёС‰Р°РµС‚СЃСЏ.
        selection.saveFamily(userA, legacyId, legacyInvite.secret, verified = true)
        manager!!.retry()
        awaitState { it is SessionState.FamilyRequired && selection.familyId(userA) == null }
        assertTrue(gateway.restoreCalls >= 1)
        assertNull(selection.familyId(userA))
        assertTrue(cloud.active.isEmpty())
    }

    @Test
    fun emptyFamilyDoesNotAutoSeedAndJoinUsesInviteSecret() = runBlocking(Dispatchers.IO) {
        create()
        awaitState { it is SessionState.FamilyRequired }
        val invite = manager!!.createFamily()
        awaitFamily()
        waitUntil { manager!!.state.value.let { it is SessionState.Family && it.catalog.catalogLoaded } }
        // РќРё РєРЅРёРі, РЅРё СЃС‡РµС‚РѕРІ, РЅРё РєР°С‚РµРіРѕСЂРёР№ Р±РµР· СЏРІРЅРѕР№ РєРѕРјР°РЅРґС‹.
        val dao = provider.open(userA, invite.familyId).dao()
        assertTrue(dao.observeBooks().first().isEmpty())
        assertTrue(cloud.active.none { it.book != null })
        assertNull(selection.activeBook(userA, invite.familyId))

        manager!!.signOut()
        awaitState { it is SessionState.SignedOut }
        accounts.currentUserId.value = userB
        awaitState { it is SessionState.FamilyRequired }

        val bad = runCatching { manager!!.joinFamily("not-an-invite") }.exceptionOrNull()
        assertTrue((bad as? LedgerFailureException)?.failure == LedgerFailure.INVALID_INVITE)

        manager!!.joinFamily(invite.link())
        val joined = awaitFamily()
        assertEquals(invite.familyId, joined.familyId)
        assertTrue(userB in requireNotNull(gateway.families[invite.familyId]).members)
        assertEquals(invite.code, joined.invite.code)
        // Р’С‹Р±РѕСЂ Р°РєС‚РёРІРЅРѕР№ РєРЅРёРіРё РїРµСЂРІРѕРіРѕ СѓС‡Р°СЃС‚РЅРёРєР° РЅРµ РїРµСЂРµРЅРѕСЃРёС‚СЃСЏ РІС‚РѕСЂРѕРјСѓ.
        assertNull(selection.activeBook(userB, invite.familyId))
    }

    @Test
    fun offlineRestoreNeedsPreviousVerification() = runBlocking(Dispatchers.IO) {
        val familyId = "family" + UUID.randomUUID().toString().replace("-", "")
        val invite = gateway.add(familyId, schema = 2, members = setOf(userA))
        selection.saveFamily(userA, familyId, invite.secret, verified = false)
        gateway.offline = true
        cloud.offline = true

        create()
        awaitState { it is SessionState.FirstConnection }
        assertNull(provider.currentUserId())

        gateway.offline = false
        cloud.offline = false
        manager!!.retry()
        val family = awaitFamily()
        assertEquals(familyId, family.familyId)
        assertTrue(selection.isVerified(userA, familyId))
        waitUntil { cloud.active.contains(Stream(Kind.BOOK)) }

        // РџРѕСЃР»Рµ СѓСЃРїРµС€РЅРѕРіРѕ РІС…РѕРґР° РѕС„Р»Р°Р№РЅ-РІРѕР·РІСЂР°С‚ СЂР°Р·СЂРµС€С‘РЅ РїРѕ РїРѕСЃР»РµРґРЅРµРјСѓ РїРѕРґС‚РІРµСЂР¶РґРµРЅРёСЋ.
        manager!!.signOut()
        awaitState { it is SessionState.SignedOut }
        // Даём сборщику UID обработать null до нового входа тем же аккаунтом.
        delay(100)
        gateway.offline = true
        cloud.offline = true
        accounts.currentUserId.value = userA
        val offline = awaitFamily()
        assertEquals(familyId, offline.familyId)
        waitUntil {
            manager!!.state.value.let { it is SessionState.Family && it.catalog.catalogIssue == LoadIssue.NO_CONNECTION }
        }
    }
}

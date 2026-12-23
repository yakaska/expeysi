package com.expeysi.app.data.ledger

import android.app.Application
import android.content.Context
import com.expeysi.sync.Admission
import com.expeysi.sync.Temporary
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LedgerSessionTest {
    private val context: Application get() = RuntimeEnvironment.getApplication()
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var databases: LedgerDatabaseProvider
    private var minimum: Long = 4
    private var calls = 0
    private var failure: Throwable? = null

    private fun session() = LedgerSession(
        versionCache = prefs,
        fetchMinimum = {
            calls++
            failure?.let { throw it }
            minimum
        },
        databases = databases,
        cloud = { MemoryCloud() },
    )

    @Before
    fun prepare() {
        prefs = context.getSharedPreferences("ledger-version-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        databases = LedgerDatabaseProvider(context)
        minimum = 4
        calls = 0
        failure = null
    }

    @Test
    fun s10AdmissionComparesNumbersAndEqualityIsAllowed() = runBlocking {
        val session = session()
        assertEquals(Admission.UPDATE, session.access(3, now = 1_000))
        assertEquals(Admission.ALLOW, session.access(4, now = 2_000))
        assertEquals(Admission.ALLOW, session.access(5, now = 3_000))
        assertEquals(1, calls)
    }

    @Test
    fun s10CacheIsUsedForOneHourWithoutNetwork() = runBlocking {
        val session = session()
        assertEquals(Admission.ALLOW, session.access(4, now = 10_000))
        assertEquals(1, calls)

        failure = Temporary()
        // В пределах часа кэш отвечает без обращения к сети.
        assertEquals(Admission.ALLOW, session.access(4, now = 10_000 + 3_599_999))
        assertEquals(1, calls)
    }

    @Test
    fun s10OfflineAfterExpiryKeepsLastConfirmedMinimum() = runBlocking {
        val session = session()
        assertEquals(Admission.ALLOW, session.access(4, now = 10_000))
        failure = Temporary()
        assertEquals(Admission.ALLOW, session.access(4, now = 10_000 + 3_600_000))
        assertEquals(Admission.UPDATE, session.access(3, now = 10_000 + 7_200_000))
        // Офлайн-ответ с истёкшим кэшем не обновляет checked, поэтому каждое
        // последующее обращение снова пытается получить подтверждение по сети.
        assertEquals(3, calls)
        // Последнее подтверждённое ограничение не затёрто временным сбоем.
        assertEquals(4L, prefs.getLong("minimum", -1))
    }

    @Test
    fun s10FirstConnectionWithoutCacheIsNotAllowed() = runBlocking {
        val session = session()
        failure = Temporary()
        assertEquals(Admission.FIRST_CONNECTION, session.access(4, now = 5_000))
        assertEquals(Admission.FIRST_CONNECTION, session.access(99, now = 6_000))
        assertTrue(!prefs.contains("minimum"))
        assertNull(databases.currentUserId())
    }

    @Test
    fun observeDoesNotOpenDatabaseWhenAdmissionRejects() = runBlocking {
        val session = session()
        failure = Temporary()
        val result = session.observe(
            code = 4,
            user = "u1",
            family = "f1",
            book = UUID.randomUUID(),
            status = {},
        )
        assertEquals(Admission.FIRST_CONNECTION, result)
        assertNull(databases.currentUserId())
    }

    @Test
    fun missingConfigurationIsAnErrorNotAFakeMinimum() = runBlocking {
        val session = session()
        failure = IllegalArgumentException("minVersionCode is missing")
        val error = runCatching { session.access(4, now = 1_000) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertNull(databases.currentUserId())
    }
}

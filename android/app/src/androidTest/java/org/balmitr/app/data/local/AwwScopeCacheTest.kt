package org.balmitr.app.data.local

import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.CentreAccessRevokedException
import org.balmitr.app.data.isConnectivityFailure
import org.balmitr.app.data.network.SessionSnapshot
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.net.UnknownHostException
import java.security.KeyStore
import java.util.UUID
import javax.net.ssl.SSLHandshakeException

class AwwScopeCacheTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "test.aww." + UUID.randomUUID()
    private val cache = AwwScopeCache(context, name)
    private fun token(seconds: Long): SessionSnapshot {
        val exp = System.currentTimeMillis() / 1000 + seconds
        val body = Base64.encodeToString("""{"exp":$exp}""".toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP)
        return SessionSnapshot("test.$body.one", 1)
    }
    private val worker = ChildScope("7", "aww", listOf(CentreAccess("a", "Synthetic centre")), token(300))

    @After fun cleanup() {
        cache.clear()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(name) }
    }

    @Test fun reopenRestoresOnlyVerifiedCentresWithSameToken() {
        cache.replace(worker)
        val encrypted = context.getSharedPreferences(name, 0).getString("session", null)
        assertFalse(requireNotNull(encrypted).contains("Synthetic centre"))
        val restarted = worker.session.copy(generation = 0L)
        assertEquals(worker.copy(session = restarted), AwwScopeCache(context, name).restore(restarted))
    }

    @Test fun changedTokenCannotReopenThePreviousAccount() {
        cache.replace(worker)
        assertNull(cache.restore(SessionSnapshot(worker.session.access + "different", 1)))
        assertNull(cache.restore(worker.session))
    }

    @Test fun expiredOrMalformedTokenCannotPrimeOfflineAccess() {
        for (invalid in listOf(token(-60), SessionSnapshot("malformed", 1))) {
            cache.replace(worker)
            cache.replace(worker.copy(session = invalid))
            assertNull(cache.restore(worker.session))
            assertNull(cache.restore(invalid))
        }
    }

    @Test fun removedCentresAndRoleChangesInvalidateAccess() {
        for (changed in listOf(worker.copy(centres = emptyList()), worker.copy(role = "supervisor"),
            worker.copy(role = "caregiver"), worker.copy(role = "admin"))) {
            cache.replace(worker)
            cache.replace(changed)
            assertNull(AwwScopeCache(context, name).restore(worker.session))
        }
        cache.replace(worker)
        cache.clear()
        assertNull(AwwScopeCache(context, name).restore(worker.session))
    }

    @Test fun onlyConnectivityFailuresPermitOfflineFallback() {
        assertTrue(UnknownHostException().isConnectivityFailure())
        assertTrue(java.net.ConnectException().isConnectivityFailure())
        assertTrue(java.net.SocketTimeoutException().isConnectivityFailure())
        assertFalse(SSLHandshakeException("untrusted").isConnectivityFailure())
        assertFalse(CentreAccessRevokedException().isConnectivityFailure())
        assertFalse(java.io.IOException("Session changed").isConnectivityFailure())
    }
}

package org.balmitr.app.data.network

import org.balmitr.app.data.local.SessionTokenStore
import org.balmitr.app.data.local.TokenPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class RefreshCoordinatorTest {
    private class MemoryStore(var value: TokenPair?) : SessionTokenStore {
        override fun read() = value
        override fun save(tokens: TokenPair) { value = tokens }
        override fun clear() { value = null }
    }

    @Test fun parallelUnauthorizedResponsesRotateOnlyOnce() {
        val store = MemoryStore(TokenPair("old", "refresh-old"))
        val calls = AtomicInteger()
        val coordinator = RefreshCoordinator(store) {
            calls.incrementAndGet()
            RefreshResponse.Success(TokenPair("new", "refresh-new"))
        }
        val start = CountDownLatch(1)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val results = (1..2).map { pool.submit<RefreshOutcome> { start.await(); coordinator.afterUnauthorized("old") } }
            start.countDown()
            results.forEach { assertEquals(RefreshOutcome.Retry("new"), it.get(5, TimeUnit.SECONDS)) }
            assertEquals(1, calls.get())
            assertEquals(TokenPair("new", "refresh-new"), store.value)
        } finally {
            pool.shutdownNow()
        }
    }

    @Test fun rejectedRefreshClearsSessionButNetworkFailureDoesNot() {
        val pair = TokenPair("old", "refresh-old")
        val store = MemoryStore(pair)
        assertEquals(RefreshOutcome.TemporarilyUnavailable, RefreshCoordinator(store) { RefreshResponse.Unavailable }.afterUnauthorized("old"))
        assertEquals(pair, store.value)
        assertEquals(RefreshOutcome.TemporarilyUnavailable, RefreshCoordinator(store) { throw java.io.IOException("offline") }.afterUnauthorized("old"))
        assertEquals(pair, store.value)
        assertEquals(RefreshOutcome.SessionExpired, RefreshCoordinator(store) { RefreshResponse.Rejected }.afterUnauthorized("old"))
        assertNull(store.value)
    }

    @Test fun signedOutSessionCannotBeRefreshedByAnOldRequest() {
        val store = MemoryStore(TokenPair("old", "refresh-old"))
        val calls = AtomicInteger()
        val coordinator = RefreshCoordinator(store) {
            calls.incrementAndGet()
            RefreshResponse.Success(TokenPair("new", "refresh-new"))
        }
        coordinator.clearSession()
        assertEquals(RefreshOutcome.SessionExpired, coordinator.afterUnauthorized("old"))
        assertEquals(0, calls.get())
        assertNull(store.value)
    }

    @Test fun cannotOverwriteExistingSessionAndLogoutClearsIt() {
        val pair = TokenPair("old", "refresh-old")
        val store = MemoryStore(pair)
        val coordinator = RefreshCoordinator(store) { RefreshResponse.Unavailable }
        assertEquals(false, coordinator.saveNewSession(TokenPair("different", "different-refresh")))
        assertEquals(pair, store.value)
        assertEquals(false, coordinator.signOut { false })
        assertNull(store.value)
    }

    @Test fun oldRequestCannotRetryUnderAnotherAccount() {
        val store = MemoryStore(TokenPair("first", "first-refresh"))
        val coordinator = RefreshCoordinator(store) { RefreshResponse.Unavailable }
        val old = coordinator.snapshot()!!
        coordinator.clearSession()
        coordinator.saveNewSession(TokenPair("second", "second-refresh"))
        assertEquals(RefreshOutcome.SessionExpired, coordinator.afterUnauthorized(old.access, old.generation))
        assertEquals(TokenPair("second", "second-refresh"), store.value)
    }
}

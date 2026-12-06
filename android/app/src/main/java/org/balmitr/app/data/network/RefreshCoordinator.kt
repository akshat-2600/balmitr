package org.balmitr.app.data.network

import org.balmitr.app.data.local.SessionTokenStore
import org.balmitr.app.data.local.TokenPair
import java.io.IOException

sealed interface RefreshResponse {
    data class Success(val tokens: TokenPair) : RefreshResponse
    data object Rejected : RefreshResponse
    data object Unavailable : RefreshResponse
}

sealed interface RefreshOutcome {
    data class Retry(val access: String) : RefreshOutcome {
        override fun toString(): String = "Retry([redacted])"
    }
    data object SessionExpired : RefreshOutcome
    data object TemporarilyUnavailable : RefreshOutcome
}

data class SessionSnapshot(val access: String, val generation: Long) {
    override fun toString(): String = "SessionSnapshot([redacted])"
}

/** Use exactly one coordinator per active session; transport must not use its own authenticator. */
class RefreshCoordinator(
    private val store: SessionTokenStore,
    private val refresh: (String) -> RefreshResponse,
) {
    private val lock = Any()
    private var generation = 0L

    fun afterUnauthorized(failedAccess: String, expectedGeneration: Long? = null): RefreshOutcome = synchronized(lock) {
        if (expectedGeneration != null && expectedGeneration != generation) return@synchronized RefreshOutcome.SessionExpired
        val current = store.read() ?: return@synchronized RefreshOutcome.SessionExpired
        if (current.access != failedAccess) return@synchronized RefreshOutcome.Retry(current.access)
        val response = try { refresh(current.refresh) } catch (_: IOException) {
            return@synchronized RefreshOutcome.TemporarilyUnavailable
        }
        when (response) {
            is RefreshResponse.Success -> {
                if (response.tokens.access.isBlank() || response.tokens.refresh.isBlank()) {
                    return@synchronized RefreshOutcome.TemporarilyUnavailable
                }
                try {
                    store.save(response.tokens)
                } catch (_: Exception) {
                    store.clear()
                    generation++
                    return@synchronized RefreshOutcome.SessionExpired
                }
                RefreshOutcome.Retry(response.tokens.access)
            }
            RefreshResponse.Rejected -> {
                store.clear()
                generation++
                RefreshOutcome.SessionExpired
            }
            RefreshResponse.Unavailable -> RefreshOutcome.TemporarilyUnavailable
        }
    }

    /** Sign-out must use this same coordinator so it cannot race token rotation. */
    fun clearSession() = synchronized(lock) { store.clear(); generation++ }

    fun saveNewSession(tokens: TokenPair): Boolean = synchronized(lock) {
        if (store.read() != null) return@synchronized false
        store.save(tokens)
        generation++
        true
    }

    fun current(): TokenPair? = synchronized(lock) { store.read() }

    fun snapshot(): SessionSnapshot? = synchronized(lock) { store.read()?.let { SessionSnapshot(it.access, generation) } }

    /** The remote operation and local clearing share the refresh lock. */
    fun signOut(revoke: (TokenPair) -> Boolean): Boolean = synchronized(lock) {
        val current = store.read() ?: return@synchronized true
        val revoked = try { revoke(current) } catch (_: IOException) { false }
        store.clear()
        generation++
        revoked
    }
}

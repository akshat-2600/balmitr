package org.balmitr.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.CentreAccessRevokedException
import org.balmitr.app.data.ChildDraft
import org.balmitr.app.data.ChildRepository
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.FoodRepository
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.network.NetworkModule
import org.balmitr.app.data.network.SessionManager

data class ChildScreenState(val scope: ChildScope? = null, val centre: CentreAccess? = null,
                            val children: List<ChildEntity> = emptyList(), val message: String = "",
                            val busy: Boolean = false, val foodCacheStatus: String = "not_loaded")

class ChildViewModel(application: Application) : AndroidViewModel(application) {
    private val session = SessionManager.get(application)
    private val api = NetworkModule.childApi(NetworkModule.retrofit(NetworkModule.client(application)))
    private val databases = AccountDatabaseFactory(application)
    private val repository = ChildRepository(api, session, databases)
    private val foodRepository = FoodRepository(api, repository, databases)
    private val mutable = MutableStateFlow(ChildScreenState())
    private var activeJob: Job? = null
    private var foodJob: Job? = null
    val state = mutable.asStateFlow()

    fun clearSensitiveState() {
        activeJob?.cancel()
        activeJob = null
        foodJob?.cancel()
        foodJob = null
        mutable.value = ChildScreenState()
    }

    fun load() {
        clearSensitiveState()
        run {
            val scope = repository.authorize()
            val centre = scope.centres.firstOrNull()
            ChildScreenState(scope, centre, if (centre == null) emptyList() else repository.cached(scope, centre),
                if (centre == null) "No centre is assigned to this account." else "")
        }
    }

    fun select(centre: CentreAccess) = run {
        val scope = mutable.value.scope ?: throw IllegalStateException("Sign in again.")
        ChildScreenState(scope, centre, repository.cached(scope, centre))
    }

    fun save(draft: ChildDraft) = run {
        val current = mutable.value
        val scope = current.scope ?: throw IllegalStateException("Sign in again.")
        val centre = current.centre ?: throw IllegalStateException("No centre selected.")
        repository.save(scope, centre, draft)
        current.copy(children = repository.cached(scope, centre), message = "Saved on this device; sync is pending.")
    }

    fun sync() = run {
        val current = mutable.value
        val scope = current.scope ?: throw IllegalStateException("Sign in again.")
        val centre = current.centre ?: throw IllegalStateException("No centre selected.")
        val count = repository.syncPending(scope, centre)
        current.copy(children = repository.cached(scope, centre), message = "$count registration(s) synced.")
    }

    fun fetch() = run {
        val current = mutable.value
        val scope = current.scope ?: throw IllegalStateException("Sign in again.")
        val centre = current.centre ?: throw IllegalStateException("No centre selected.")
        val count = repository.fetchRemote(scope, centre)
        current.copy(children = repository.cached(scope, centre), message = "$count new registration(s) loaded.")
    }

    private fun run(operation: suspend () -> ChildScreenState) {
        if (mutable.value.busy) return
        mutable.value = mutable.value.copy(busy = true, message = "")
        activeJob = viewModelScope.launch {
            try {
                val next = withContext(Dispatchers.IO) { operation() }
                if (next.scope != null && !session.isCurrent(next.scope.session)) {
                    mutable.value = ChildScreenState(message = "Session expired or changed. Sign in again.")
                } else {
                    mutable.value = next.copy(busy = false)
                    if (next.scope != null && next.centre != null) loadFoodCatalogue(next.scope, next.centre)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: CentreAccessRevokedException) {
                mutable.value = ChildScreenState(message = "Centre access changed. Go back and reopen your centres.")
            } catch (_: Exception) {
                val scope = mutable.value.scope
                mutable.value = if (scope != null && !session.isCurrent(scope.session)) {
                    ChildScreenState(message = "Session expired or changed. Sign in again.")
                } else mutable.value.copy(busy = false, message = "Action failed. Check sign-in, centre access, dates and connectivity.")
            }
        }
    }

    private fun loadFoodCatalogue(scope: ChildScope, centre: CentreAccess) {
        foodJob?.cancel()
        mutable.value = mutable.value.copy(foodCacheStatus = "loading")
        foodJob = viewModelScope.launch {
            val status = try {
                withContext(Dispatchers.IO) { foodRepository.loadOrRefresh(scope, centre) }
                "available"
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                "unavailable"
            }
            if (session.isCurrent(scope.session) && mutable.value.scope == scope && mutable.value.centre == centre) {
                mutable.value = mutable.value.copy(foodCacheStatus = status)
            }
        }
    }
}

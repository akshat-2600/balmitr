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
import org.balmitr.app.data.CachedFoods
import org.balmitr.app.data.local.FoodNutrientEntity
import org.balmitr.app.data.CentreAccessRevokedException
import org.balmitr.app.data.ChildDraft
import org.balmitr.app.data.ChildRepository
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.SyncJobs
import org.balmitr.app.BuildConfig
import org.balmitr.app.R
import org.balmitr.app.data.FoodRepository
import org.balmitr.app.data.RiskRepository
import org.balmitr.app.data.RiskSnapshot
import org.balmitr.app.data.MealReply
import org.balmitr.app.data.MealRequest
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.ChildEntity
import org.balmitr.app.data.network.NetworkModule
import org.balmitr.app.data.network.SessionManager

data class ChildScreenState(val scope: ChildScope? = null, val centre: CentreAccess? = null,
                            val children: List<ChildEntity> = emptyList(), val message: String = "",
                            val busy: Boolean = false, val foodCacheStatus: String = "not_loaded",
                            val catalogue: CachedFoods? = null, val rosterFailed: Boolean = false)

class ChildViewModel(application: Application) : AndroidViewModel(application) {
    private val session = SessionManager.get(application)
    private val retrofit = NetworkModule.retrofit(NetworkModule.client(application))
    private val api = NetworkModule.childApi(retrofit)
    private val family = org.balmitr.app.data.FamilyRepository(
        retrofit.create(org.balmitr.app.data.FamilyApi::class.java), session,
        org.balmitr.app.data.local.FamilyCache(application))
    private fun label(id: Int) = org.balmitr.app.data.Language.localized(getApplication<Application>()).getString(id)

    internal suspend fun familyPage(scope: ChildScope, language: String, code: String?) =
        withContext(Dispatchers.IO) {
            check(mutable.value.scope == scope)
            family.read(scope, language, code).also { check(mutable.value.scope == scope) }
        }

    internal suspend fun manageLink(scope: ChildScope, child: String, recipient: Long?) =
        withContext(Dispatchers.IO) {
            check(mutable.value.scope == scope && mutable.value.children.any { it.serverId == child })
            family.manage(scope, child, recipient).also { check(mutable.value.scope == scope) }
        }
    private val databases = AccountDatabaseFactory(application)
    private val repository = ChildRepository(api, session, databases)
    private val care = org.balmitr.app.data.CareRepository(
        retrofit.create(org.balmitr.app.data.network.CareApi::class.java), repository, databases)
    private val foodRepository = FoodRepository(api, repository, databases)
    private val mutable = MutableStateFlow(ChildScreenState())
    private val risks = RiskRepository(api, repository, databases)
    internal val analytics = org.balmitr.app.data.AnalyticsRepository(
        retrofit.create(org.balmitr.app.data.AnalyticsApi::class.java)
    ) { scope ->
        mutable.value.scope == scope && session.isCurrent(scope.session) &&
            scope.centres.none { SyncJobs.revoked(scope, it) }
    }

    internal suspend fun directoryGuardians(scope: ChildScope, centre: CentreAccess, child: String? = null) =
        withContext(Dispatchers.IO) { repository.directoryGuardians(scope, centre, child) }.also {
            check(mutable.value.scope == scope && mutable.value.centre == centre)
        }

    internal suspend fun dashboardVisits(scope: ChildScope, centre: CentreAccess, today: String) =
        withContext(Dispatchers.IO) { repository.dashboardVisits(scope, centre, today) }.also {
            check(mutable.value.scope == scope && mutable.value.centre == centre)
        }

    internal suspend fun loadRisk(scope: ChildScope, centre: CentreAccess): RiskSnapshot {
        try {
            val snapshot = withContext(Dispatchers.IO) { risks.load(scope, centre) }
            repository.checkScope(scope, centre)
            check(mutable.value.scope == scope && mutable.value.centre == centre)
            return snapshot
        } catch (e: CentreAccessRevokedException) {
            if (mutable.value.scope == scope && mutable.value.centre == centre) {
                clearSensitiveState()
                mutable.value = ChildScreenState(message = label(R.string.w8_changed))
            }
            throw e
        }
    }

    private var activeJob: Job? = null
    private var foodJob: Job? = null
    val state = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            SyncJobs.access.collect {
                val current = mutable.value
                val scope = current.scope ?: return@collect
                val centre = current.centre ?: return@collect
                if (SyncJobs.revoked(scope, centre)) revokeFoodAccess(scope, centre)
            }
        }
    }

    internal suspend fun <T> withCare(scope: ChildScope, centre: CentreAccess,
        action: suspend org.balmitr.app.data.CareRepository.() -> T): T {
        fun current() = mutable.value.scope == scope && mutable.value.centre == centre &&
            session.isCurrent(scope.session)
        try {
            check(current())
            val result = withContext(Dispatchers.IO) { care.action() }
            check(current())
            return result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (error is CentreAccessRevokedException || !session.isCurrent(scope.session))
                revokeFoodAccess(scope, centre)
            throw error
        }
    }

    internal suspend fun timelineMeasurements(scope: ChildScope, centre: CentreAccess, child: ChildEntity) =
        withCare(scope, centre) {
            fun eligible() = child in mutable.value.children && child.centreServerId == centre.id &&
                child.consentStatus == "recorded" && child.deletedAt == null && !child.serverId.isNullOrBlank()
            check(eligible())
            org.balmitr.app.data.MeasurementRepository(this@ChildViewModel.api, repository, this@ChildViewModel.databases)
                .cached(scope, centre, child.clientUuid).also { check(eligible()) }
        }

    internal suspend fun refreshCareChildren(scope: ChildScope, centre: CentreAccess) {
        val rows = withCare(scope, centre) { repository.cached(scope, centre) }
        mutable.value = mutable.value.copy(children = rows)
    }

    fun clearSensitiveState() {
        analytics.clear()
        activeJob?.cancel()
        activeJob = null
        foodJob?.cancel()
        foodJob = null
        mutable.value = ChildScreenState()
    }

    fun load() {
        clearSensitiveState()
        run {
            val scope = try {
                repository.authorize()
            } catch (offline: org.balmitr.app.data.ProfileOffline) {
                repository.offlineAwwScope()
                    ?: family.offlineScope(org.balmitr.app.data.Language.current(getApplication<Application>()))
                    ?: throw offline
            }
            if (scope.role == "caregiver") return@run ChildScreenState(scope = scope)
            val centre = scope.centres.firstOrNull()
            if (centre != null) restoreSync(scope, centre)
            SyncJobs.start(getApplication<Application>())
            ChildScreenState(scope, centre, if (centre == null) emptyList() else repository.cached(scope, centre),
                if (centre == null) label(R.string.w11_no_centre) else "")
        }
    }

    fun select(centre: CentreAccess) = run {
        val scope = mutable.value.scope ?: throw IllegalStateException("Sign in again.")
        restoreSync(scope, centre)
        ChildScreenState(scope, centre, repository.cached(scope, centre))
    }

    private suspend fun restoreSync(scope: ChildScope, centre: CentreAccess) {
        repository.checkScope(scope, centre)
        val db = databases.open(BuildConfig.BASE_URL, scope.userId)
        try {
            val old = SyncJobs.progress.value[scope.userId to centre.id]
            if (old?.phase != "running") {
                val phase = db.syncDao().mark(centre.id, "last_error")?.value ?: "idle"
                SyncJobs.publish(db, scope, centre, phase)
            }
        } finally { db.close() }
    }

    internal suspend fun refreshAfterSync(scope: ChildScope, centre: CentreAccess) {
        if (mutable.value.busy) return
        try {
            val rows = withContext(Dispatchers.IO) { repository.cached(scope, centre) }
            val current = mutable.value
            if (!current.busy && current.scope == scope && current.centre == centre && session.isCurrent(scope.session))
                mutable.value = current.copy(children = rows)
        } catch (e: CancellationException) {
            throw e
        } catch (_: CentreAccessRevokedException) {
            revokeFoodAccess(scope, centre)
        } catch (_: Exception) {
            if (!session.isCurrent(scope.session)) revokeFoodAccess(scope, centre)
        }
    }

    fun save(draft: ChildDraft) = run {
        val current = mutable.value
        val scope = current.scope ?: throw IllegalStateException("Sign in again.")
        val centre = current.centre ?: throw IllegalStateException("No centre selected.")
        repository.save(scope, centre, draft)
        current.copy(children = repository.cached(scope, centre), message = label(R.string.sync_saved))
    }

    fun sync() = run {
        val current = mutable.value
        val scope = current.scope ?: throw IllegalStateException("Sign in again.")
        val centre = current.centre ?: throw IllegalStateException("No centre selected.")
        try {
            repository.syncEngine.run(scope, centre)
        } catch (e: CentreAccessRevokedException) {
            throw e
        } catch (_: java.io.IOException) {
            SyncJobs.request(getApplication<Application>())
        }
        current.copy(children = repository.cached(scope, centre), message = "")
    }

    fun fetch() = runAction(roster = true) {
        val current = mutable.value
        val scope = current.scope ?: throw IllegalStateException("Sign in again.")
        val centre = current.centre ?: throw IllegalStateException("No centre selected.")
        repository.fetchRemote(scope, centre)
        current.copy(children = repository.cached(scope, centre), message = label(R.string.sync_updated))
    }

    private fun run(operation: suspend () -> ChildScreenState) = runAction(false, operation)

    private fun runAction(roster: Boolean, operation: suspend () -> ChildScreenState) {
        if (mutable.value.busy) return
        mutable.value = mutable.value.copy(busy = true, message = "", rosterFailed = false)
        activeJob = viewModelScope.launch {
            try {
                val next = withContext(Dispatchers.IO) { operation() }
                if (next.scope != null && !session.isCurrent(next.scope.session)) {
                    mutable.value = ChildScreenState(message = label(R.string.w11_expired))
                } else {
                    mutable.value = next.copy(busy = false)
                    if (next.scope != null && next.centre != null) loadFoodCatalogue(next.scope, next.centre)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: org.balmitr.app.data.ProfileOffline) {
                mutable.value = ChildScreenState(message = label(R.string.sync_offline_unlock_required))
            } catch (_: CentreAccessRevokedException) {
                mutable.value = ChildScreenState(message = label(R.string.w8_changed))
            } catch (_: Exception) {
                val scope = mutable.value.scope
                mutable.value = if (scope != null && !session.isCurrent(scope.session)) {
                    ChildScreenState(message = label(R.string.w11_expired))
                } else mutable.value.copy(busy = false, rosterFailed = roster,
                    message = if (roster) "" else label(R.string.w11_action_error))
            }
        }
    }

    fun refreshFoods() {
        val current = mutable.value
        if (current.busy || current.foodCacheStatus == "loading") return
        loadFoodCatalogue(current.scope ?: return, current.centre ?: return, refresh = true)
    }

    internal suspend fun foodDetails(id: String, version: String): List<FoodNutrientEntity> {
        val current = mutable.value
        val scope = requireNotNull(current.scope)
        val centre = requireNotNull(current.centre)
        val catalogue = requireNotNull(current.catalogue)
        require(catalogue.version == version && catalogue.items.any { it.foodId == id && it.reviewed })
        val rows = withContext(Dispatchers.IO) { foodRepository.nutrients(scope, centre, id) }
        check(mutable.value.catalogue === current.catalogue && session.isCurrent(scope.session))
        return rows
    }

    internal suspend fun guidance(child: ChildEntity, request: MealRequest): MealReply {
        val current = mutable.value
        val scope = current.scope ?: return MealReply.Denied
        val centre = current.centre ?: return MealReply.Denied
        if (child !in current.children || !canRequestMeal(child, centre.id)) return MealReply.Denied
        return try {
            val reply = withContext(Dispatchers.IO) { foodRepository.guidance(scope, centre, child, request) }
            if (!session.isCurrent(scope.session) || reply == MealReply.Expired) {
                revokeFoodAccess(scope, centre)
                MealReply.Denied
            } else if (mutable.value.centre != centre || child !in mutable.value.children) MealReply.Denied else reply
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: CentreAccessRevokedException) {
            revokeFoodAccess(scope, centre)
            MealReply.Denied
        } catch (_: Exception) {
            if (session.isCurrent(scope.session)) MealReply.Failed else MealReply.Denied
        }
    }

    private fun revokeFoodAccess(scope: ChildScope, centre: CentreAccess) {
        if (mutable.value.scope == scope && mutable.value.centre == centre) {
            repository.invalidateOfflineAccess(scope)
            clearSensitiveState()
            mutable.value = ChildScreenState(message = label(R.string.food_access_changed))
        }
    }

    private fun loadFoodCatalogue(scope: ChildScope, centre: CentreAccess, refresh: Boolean = false) {
        foodJob?.cancel()
        mutable.value = mutable.value.copy(foodCacheStatus = "loading")
        foodJob = viewModelScope.launch {
            val snapshot = try {
                withContext(Dispatchers.IO) {
                    if (refresh) foodRepository.refresh(scope, centre)
                    foodRepository.loadOrRefresh(scope, centre)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: CentreAccessRevokedException) {
                revokeFoodAccess(scope, centre)
                return@launch
            } catch (_: Exception) {
                null
            }
            if (session.isCurrent(scope.session) && mutable.value.scope == scope && mutable.value.centre == centre) {
                mutable.value = mutable.value.copy(
                    foodCacheStatus = if (snapshot == null) "unavailable" else "available",
                    catalogue = snapshot ?: mutable.value.catalogue
                )
            } else if (!session.isCurrent(scope.session)) {
                revokeFoodAccess(scope, centre)
            }
        }
    }
}

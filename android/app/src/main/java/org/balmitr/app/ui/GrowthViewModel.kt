package org.balmitr.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.balmitr.app.data.CentreAccess
import org.balmitr.app.data.CentreAccessRevokedException
import org.balmitr.app.data.ChildRepository
import org.balmitr.app.data.ChildScope
import org.balmitr.app.data.GrowthRepository
import org.balmitr.app.data.MeasurementRepository
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.GrowthAssessmentEntity
import org.balmitr.app.data.local.GrowthCurveEntity
import org.balmitr.app.data.network.NetworkModule
import org.balmitr.app.data.network.SessionManager

data class GrowthState(val assessments: List<GrowthAssessmentEntity> = emptyList(), val curve: GrowthCurveEntity? = null,
                       val busy: Boolean = false, val refreshFailed: Boolean = false, val showingCachedData: Boolean = true)

class GrowthViewModel(application: Application) : AndroidViewModel(application) {
    private val session = SessionManager.get(application)
    private val api = NetworkModule.childApi(NetworkModule.retrofit(NetworkModule.client(application)))
    private val factory = AccountDatabaseFactory(application)
    private val childRepository = ChildRepository(api, session, factory)
    private val measurements = MeasurementRepository(api, childRepository, factory)
    private val repository = GrowthRepository(api, childRepository, factory)
    private val mutable = MutableStateFlow(GrowthState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    fun clearSensitiveState() { job?.cancel(); job = null; mutable.value = GrowthState() }

    fun load(scope: ChildScope, centre: CentreAccess, child: String, indicator: String, sex: String, refresh: Boolean) {
        clearSensitiveState()
        mutable.value = GrowthState(busy = true)
        job = viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    if (refresh) {
                        measurements.fetch(scope, centre, child)
                        repository.refreshAssessments(scope, centre, child)
                        repository.refreshCurve(scope, centre, indicator, sex)
                    }
                    GrowthState(assessments = repository.cachedAssessments(scope, centre, child),
                        curve = repository.cachedCurve(scope, centre, indicator, sex), showingCachedData = !refresh)
                }
                if (session.isCurrent(scope.session)) mutable.value = result else clearSensitiveState()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (error is CentreAccessRevokedException || !session.isCurrent(scope.session)) {
                    mutable.value = GrowthState(refreshFailed = true)
                } else {
                    try {
                        val cached = withContext(Dispatchers.IO) {
                            GrowthState(assessments = repository.cachedAssessments(scope, centre, child),
                                curve = repository.cachedCurve(scope, centre, indicator, sex),
                                refreshFailed = true, showingCachedData = true)
                        }
                        if (session.isCurrent(scope.session)) mutable.value = cached else clearSensitiveState()
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { mutable.value = GrowthState(refreshFailed = true) }
                }
            }
        }
    }
}

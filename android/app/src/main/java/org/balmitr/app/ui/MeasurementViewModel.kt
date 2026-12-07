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
import org.balmitr.app.data.MeasurementDraft
import org.balmitr.app.data.MeasurementRepository
import org.balmitr.app.data.local.AccountDatabaseFactory
import org.balmitr.app.data.local.MeasurementEntity
import org.balmitr.app.data.network.NetworkModule
import org.balmitr.app.data.network.SessionManager

enum class MeasurementMessage { NONE, SAVED, SYNCED, REFRESHED, FAILED }
data class MeasurementState(val items: List<MeasurementEntity> = emptyList(), val busy: Boolean = false,
                            val message: MeasurementMessage = MeasurementMessage.NONE)

class MeasurementViewModel(application: Application) : AndroidViewModel(application) {
    private val session = SessionManager.get(application)
    private val api = NetworkModule.childApi(NetworkModule.retrofit(NetworkModule.client(application)))
    private val factory = AccountDatabaseFactory(application)
    private val repository = MeasurementRepository(api, ChildRepository(api, session, factory), factory)
    private val mutable = MutableStateFlow(MeasurementState())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    fun clear() { job?.cancel(); job = null; mutable.value = MeasurementState() }

    fun load(scope: ChildScope, centre: CentreAccess, child: String) =
        run(scope, centre, child, MeasurementMessage.NONE) { }
    fun save(scope: ChildScope, centre: CentreAccess, child: String, draft: MeasurementDraft) =
        run(scope, centre, child, MeasurementMessage.SAVED) { repository.save(scope, centre, child, draft) }
    fun sync(scope: ChildScope, centre: CentreAccess, child: String) =
        run(scope, centre, child, MeasurementMessage.SYNCED) { repository.syncPending(scope, centre, child) }
    fun fetch(scope: ChildScope, centre: CentreAccess, child: String) =
        run(scope, centre, child, MeasurementMessage.REFRESHED) { repository.fetch(scope, centre, child) }

    private fun run(scope: ChildScope, centre: CentreAccess, child: String, message: MeasurementMessage,
                    action: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.value = mutable.value.copy(busy = true, message = MeasurementMessage.NONE)
        job = viewModelScope.launch {
            try {
                val rows = withContext(Dispatchers.IO) { action(); repository.cached(scope, centre, child) }
                if (!session.isCurrent(scope.session)) clear()
                else mutable.value = MeasurementState(items = rows, message = message)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                mutable.value = if (error is CentreAccessRevokedException || !session.isCurrent(scope.session)) MeasurementState(message = MeasurementMessage.FAILED)
                else mutable.value.copy(busy = false, message = MeasurementMessage.FAILED)
            }
        }
    }
}

package org.balmitr.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.balmitr.app.data.network.SessionManager

class LoginViewModel(application: Application) : AndroidViewModel(application) {
    private val session = SessionManager.get(application)
    private val mutableSignedIn = MutableStateFlow(false)
    val signedIn = mutableSignedIn.asStateFlow()

    fun refresh() {
        viewModelScope.launch { mutableSignedIn.value = withContext(Dispatchers.IO) { session.hasSession() } }
    }
}

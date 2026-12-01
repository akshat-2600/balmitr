package org.balmitr.app.data.local

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore

// Preferences are for non-sensitive settings only; tokens require secure storage in Week 4.
val Context.appPreferences by preferencesDataStore(name = "app_preferences")

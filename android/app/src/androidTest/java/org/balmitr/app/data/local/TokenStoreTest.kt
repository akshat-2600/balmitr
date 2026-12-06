package org.balmitr.app.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TokenStoreTest {
    @Test fun encryptsPersistsAndRejectsTampering() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val suffix = UUID.randomUUID().toString()
        val alias = "balmitr.test.$suffix"
        val prefsName = "balmitr_test_$suffix"
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        try {
            val store = TokenStore(context, alias, prefsName)
            val pair = TokenPair("synthetic-access-token", "synthetic-refresh-token")
            store.save(pair)
            val disk = prefs.getString("session", "")!!
            assertFalse(disk.contains(pair.access))
            assertFalse(disk.contains(pair.refresh))
            assertFalse(pair.toString().contains(pair.access))
            assertEquals(pair, TokenStore(context, alias, prefsName).read())
            prefs.edit().putString("session", "corrupted").commit()
            assertNull(store.read())
            store.save(pair)
            store.clear()
            assertNull(store.read())
        } finally {
            prefs.edit().clear().commit()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }
}

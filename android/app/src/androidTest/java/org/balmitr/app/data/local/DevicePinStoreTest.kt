package org.balmitr.app.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DevicePinStoreTest {
    private lateinit var context: Context
    private lateinit var alias: String
    private lateinit var name: String
    private lateinit var store: DevicePinStore

    @Before fun setup() {
        context = ApplicationProvider.getApplicationContext()
        alias = "balmitr-test-${UUID.randomUUID()}"
        name = "balmitr-test-${UUID.randomUUID()}"
        store = DevicePinStore(context, alias, name)
    }

    @After fun cleanup() {
        context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
    }

    @Test fun createsVerifiesAndChangesPinWithoutStoringPlaintext() {
        store.create("123456")
        assertTrue(store.isConfigured())
        assertFalse(context.getSharedPreferences(name, Context.MODE_PRIVATE).all.values.any { it.toString().contains("123456") })
        assertEquals(PinCheck.Rejected, store.verify("000000"))
        assertEquals(PinCheck.Accepted, store.verify("123456"))
        assertEquals(PinCheck.Rejected, store.change("000000", "654321"))
        assertEquals(PinCheck.Accepted, store.change("123456", "654321"))
        assertEquals(PinCheck.Rejected, store.verify("123456"))
        assertEquals(PinCheck.Accepted, store.verify("654321"))
    }

    @Test fun repeatedFailuresLockEvenWithCorrectPin() {
        store.create("123456")
        repeat(4) { assertEquals(PinCheck.Rejected, store.verify("000000")) }
        assertEquals(PinCheck.Locked, store.verify("000000"))
        assertEquals(PinCheck.Locked, store.verify("123456"))
        assertEquals(PinCheck.Locked, DevicePinStore(context, alias, name).verify("123456"))
    }

    @Test fun replacementPreservesOtherLocalPreferencesAndResetsDelay() {
        store.create("123456")
        context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().putString("unrelated", "kept").commit()
        repeat(5) { store.verify("000000") }
        assertEquals(PinCheck.Locked, store.verify("123456"))
        // The screen invokes this only after Android confirms the device credential;
        // this test covers storage behavior, not the system authentication prompt.
        store.replaceAfterDeviceAuthentication("654321")
        assertEquals(PinCheck.Rejected, store.verify("123456"))
        assertEquals(PinCheck.Accepted, store.verify("654321"))
        assertEquals("kept", context.getSharedPreferences(name, Context.MODE_PRIVATE).getString("unrelated", null))
    }
}

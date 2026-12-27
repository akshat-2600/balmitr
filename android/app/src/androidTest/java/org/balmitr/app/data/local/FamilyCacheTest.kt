package org.balmitr.app.data.local

import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import org.balmitr.app.data.network.SessionSnapshot
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyStore
import java.util.UUID

class FamilyCacheTest {
    @Test fun offlineCopyIsBoundToLanguageAndSession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test.family." + UUID.randomUUID()
        val store = FamilyCache(context, name)
        val exp = System.currentTimeMillis() / 1000 + 300
        val payload = Base64.encodeToString("""{"exp":$exp}""".toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP)
        val first = SessionSnapshot("test.$payload.one", 1)
        try {
            store.save(first, "7", "hi", "synthetic-name")
            assertFalse(context.getSharedPreferences(name, 0).getString("session", "")!!.contains("synthetic-name"))
            assertNull(store.read(first, "en"))
            assertEquals("7" to "synthetic-name", FamilyCache(context, name).read(first, "hi"))
            assertNull(store.read(SessionSnapshot("test.$payload.two", 2), "hi"))
            assertNull(store.read(first, "hi"))
        } finally {
            store.clear()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(name) }
        }
    }
}

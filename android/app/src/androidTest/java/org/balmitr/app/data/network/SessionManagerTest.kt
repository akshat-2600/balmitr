package org.balmitr.app.data.network

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.balmitr.app.data.local.TokenPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionManagerTest {
    @Test fun acceptsOnlyCompleteStringTokenPairs() {
        assertEquals(TokenPair("access", "refresh"), SessionManager.parseTokens("{\"access\":\"access\",\"refresh\":\"refresh\"}"))
        assertNull(SessionManager.parseTokens("{\"access\":\"access\"}"))
        assertNull(SessionManager.parseTokens("{\"access\":\"\",\"refresh\":\"refresh\"}"))
        assertNull(SessionManager.parseTokens("not-json"))
    }
}

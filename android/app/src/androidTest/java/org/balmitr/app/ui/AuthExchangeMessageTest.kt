package org.balmitr.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthExchangeMessageTest {
    private val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        .createConfigurationContext(android.content.res.Configuration().apply { setLocale(java.util.Locale.ENGLISH) })
    @Test fun nonJsonBackendErrorStillShowsHttpStatus() {
        assertEquals("Sign-in could not be completed (HTTP 500).", authExchangeMessage(context, 500, "<html>error</html>"))
    }

    @Test fun approvalResponseRequiresRequestId() {
        assertTrue(authExchangeMessage(context, 202, "{}").contains("invalid approval response"))
        assertTrue(authExchangeMessage(context, 202, "{\"request_id\":\"12345678-1234-1234-1234-123456789abc\"}").contains("Approval required"))
    }
}

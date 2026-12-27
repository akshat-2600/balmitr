package org.balmitr.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneVerificationErrorTest {
    private val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        .createConfigurationContext(android.content.res.Configuration().apply { setLocale(java.util.Locale.ENGLISH) })
    @Test fun invalidCodeShowsSafeErrorCodeWithoutProviderMessage() {
        val error = FirebaseAuthInvalidCredentialsException("ERROR_INVALID_VERIFICATION_CODE", "private provider detail")
        val message = phoneVerificationError(context, error)
        assertTrue(message.contains("ERROR_INVALID_VERIFICATION_CODE"))
        assertFalse(message.contains("private provider detail"))
    }

    @Test fun quotaErrorSuggestsTryingLater() {
        val message = phoneVerificationError(context, FirebaseTooManyRequestsException("private provider detail"))
        assertTrue(message.contains("Try again later"))
        assertFalse(message.contains("private provider detail"))
    }
}

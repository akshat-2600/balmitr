package org.balmitr.app.ui.demo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RegistrationValidationTest {
    private val today = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(2026, Calendar.DECEMBER, 6)
    }.timeInMillis

    private val valid = DemoRegistration("Sample", "2020-12-06", "F", "Guardian", "Sample locality", true)

    @Test fun registrationChecksAgeBoundaries() {
        assertTrue(validateDemoRegistration(valid, today).isEmpty())
        assertTrue("dob" in validateDemoRegistration(valid.copy(dob = "2020-12-05"), today))
        assertTrue("dob" in validateDemoRegistration(valid.copy(dob = "2026-12-07"), today))
        assertTrue("dob" in validateDemoRegistration(valid.copy(dob = "2026-02-30"), today))
    }

    @Test fun requiredFieldsAreIndependentlyChecked() {
        val invalid = DemoRegistration(dob = "2024-01-01")
        assertEquals(setOf("name", "guardian", "address", "sex", "consent"), validateDemoRegistration(invalid, today))
    }

    @Test fun credentialExamplesCheckConfirmationAndFormat() {
        assertTrue(validateDemoPassword("old", "longenough", "longenough").isEmpty())
        assertTrue("confirmation" in validateDemoPassword("old", "longenough", "different"))
        assertTrue("replacement" in validateDemoPassword("old", "short", "short"))
        assertTrue(validateDemoPin("1234", "5678", "5678").isEmpty())
        assertTrue("replacement" in validateDemoPin("1234", "ab12", "ab12"))
    }
}

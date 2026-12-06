package org.balmitr.app.ui

import org.balmitr.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RegistrationStepTest {
    private fun check(step: Int, name: String = "Example", birth: String = "2024-01-01", sex: String = "F",
                      guardian: String = "Guardian", locality: String = "Locality", notice: String = "test-1", consent: Boolean = true) =
        validateRegistrationStep(step, name, birth, sex, guardian, locality, notice, consent)

    @Test fun rejectsMissingChildDetails() {
        assertEquals(R.string.design_name_required, check(1, name = "  "))
        assertEquals(R.string.design_birth_required, check(1, birth = ""))
        assertEquals(R.string.design_sex_required, check(1, sex = "X"))
    }

    @Test fun enforcesGuardianAndConsentContract() {
        assertEquals(R.string.design_guardian_required, check(2, guardian = ""))
        assertEquals(R.string.design_ack_required, check(3, consent = false))
        assertEquals(R.string.design_field_too_long, check(3, notice = "a".repeat(65)))
        assertNull(check(1)); assertNull(check(2)); assertNull(check(3))
    }
}

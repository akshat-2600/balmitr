package org.balmitr.app

import org.balmitr.app.data.needsFullPull
import org.balmitr.app.ui.IdleLock
import org.junit.Assert.*
import org.junit.Test

class SecurityTest {
    @Test fun interactionCannotReviveExpiredSession() {
        val timer = IdleLock(100L)
        assertTrue(timer.interact(300099L))
        assertEquals(1L, timer.remaining(600098L))
        assertFalse(timer.interact(600099L))
        assertEquals(0L, timer.remaining(600100L))
        assertFalse(timer.interact(50L))
    }

    @Test fun clockRollbackForcesReconciliation() {
        assertTrue(needsFullPull(100L, null))
        assertTrue(needsFullPull(100L, 101L))
        assertFalse(needsFullPull(86400000L, 1L))
        assertTrue(needsFullPull(86400001L, 1L))
    }
}

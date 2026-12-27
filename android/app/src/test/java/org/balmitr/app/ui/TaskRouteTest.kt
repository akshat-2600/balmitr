package org.balmitr.app.ui

import org.junit.Assert.*
import org.junit.Test
import org.balmitr.app.data.isTaskReminder

class TaskRouteTest {
    @Test fun acceptOnlyGenericFollowUpMessages() {
        assertTrue(isTaskReminder(mapOf("route" to "follow_up")))
        assertFalse(isTaskReminder(mapOf("route" to "follow_up", "child" to "private")))
        assertFalse(isTaskReminder(mapOf("route" to "admin")))
        assertFalse(isTaskReminder(emptyMap()))
    }

    @Test fun remindersRequireTheSameWorker() {
        assertTrue(canOpenTasks("2", "2", "aww"))
        assertFalse(canOpenTasks("2", "3", "aww"))
        assertFalse(canOpenTasks(null, "2", "aww"))
        for (role in listOf("admin", "supervisor", "caregiver")) {
            assertFalse(canOpenTasks("2", "2", role))
        }
    }
}

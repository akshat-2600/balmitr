package org.balmitr.app.data

internal fun isTaskReminder(data: Map<String, String>): Boolean =
    data.size == 1 && data["route"] == "follow_up"

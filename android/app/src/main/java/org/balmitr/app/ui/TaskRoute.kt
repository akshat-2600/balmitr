package org.balmitr.app.ui

internal fun canOpenTasks(owner: String?, user: String, role: String): Boolean =
    !owner.isNullOrBlank() && owner == user && role == "aww"

package org.balmitr.app.ui

internal class IdleLock(private var last: Long) {
    fun remaining(now: Long): Long {
        if (now < last) return 0L
        return (300_000L - (now - last)).coerceAtLeast(0L)
    }

    fun interact(now: Long): Boolean {
        if (remaining(now) == 0L) return false
        last = now
        return true
    }
}

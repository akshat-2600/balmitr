package org.balmitr.app.ui

import org.balmitr.app.data.SyncProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncPresentationTest {
    @Test fun missingNetworkAndLimitedNetworkAreDistinct() {
        assertEquals(LinkState.OFFLINE, classifyLink(false, false, 0))
        assertEquals(LinkState.LIMITED, classifyLink(true, false, 10000))
        assertEquals(LinkState.LIMITED, classifyLink(true, true, 128))
        assertEquals(LinkState.CONNECTED, classifyLink(true, true, 0))
        assertEquals(LinkState.CONNECTED, classifyLink(true, true, 10000))
    }

    @Test fun failureOnlyAppliesToTheMatchingPendingRecord() {
        val progress = SyncProgress("attention", 1, 1, null, mapOf(("measurement" to "one") to "conflict"))
        assertEquals(RecordStatus.FAILED, progress.recordStatus("measurement", "one", true))
        assertEquals(RecordStatus.PENDING, progress.recordStatus("measurement", "two", true))
        assertEquals(RecordStatus.PENDING, progress.recordStatus("child", "one", true))
        assertEquals(RecordStatus.SYNCED, progress.recordStatus("measurement", "one", false))
    }
}

package org.balmitr.app.data

import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineLmsTest {
    @Test fun allBundledVectorsMatch() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val lms = OfflineLms.load(assets)
        val vectors = assets.open("growth/lms_vectors.json").bufferedReader().use { JSONObject(it.readText()) }
        val rows = vectors.getJSONArray("cases")
        assertEquals(48, rows.length())
        repeat(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            val z = lms.score(row.getString("table"), row.getInt("key"), row.getDouble("x"))
            assertEquals(row.toString(), row.getDouble("z"), z, vectors.getDouble("tolerance"))
        }
        assertTrue(runCatching { lms.score("who2006/wfa_boys", -1, 4.0) }.isFailure)
        assertTrue(runCatching { lms.score("who2006/wfa_boys", 0, Double.NaN) }.isFailure)
    }
}

package org.balmitr.app.data

import android.content.Intent
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.balmitr.app.data.network.SessionSnapshot
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response
import java.io.IOException

class AnalyticsRepositoryTest {
    private val query = DashboardQuery("2025-01")
    private val scope = ChildScope("test", "supervisor", listOf(CentreAccess("a", "A")), SessionSnapshot("test", 1))
    private val ratio = """{"count":1,"total":3,"severe":0}"""
    private val delta = """{"pairs":0,"mean_waz_change":null,"children":0}"""
    private val json = """{"page":1,"next_page":2,"results":[{
        "month":"2025-01","centre_id":"a","coverage":$ratio,"waz":$ratio,"haz":$ratio,
        "obese":0,"oedema":0,
        "whz":$ratio,"overweight":$ratio,"follow_up":$ratio,"referrals":$ratio,
        "trend":$delta,"interventions":$delta,"quality":{"visits":1,"implausible":0,"digit_preference":false}
    }]}"""
    private var offline = false
    private var denied = false
    private var csvText = "centre_id,month,name,coverage.count\r\na,2025-01,A,1\r\n"
    private var csvMime = "text/csv"
    private var csvCalls = 0
    private val api = object : AnalyticsApi {
        override suspend fun csv(month: String, centre: String, session: SessionSnapshot): Response<ResponseBody> {
            csvCalls++
            if (denied) return Response.error(403, "{}".toResponseBody())
            return Response.success(csvText.toResponseBody(csvMime.toMediaType()))
        }

        override suspend fun page(month: String, centre: String?, page: Int, session: SessionSnapshot): Response<ResponseBody> {
            if (offline) throw IOException()
            if (denied) return Response.error(403, "{}".toResponseBody())
            return Response.success(json.toResponseBody())
        }
        override suspend fun request(body: RequestBody, session: SessionSnapshot): Response<ResponseBody> =
            Response.success(202, """{"id":"00000000-0000-4000-8000-000000000001"}""".toResponseBody())
        override suspend fun status(id: String, session: SessionSnapshot): Response<ResponseBody> =
            Response.success("""{"id":"$id","state":"ready"}""".toResponseBody())
        override suspend fun download(id: String, session: SessionSnapshot): Response<ResponseBody> =
            Response.success("%PDF-1.4".toResponseBody("application/pdf".toMediaType()))
    }
    private val repo = AnalyticsRepository(api) { true }

    @Test fun refreshAndRejectionRespectSessionAndPeriod() = runBlocking {
        val live = repo.load(scope, query)
        assertTrue(live.more)
        assertEquals(3, live.rows.single().coverage.total)
        offline = true
        assertTrue(repo.load(scope, query).cached)
        assertTrue(runCatching { repo.load(scope, query.copy(page = 2)) }.isFailure)
        assertTrue(runCatching { repo.load(scope, query.copy(month = "2025-02")) }.isFailure)
        assertTrue(runCatching { repo.load(scope.copy(userId = "other"), query) }.isFailure)
        assertTrue(runCatching { repo.load(scope.copy(session = SessionSnapshot("new", 2)), query) }.isFailure)
        assertTrue(runCatching { repo.load(scope.copy(role = "aww"), query) }.isFailure)
        offline = false
        assertFalse(repo.load(scope, query).cached)
        denied = true
        assertTrue(runCatching { repo.load(scope, query) }.isFailure)
        offline = true
        assertTrue(runCatching { repo.load(scope, query) }.isFailure)
    }

    @Test fun mismatchedCentreAndMonthAreRejected() {
        assertTrue(runCatching { parseDashboard(json, scope, query.copy(centre = "b")) }.isFailure)
        assertTrue(runCatching { parseDashboard(json, scope, query.copy(month = "2025-02")) }.isFailure)
    }

    @Test fun renderSecondPage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val output = ByteArrayOutputStream()
        val doc = PdfDocument()
        try {
            for (number in 1..2) {
                val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, number).create())
                doc.finishPage(page)
            }
            doc.writeTo(output)
        } finally {
            doc.close()
        }
        val preview = previewPage(context, output.toByteArray(), 1)
        assertEquals(2, preview.total)
        preview.bitmap.recycle()
    }

    @Test fun reportPollingAndReadOnlyShare() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val id = repo.generate(scope, "a", query.month, null)
        val bytes = repo.download(scope, "a", id)
        val intent = reportShare(context, bytes)
        val uri = requireNotNull(intent.clipData?.getItemAt(0)?.uri)
        assertEquals(context.packageName + ".reports", uri.authority)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
        assertArrayEquals(bytes, context.contentResolver.openInputStream(uri)?.use { it.readBytes() })
    }

    @Test fun csvIsScopedAndSharedReadOnly() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val bytes = repo.exportCsv(scope, "a", query.month)
        assertArrayEquals(csvText.toByteArray(), bytes)
        val intent = csvShare(context, bytes)
        assertEquals("text/csv", intent.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
        val uri = requireNotNull(intent.clipData?.getItemAt(0)?.uri)
        assertEquals(context.packageName + ".reports", uri.authority)
        assertArrayEquals(bytes, context.contentResolver.openInputStream(uri)?.use { it.readBytes() })
    }

    @Test fun csvRejectsOtherRolesCentresAndUnexpectedRows() = runBlocking {
        assertTrue(runCatching { repo.exportCsv(scope.copy(role = "aww"), "a", query.month) }.isFailure)
        assertTrue(runCatching { repo.exportCsv(scope, "b", query.month) }.isFailure)
        assertEquals(0, csvCalls)
        assertTrue(runCatching { repo.exportCsv(scope, "a", "2025-02") }.isFailure)
        csvText += "b,2025-01,B\r\n"
        assertTrue(runCatching { repo.exportCsv(scope, "a", query.month) }.isFailure)
        csvMime = "text/html"
        assertTrue(runCatching { repo.exportCsv(scope, "a", query.month) }.isFailure)
    }

    @Test fun csvDenialEvictsCachedAnalytics() = runBlocking {
        repo.load(scope, query)
        denied = true
        assertTrue(runCatching { repo.exportCsv(scope, "a", query.month) }.exceptionOrNull() is AnalyticsDenied)
        offline = true
        assertTrue(runCatching { repo.load(scope, query) }.isFailure)
    }

    @Test fun trendRequiresSameCentres() = runBlocking {
        assertNull(repo.matchingHistory(scope, query, setOf("a", "b")))
        assertEquals(1, repo.matchingHistory(scope, query, setOf("a"))?.rows?.size)
    }
}

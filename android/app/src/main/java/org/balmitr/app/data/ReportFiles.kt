package org.balmitr.app.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import androidx.work.*
import java.io.File
import java.util.concurrent.TimeUnit

internal data class PreviewPage(val bitmap: Bitmap, val total: Int)

internal fun previewPage(context: Context, bytes: ByteArray, page: Int): PreviewPage {
    val file = File.createTempFile("preview-", ".pdf", context.cacheDir)
    try {
        file.writeBytes(bytes)
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(page).use { sheet ->
                    val image = Bitmap.createBitmap(1190, 1684, Bitmap.Config.ARGB_8888)
                    image.eraseColor(Color.WHITE)
                    sheet.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    return PreviewPage(image, renderer.pageCount)
                }
            }
        }
    } finally {
        file.delete()
    }
}

internal fun reportShare(context: Context, bytes: ByteArray): Intent =
    shareReportFile(context, bytes, false)

internal fun csvShare(context: Context, bytes: ByteArray): Intent =
    shareReportFile(context, bytes, true)

private fun shareReportFile(context: Context, bytes: ByteArray, csv: Boolean): Intent {
    val dir = File(context.cacheDir, "shared-reports")
    check(dir.isDirectory || dir.mkdirs())
    val file = File.createTempFile("report-", if (csv) ".csv" else ".pdf", dir)
    try {
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".reports", file)
        val cleanup = OneTimeWorkRequestBuilder<ReportCleanup>().setInitialDelay(10, TimeUnit.MINUTES)
            .setInputData(workDataOf("file" to file.name)).build()
        WorkManager.getInstance(context).enqueue(cleanup)
        return Intent(Intent.ACTION_SEND).apply {
            type = if (csv) "text/csv" else "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(if (csv) "CSV" else "PDF", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    } catch (failure: Exception) {
        file.delete()
        throw failure
    }
}

class ReportCleanup(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val name = inputData.getString("file") ?: return Result.failure()
        if (!name.matches(Regex("report-[0-9-]+[.](pdf|csv)"))) return Result.failure()
        val file = File(applicationContext.cacheDir, "shared-reports/$name")
        return if (!file.exists() || file.delete()) Result.success() else Result.retry()
    }
}

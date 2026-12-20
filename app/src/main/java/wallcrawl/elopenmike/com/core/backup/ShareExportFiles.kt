package wallcrawl.elopenmike.com.core.backup

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.io.OutputStream

/**
 * Stages a validated export inside an app-private cache subdirectory and prepares an Android
 * share intent backed by [FileProvider] (`FLAG_GRANT_READ_URI_PERMISSION`).
 *
 * Files live strictly in `cacheDir/shared_exports/` (never external storage) and stale files
 * older than 24 hours are swept automatically before new shares are created.
 */
object ShareExportFiles {
    private const val DIRECTORY_NAME = "shared_exports"
    private const val STALE_MILLIS = 24 * 60 * 60 * 1_000L

    suspend fun prepareShareIntent(
        context: Context,
        fileName: String,
        mimeType: String,
        chooserTitle: String,
        subject: String,
        writeContent: suspend (openOutput: () -> OutputStream) -> Unit
    ): Intent {
        val dir = File(context.cacheDir, DIRECTORY_NAME).apply { mkdirs() }
        pruneStaleFiles(dir)
        val safeName = fileName.replace(Regex("[/\\\\]"), "_").ifBlank { "export.dat" }
        val file = File(dir, safeName)
        try {
            writeContent { file.outputStream().buffered() }
        } catch (error: Throwable) {
            runCatching { file.delete() }
            throw error
        }
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            clipData = ClipData.newRawUri(subject, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, chooserTitle)
    }

    private fun pruneStaleFiles(dir: File) {
        val cutoff = System.currentTimeMillis() - STALE_MILLIS
        dir.listFiles()?.forEach { child ->
            if (child.isFile && child.lastModified() < cutoff) {
                runCatching { child.delete() }
            }
        }
    }
}

package wallcrawl.elopenmike.com.core.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException
import wallcrawl.elopenmike.com.feature.widget.WallCrawlWidget

interface WidgetUpdater {
    suspend fun refresh()
}

class GlanceWidgetUpdater(
    private val context: Context
) : WidgetUpdater {
    override suspend fun refresh() {
        try {
            WallCrawlWidget().updateAll(context.applicationContext)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Widget updates are best-effort and must never fail workout or profile writes.
        }
    }
}

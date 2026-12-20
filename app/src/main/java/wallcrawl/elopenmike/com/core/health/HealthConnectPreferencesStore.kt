package wallcrawl.elopenmike.com.core.health

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Device-local opt-in toggle for Health Connect export.
 *
 * Stored in SharedPreferences (excluded from Android backups and device transfer by
 * backup_rules.xml / data_extraction_rules.xml) and never included in portable JSON archives,
 * so restoring an archive on another device never silently turns on Health Connect writes.
 */
interface HealthConnectPreferencesStore {
    val exportEnabled: Flow<Boolean>
    suspend fun isExportEnabled(): Boolean
    suspend fun setExportEnabled(enabled: Boolean)
    suspend fun clear()
}

class SharedPrefsHealthConnectPreferencesStore(
    context: Context
) : HealthConnectPreferencesStore {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val enabledState = MutableStateFlow(prefs.getBoolean(KEY_EXPORT_ENABLED, false))

    override val exportEnabled: Flow<Boolean> = enabledState.asStateFlow()

    override suspend fun isExportEnabled(): Boolean = enabledState.value

    override suspend fun setExportEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_EXPORT_ENABLED, enabled) }
        enabledState.value = enabled
    }

    override suspend fun clear() {
        prefs.edit { clear() }
        enabledState.value = false
    }

    companion object {
        const val PREFS_NAME = "health_connect_prefs"
        private const val KEY_EXPORT_ENABLED = "export_enabled"
    }
}

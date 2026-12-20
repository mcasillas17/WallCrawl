package wallcrawl.elopenmike.com.core.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferences
import wallcrawl.elopenmike.com.core.preferences.WorkoutTimerPreferencesRepository
import wallcrawl.elopenmike.com.feature.workout.NotificationPermissionHelper

/**
 * Profile → App preferences card for device-local gym-floor timer preferences.
 */
@Composable
fun WorkoutTimerPreferencesCard(
    repository: WorkoutTimerPreferencesRepository,
    modifier: Modifier = Modifier,
    hasNotificationPermission: (() -> Boolean)? = null,
    onRequestNotificationPermission: (((Boolean) -> Unit) -> Unit)? = null
) {
    val preferences by repository.preferences.collectAsState()
    WallCrawlCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        contentPadding = 16.dp
    ) {
        Text(
            text = stringResource(R.string.timer_prefs_heading),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.timer_prefs_device_only),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))
        WorkoutTimerPreferencesContent(
            preferences = preferences,
            onKeepScreenAwakeChanged = repository::setKeepScreenAwake,
            onHapticAlertsChanged = repository::setHapticAlerts,
            onAudioAlertsChanged = repository::setAudioAlerts,
            onRestNotificationChanged = repository::setRestNotificationEnabled,
            hasNotificationPermission = hasNotificationPermission,
            onRequestNotificationPermission = onRequestNotificationPermission
        )
    }
}

/**
 * Shared opt-in controls used both in Profile → App preferences and in the active-workout
 * quick settings dialog. Denying notification permission never disables workouts or in-app timers.
 */
@Composable
fun WorkoutTimerPreferencesContent(
    preferences: WorkoutTimerPreferences,
    onKeepScreenAwakeChanged: (Boolean) -> Unit,
    onHapticAlertsChanged: (Boolean) -> Unit,
    onAudioAlertsChanged: (Boolean) -> Unit,
    onRestNotificationChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hasNotificationPermission: (() -> Boolean)? = null,
    onRequestNotificationPermission: (((Boolean) -> Unit) -> Unit)? = null
) {
    val context = LocalContext.current
    var showPermissionDeniedNote by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = if (LocalActivityResultRegistryOwner.current != null) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted && NotificationPermissionHelper.canPostNotifications(context)) {
                showPermissionDeniedNote = false
                onRestNotificationChanged(true)
            } else {
                showPermissionDeniedNote = true
                onRestNotificationChanged(false)
            }
        }
    } else {
        null
    }

    val checkCanPost = hasNotificationPermission ?: {
        NotificationPermissionHelper.canPostNotifications(context)
    }

    fun handleRestNotificationToggle(enabled: Boolean) {
        if (!enabled) {
            showPermissionDeniedNote = false
            onRestNotificationChanged(false)
            return
        }
        if (checkCanPost()) {
            showPermissionDeniedNote = false
            onRestNotificationChanged(true)
            return
        }
        if (onRequestNotificationPermission != null) {
            onRequestNotificationPermission { granted ->
                showPermissionDeniedNote = !granted
                onRestNotificationChanged(granted)
            }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationPermissionHelper.hasNotificationPermission(context) &&
            permissionLauncher != null
        ) {
            runCatching {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }.onFailure {
                showPermissionDeniedNote = true
                onRestNotificationChanged(false)
            }
        } else {
            // Notifications are disabled at the system level (API 26-32 or OS toggle off).
            showPermissionDeniedNote = true
            onRestNotificationChanged(false)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TimerPreferenceSwitchRow(
            title = stringResource(R.string.timer_prefs_keep_screen_awake_title),
            description = stringResource(R.string.timer_prefs_keep_screen_awake_description),
            checked = preferences.keepScreenAwake,
            onCheckedChange = onKeepScreenAwakeChanged
        )
        TimerPreferenceSwitchRow(
            title = stringResource(R.string.timer_prefs_haptic_title),
            description = stringResource(R.string.timer_prefs_haptic_description),
            checked = preferences.hapticAlerts,
            onCheckedChange = onHapticAlertsChanged
        )
        TimerPreferenceSwitchRow(
            title = stringResource(R.string.timer_prefs_audio_title),
            description = stringResource(R.string.timer_prefs_audio_description),
            checked = preferences.audioAlerts,
            onCheckedChange = onAudioAlertsChanged
        )
        TimerPreferenceSwitchRow(
            title = stringResource(R.string.timer_prefs_rest_notification_title),
            description = stringResource(R.string.timer_prefs_rest_notification_description),
            checked = preferences.restNotificationEnabled,
            onCheckedChange = ::handleRestNotificationToggle
        )
        if (showPermissionDeniedNote) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.timer_prefs_notification_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = { openNotificationSettings(context) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = stringResource(R.string.timer_prefs_open_settings),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerPreferenceSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null
        )
    }
}

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

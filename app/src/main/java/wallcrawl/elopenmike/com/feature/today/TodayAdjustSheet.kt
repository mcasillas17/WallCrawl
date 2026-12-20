package wallcrawl.elopenmike.com.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.EquipmentProfile
import wallcrawl.elopenmike.com.core.model.TodaySessionOverrides
import wallcrawl.elopenmike.com.core.model.WorkoutSplit
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlSecondaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.labelRes

/** Human-readable summary of active one-session overrides, or null when all are default. */
@Composable
internal fun sessionOverridesSummary(overrides: TodaySessionOverrides): String? {
    if (overrides.isDefault) return null
    val locale = LocalConfiguration.current.locales[0]
    val parts = buildList {
        overrides.durationMinutes?.let { minutes ->
            add(stringResource(R.string.today_stat_duration, LocaleFormatting.formatCount(minutes, locale)))
        }
        overrides.targetSplit?.let { split ->
            add(stringResource(split.labelRes))
        }
        if (overrides.includePhases == false) {
            add(stringResource(R.string.today_adjust_no_phases))
        }
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(stringResource(R.string.detail_separator))
}

/**
 * Consumes leftover upward scroll and fling so Material 3's ModalBottomSheet does not stretch
 * and spring back when swiping up on content that already fits, while keeping downward swipe
 * dismissal responsive.
 */
@Composable
internal fun rememberConsumeUpwardOverscrollConnection(): NestedScrollConnection = remember {
    object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset = if (available.y < 0f) Offset(0f, available.y) else Offset.Zero

        override suspend fun onPostFling(
            consumed: Velocity,
            available: Velocity
        ): Velocity = if (available.y < 0f) Velocity(0f, available.y) else Velocity.Zero
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun TodayAdjustSheet(
    profileDurationMinutes: Int,
    currentOverrides: TodaySessionOverrides,
    fillableSplits: List<WorkoutSplit>,
    equipmentProfiles: List<EquipmentProfile>,
    activeEquipmentProfileId: String?,
    hasActiveConditions: Boolean,
    busy: Boolean,
    onSelectEquipmentProfile: (String) -> Unit,
    onApply: (TodaySessionOverrides) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    fun count(value: Int) = LocaleFormatting.formatCount(value, locale)

    var draftDuration by remember(currentOverrides) { mutableStateOf(currentOverrides.durationMinutes) }
    var draftSplit by remember(currentOverrides) { mutableStateOf(currentOverrides.targetSplit) }
    var draftIncludePhases by remember(currentOverrides) { mutableStateOf(currentOverrides.includePhases) }

    // Drop a selected split draft if switching equipment profiles made it unfillable.
    LaunchedEffect(fillableSplits) {
        if (draftSplit != null && fillableSplits.isNotEmpty() && draftSplit !in fillableSplits) {
            draftSplit = null
        }
    }

    val draft = TodaySessionOverrides(
        durationMinutes = draftDuration,
        targetSplit = draftSplit,
        includePhases = if (hasActiveConditions) null else draftIncludePhases
    )
    val overscrollConnection = rememberConsumeUpwardOverscrollConnection()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetGesturesEnabled = true,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        val pane = stringResource(R.string.today_adjust_title)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .testTag("today-adjust-sheet")
                .semantics { paneTitle = pane }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.today_adjust_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (equipmentProfiles.isEmpty()) {
                        Text(
                            text = stringResource(R.string.today_adjust_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .nestedScroll(overscrollConnection)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (equipmentProfiles.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.today_adjust_equipment_profile),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.guided_train_adjust_equipment_immediate),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            equipmentProfiles.forEach { eqProfile ->
                                FilterChip(
                                    selected = eqProfile.id == activeEquipmentProfileId,
                                    enabled = !busy,
                                    onClick = { if (eqProfile.id != activeEquipmentProfileId) onSelectEquipmentProfile(eqProfile.id) },
                                    label = { Text(eqProfile.name) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.guided_train_adjust_today_only),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.today_adjust_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.today_adjust_duration),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = draftDuration == null,
                            enabled = !busy,
                            onClick = { draftDuration = null },
                            label = {
                                Text(
                                    stringResource(
                                        R.string.today_adjust_duration_default,
                                        count(profileDurationMinutes)
                                    )
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        TodaySessionOverrides.DURATION_PRESETS.forEach { minutes ->
                            FilterChip(
                                selected = draftDuration == minutes,
                                enabled = !busy,
                                onClick = { draftDuration = minutes },
                                label = { Text(stringResource(R.string.profile_duration_value, count(minutes))) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }

                if (fillableSplits.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.today_adjust_split),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.today_adjust_split_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = draftSplit == null,
                                enabled = !busy,
                                onClick = { draftSplit = null },
                                label = { Text(stringResource(R.string.today_adjust_split_auto)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            fillableSplits.forEach { split ->
                                FilterChip(
                                    selected = draftSplit == split,
                                    enabled = !busy,
                                    onClick = { draftSplit = split },
                                    label = { Text(stringResource(split.labelRes)) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }

                if (hasActiveConditions) {
                    Text(
                        text = stringResource(R.string.today_adjust_phases_condition_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val includePhases = draftIncludePhases != false
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .toggleable(
                                value = includePhases,
                                enabled = !busy,
                                role = Role.Switch,
                                onValueChange = { checked ->
                                    draftIncludePhases = if (checked) null else false
                                }
                            )
                            .testTag("today-adjust-phases-switch")
                            .heightIn(min = 48.dp)
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.today_adjust_phases),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.today_adjust_phases_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = includePhases,
                            enabled = !busy,
                            onCheckedChange = null
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WallCrawlPrimaryButton(
                    text = stringResource(R.string.today_adjust_apply),
                    onClick = {
                        onApply(draft)
                        onDismiss()
                    },
                    enabled = !busy
                )
                if (!draft.isDefault || !currentOverrides.isDefault) {
                    WallCrawlSecondaryButton(
                        text = stringResource(R.string.today_adjust_reset),
                        onClick = {
                            onReset()
                            onDismiss()
                        },
                        enabled = !busy
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

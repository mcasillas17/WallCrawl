package wallcrawl.elopenmike.com.feature.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.FitnessGoal
import wallcrawl.elopenmike.com.core.ui.components.LanguageChip
import wallcrawl.elopenmike.com.core.ui.components.ProfileGenderSelector
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.labelRes
import wallcrawl.elopenmike.com.core.ui.localization.messageRes
import wallcrawl.elopenmike.com.core.ui.theme.tabularNumbers

private val DAY_OPTIONS = (2..6).toList()
private val MINUTE_OPTIONS = listOf(20, 30, 45, 60)

private val FitnessGoal.icon: ImageVector
    get() = when (this) {
        FitnessGoal.BUILD_MUSCLE -> Icons.Default.FitnessCenter
        FitnessGoal.STRENGTH -> Icons.Default.Bolt
        FitnessGoal.GENERAL_FITNESS -> Icons.Default.SelfImprovement
        FitnessGoal.FAT_LOSS -> Icons.Default.LocalFireDepartment
        FitnessGoal.ATHLETIC_PERFORMANCE -> Icons.Default.AutoAwesome
    }

/**
 * One-screen basic setup: goal, days per week, session length and optional gender (artwork only). Only shown during
 * first-time setup until [OnboardingViewModel.save] persists `onboardingCompleted = true`.
 */
@Composable
fun OnboardingScreen(
    viewModel: OnboardingViewModel,
    onCompleted: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Restore entry point offered under the primary action, supplied by the navigation graph.
     *
     * It sits here so a fresh install, or an install that has just deleted everything, can
     * restore an exported file without first being made to build a profile it would discard.
     * Opening it neither saves a profile nor changes the draft.
     */
    restoreFromArchive: @Composable () -> Unit = {},
    /**
     * True while a restore is reading the chosen document.
     *
     * Saving writes a whole profile, which would overwrite the one the restore is about to
     * commit, so the action is blocked meanwhile.
     */
    isRestoreInFlight: Boolean = false
) {
    val state by viewModel.uiState.collectAsState()
    val locale = LocalConfiguration.current.locales[0]

    LaunchedEffect(state.isComplete) {
        if (state.isComplete) onCompleted()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            // The action sits at the bottom of this column, so it has to end above the
            // navigation bar and above the keyboard rather than behind either.
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            // Reachable before anything is answered, so a Spanish reader who landed on an
            // English install can switch and carry on.
            LanguageChip()
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = stringResource(R.string.onboarding_basic_title),
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )

            SectionLabel(stringResource(R.string.onboarding_basic_goal))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FitnessGoal.entries.forEach { goal ->
                    GoalTile(
                        goal = goal,
                        isSelected = goal in state.goals,
                        onClick = { viewModel.toggleGoal(goal) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            SectionLabel(stringResource(R.string.onboarding_basic_days))
            ChipRow(
                options = DAY_OPTIONS,
                selected = state.daysPerWeek,
                label = { LocaleFormatting.formatCount(it, locale) },
                onSelect = viewModel::updateDaysPerWeek
            )

            SectionLabel(stringResource(R.string.onboarding_basic_minutes))
            ChipRow(
                options = MINUTE_OPTIONS,
                selected = state.durationMinutes,
                label = { LocaleFormatting.formatCount(it, locale) },
                onSelect = viewModel::updateDurationMinutes
            )

            ProfileGenderSelector(gender = state.gender, onGenderChange = viewModel::updateGender)
        }

        val error = state.error
        if (error != null) {
            Text(
                text = stringResource(error.messageRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        WallCrawlPrimaryButton(
            text = stringResource(
                when {
                    state.isSaving -> R.string.onboarding_action_saving
                    isRestoreInFlight -> R.string.local_data_restore_progress
                    else -> R.string.onboarding_basic_cta
                }
            ),
            onClick = { viewModel.save(deviceRegion()) },
            enabled = state.canSave && !isRestoreInFlight,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        )

        restoreFromArchive()
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun GoalTile(
    goal: FitnessGoal,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (isSelected) colors.onPrimaryContainer else colors.onSurface
    val iconColor = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant
    Surface(
        modifier = modifier
            .heightIn(min = 56.dp)
            .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onClick() }),
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) colors.primaryContainer else colors.surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) colors.primary else colors.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(goal.icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(22.dp))
            Text(
                text = stringResource(goal.labelRes),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = colors.onPrimaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ChipRow(
    options: List<Int>,
    selected: Int,
    label: (Int) -> String,
    onSelect: (Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(option) },
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) colors.primary else colors.surface,
                border = BorderStroke(1.dp, if (isSelected) colors.primary else colors.outline)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = label(option),
                        style = MaterialTheme.typography.titleMedium.tabularNumbers().copy(fontWeight = FontWeight.Bold),
                        color = if (isSelected) colors.onPrimary else colors.onSurface
                    )
                }
            }
        }
    }
}

/**
 * The device's region. The system resources ignore per-app locales, which the language chip
 * sets as a bare "en"/"es" with no country, so this still answers "US" after a switch.
 */
internal fun deviceRegion(): String =
    android.content.res.Resources.getSystem().configuration.locales[0].country

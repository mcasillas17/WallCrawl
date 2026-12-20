package wallcrawl.elopenmike.com.feature.program

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.text.DateFormat
import java.util.Date
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.*
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlOutlinedButton
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlPrimaryButton
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.localization.labelRes
import wallcrawl.elopenmike.com.core.ui.theme.CrimsonRedPrimary
import wallcrawl.elopenmike.com.core.ui.theme.SuccessGreen
import wallcrawl.elopenmike.com.core.ui.theme.SuccessGreenDeep

@Composable
fun rememberProgramState(viewModel: ProgramViewModel): ProgramUiState {
    val owner = LocalLifecycleOwner.current
    val state by produceState(ProgramUiState(), viewModel, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.uiState.collect { value = it }
        }
    }
    return state
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramScreen(
    viewModel: ProgramViewModel,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onResume: (String) -> Unit,
    onOpenHistory: (String) -> Unit
) {
    ProgramScreen(
        rememberProgramState(viewModel),
        viewModel::act,
        viewModel::confirm,
        viewModel::dismissConfirmation,
        viewModel::retry,
        onBack,
        onEditProfile,
        onResume,
        onOpenHistory
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProgramScreen(
    state: ProgramUiState,
    onAction: (ProgramAction) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onResume: (String) -> Unit,
    onOpenHistory: (String) -> Unit
) {
    val successAccent = programSuccessColor()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.program_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.action_back),
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    windowInsets = WindowInsets(0),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                        navigationIconContentColor = MaterialTheme.colorScheme.onSurface
                    )
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .testTag("program-management"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            state.activeSession?.let { session ->
                WallCrawlCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = CrimsonRedPrimary
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FitnessCenter,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.program_active_workout),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        WallCrawlPrimaryButton(
                            text = stringResource(R.string.today_action_resume),
                            onClick = { onResume(session.id) },
                            showForwardArrow = true
                        )
                    }
                }
            }

            ProgramSummary(state, successAccent = successAccent, onRetry = onRetry)

            val read = state.program
            val enabled = !state.loading && !state.saving && state.activeSession == null && read != null
            when (read) {
                is ProgramReadState.Empty -> {
                    if (read.profile == null) {
                        Text(
                            text = stringResource(R.string.program_profile_unavailable),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    WallCrawlPrimaryButton(
                        text = stringResource(R.string.program_start),
                        onClick = { onAction(ProgramAction.START) },
                        enabled = enabled && read.profile != null,
                        showForwardArrow = true
                    )
                }

                is ProgramReadState.Supported -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (read.enrollment.status) {
                            ProgramStatus.ACTIVE -> {
                                WallCrawlPrimaryButton(
                                    text = stringResource(R.string.program_pause),
                                    onClick = { onAction(ProgramAction.PAUSE) },
                                    enabled = enabled
                                )
                                WallCrawlOutlinedButton(
                                    text = stringResource(R.string.program_restart),
                                    onClick = { onAction(ProgramAction.RESTART) },
                                    enabled = enabled && read.profileFailure == null,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            ProgramStatus.PAUSED -> {
                                WallCrawlPrimaryButton(
                                    text = stringResource(R.string.program_resume),
                                    onClick = { onAction(ProgramAction.RESUME) },
                                    enabled = enabled && read.profileFailure == null,
                                    showForwardArrow = true
                                )
                                WallCrawlOutlinedButton(
                                    text = stringResource(R.string.program_restart),
                                    onClick = { onAction(ProgramAction.RESTART) },
                                    enabled = enabled && read.profileFailure == null,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            ProgramStatus.COMPLETED -> {
                                WallCrawlPrimaryButton(
                                    text = stringResource(R.string.program_restart),
                                    onClick = { onAction(ProgramAction.RESTART) },
                                    enabled = enabled && read.profileFailure == null,
                                    showForwardArrow = true
                                )
                            }
                        }
                        ReplaceButton(enabled = enabled, onAction = onAction)
                    }

                    val completedSessions = read.sessions.filter { it.status == SessionStatus.COMPLETED }
                    CompletedProgramSessionsSection(
                        completedSessions = completedSessions,
                        successAccent = successAccent,
                        onOpenHistory = onOpenHistory
                    )
                }

                is ProgramReadState.Unsupported -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (read.status == ProgramStatus.ACTIVE.name) {
                            WallCrawlOutlinedButton(
                                text = stringResource(R.string.program_pause),
                                onClick = { onAction(ProgramAction.PAUSE) },
                                enabled = enabled,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        ReplaceButton(enabled = enabled, onAction = onAction)
                    }
                }

                null -> Unit
            }

            ProgramHowItWorksCard()

            EditProfileActionRow(onEditProfile = onEditProfile)
        }
    }

    state.confirmation?.let { confirmation ->
        ProgramConfirmationDialog(
            confirmation = confirmation,
            program = state.program,
            saving = state.saving,
            onConfirm = onConfirm,
            onDismiss = onDismiss
        )
    }
}

@Composable
private fun ReplaceButton(enabled: Boolean, onAction: (ProgramAction) -> Unit) {
    WallCrawlOutlinedButton(
        text = stringResource(R.string.program_replace),
        onClick = { onAction(ProgramAction.REPLACE) },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgramSummary(
    state: ProgramUiState,
    successAccent: Color,
    onRetry: () -> Unit
) {
    WallCrawlCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("program-summary"),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.program_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val supported = state.program as? ProgramReadState.Supported
                if (supported != null) {
                    ProgramStatusBadge(status = supported.enrollment.status, successAccent = successAccent)
                }
            }

            if (state.loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            state.error?.let { errorRes ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(errorRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    WallCrawlOutlinedButton(
                        text = stringResource(R.string.action_try_again),
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            when (val read = state.program) {
                is ProgramReadState.Empty -> {
                    Text(
                        text = stringResource(R.string.program_optional),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProgramBlockPreviewRow(
                            title = stringResource(R.string.ux_program_block_one_preview),
                            subtitle = stringResource(R.string.program_objective_first)
                        )
                        ProgramBlockPreviewRow(
                            title = stringResource(R.string.ux_program_block_two_preview),
                            subtitle = stringResource(R.string.program_objective_second)
                        )
                    }
                    read.profile?.let { profile ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ProgramConfigurationGrid(
                            primary = profile.primaryGoal.name,
                            goals = profile.goals.map { it.name }.sorted(),
                            frequency = profile.daysPerWeek
                        )
                    }
                }

                is ProgramReadState.Unsupported -> {
                    Text(
                        text = stringResource(R.string.program_unsupported),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProgramConfigurationGrid(
                        primary = read.facts.primaryGoal,
                        goals = read.facts.goals,
                        frequency = read.facts.sessionsPerWeek
                    )
                    Text(
                        text = stringResource(R.string.program_recorded_status, read.status),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(
                            R.string.program_policies,
                            read.facts.lifecyclePolicyVersion,
                            read.facts.configurationPolicyVersion
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                is ProgramReadState.Supported -> {
                    val enrollment = read.enrollment
                    val sessionsPerWeek = enrollment.configuration.sessionsPerWeek
                    val totalSlots = sessionsPerWeek * 4
                    val completedSlots = read.progress.completedSlots.coerceIn(0, totalSlots)
                    val fraction = if (totalSlots > 0) completedSlots.toFloat() / totalSlots.toFloat() else 0f

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.program_progress,
                                    count(completedSlots),
                                    count(totalSlots)
                                ),
                                style = MaterialTheme.typography.titleMedium.withTabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${count(completedSlots)}/${count(totalSlots)}",
                                style = MaterialTheme.typography.labelLarge.withTabularNumbers(),
                                color = if (enrollment.status == ProgramStatus.COMPLETED) {
                                    successAccent
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (enrollment.status == ProgramStatus.COMPLETED) {
                                successAccent
                            } else {
                                CrimsonRedPrimary
                            },
                            trackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    }

                    ProgramSlotTracker(
                        sessionsPerWeek = sessionsPerWeek,
                        completedSlots = completedSlots,
                        nextSlotOrdinal = read.progress.nextPosition?.slotOrdinal,
                        successAccent = successAccent
                    )

                    read.progress.nextPosition?.let { position ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ux_program_up_next),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = positionText(position),
                                style = MaterialTheme.typography.titleSmall.withTabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    objectiveRes(
                                        if (position.blockNumber == 1) ProgramObjective.ESTABLISH_ROUTINE
                                        else ProgramObjective.CONTINUE_AND_RECORD
                                    )
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (enrollment.status == ProgramStatus.COMPLETED) {
                        Text(
                            text = stringResource(R.string.program_completed_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ProgramConfigurationGrid(
                        primary = enrollment.configuration.primaryGoal.name,
                        goals = enrollment.configuration.goals.map { it.name },
                        frequency = enrollment.configuration.sessionsPerWeek
                    )

                    read.profileFailure?.let { failure ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(programFailureRes(failure)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                null -> Unit
            }
        }
    }
}

@Composable
private fun ProgramStatusBadge(status: ProgramStatus, successAccent: Color) {
    val labelRes = when (status) {
        ProgramStatus.ACTIVE -> R.string.program_active
        ProgramStatus.PAUSED -> R.string.program_paused
        ProgramStatus.COMPLETED -> R.string.program_completed
    }
    val tint = when (status) {
        ProgramStatus.ACTIVE -> MaterialTheme.colorScheme.primary
        ProgramStatus.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
        ProgramStatus.COMPLETED -> successAccent
    }
    val border = when (status) {
        ProgramStatus.ACTIVE -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        ProgramStatus.PAUSED -> MaterialTheme.colorScheme.outline
        ProgramStatus.COMPLETED -> successAccent.copy(alpha = 0.55f)
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (status == ProgramStatus.COMPLETED) {
            Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(tint)
            )
        }
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = tint
        )
    }
}

@Composable
private fun ProgramSlotTracker(
    sessionsPerWeek: Int,
    completedSlots: Int,
    nextSlotOrdinal: Int?,
    successAccent: Color
) {
    val totalSlots = sessionsPerWeek * 4
    val trackerA11y = stringResource(
        R.string.ux_program_slot_tracker_a11y,
        count(completedSlots),
        count(totalSlots)
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("program-slot-tracker")
            .semantics(mergeDescendants = true) { contentDescription = trackerA11y },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for (block in 1..2) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.ux_program_block_label, count(block)),
                    style = MaterialTheme.typography.labelMedium.withTabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                for (weekOffset in 0..1) {
                    val weekIndex = (block - 1) * 2 + weekOffset
                    val weekNumber = weekIndex + 1
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.ux_program_week_short, count(weekNumber)),
                            style = MaterialTheme.typography.labelSmall.withTabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (sessionOffset in 0 until sessionsPerWeek) {
                                val ordinal = weekIndex * sessionsPerWeek + sessionOffset
                                val isCompleted = ordinal < completedSlots
                                val isNext = ordinal == nextSlotOrdinal
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(
                                            when {
                                                isCompleted -> successAccent
                                                isNext -> CrimsonRedPrimary
                                                else -> MaterialTheme.colorScheme.surface
                                            }
                                        )
                                        .then(
                                            if (!isCompleted && !isNext) {
                                                Modifier.border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.outlineVariant,
                                                    RoundedCornerShape(5.dp)
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgramBlockPreviewRow(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.withTabularNumbers(),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CompletedProgramSessionsSection(
    completedSessions: List<ProgramSlotSession>,
    successAccent: Color,
    onOpenHistory: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.program_completed_history),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            if (completedSessions.isNotEmpty()) {
                Text(
                    text = count(completedSessions.size),
                    style = MaterialTheme.typography.labelLarge.withTabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (completedSessions.isEmpty()) {
            Text(
                text = stringResource(R.string.ux_program_no_completed_sessions),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            completedSessions.forEach { slot ->
                Card(
                    onClick = { onOpenHistory(slot.association.sessionId) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { role = Role.Button },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = successAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = positionText(slot.association.snapshot.position),
                                style = MaterialTheme.typography.titleSmall.withTabularNumbers(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            slot.completedAtEpochMillis?.let { timestamp ->
                                Text(
                                    text = formatTimestamp(timestamp),
                                    style = MaterialTheme.typography.bodySmall.withTabularNumbers(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgramHowItWorksCard() {
    WallCrawlCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("program-how-it-works"),
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.ux_program_how_it_works),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            listOf(
                R.string.ux_program_rule_weeks,
                R.string.ux_program_rule_advance,
                R.string.ux_program_rule_allowances
            ).forEach { ruleRes ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Text(
                        text = stringResource(ruleRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun EditProfileActionRow(onEditProfile: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onEditProfile),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.program_edit_profile),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProgramConfirmationDialog(
    confirmation: ProgramConfirmation,
    program: ProgramReadState?,
    saving: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val title = stringResource(
        if (confirmation.action == ProgramAction.RESTART) R.string.program_restart
        else R.string.program_replace
    )
    val body = stringResource(R.string.program_restart_confirmation)
    val summaryText = when (program) {
        is ProgramReadState.Supported -> stringResource(
            R.string.ux_program_dialog_summary,
            count(program.progress.completedSlots),
            count(program.enrollment.configuration.sessionsPerWeek * 4)
        )
        is ProgramReadState.Unsupported -> stringResource(R.string.ux_program_dialog_summary_unsupported)
        else -> null
    }
    val confirm = stringResource(R.string.program_confirm)
    val keep = stringResource(R.string.program_keep)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                summaryText?.let { summary ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.titleSmall.withTabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !saving) {
                Text(
                    text = confirm,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = keep,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    )
}

@Composable
fun ProgramAssociationText(association: ProgramHistoryAssociation) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.program_recorded_heading),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = positionText(association.position),
            style = MaterialTheme.typography.titleSmall.withTabularNumbers(),
            color = MaterialTheme.colorScheme.primary
        )
        val known = association.supportedSnapshot
        Text(
            text = if (known != null) {
                stringResource(objectiveRes(known.objective))
            } else {
                stringResource(R.string.program_recorded_objective, association.objective)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ProgramConfigurationGrid(
            primary = association.facts.primaryGoal,
            goals = association.facts.goals,
            frequency = association.facts.sessionsPerWeek
        )
        if (known == null) {
            Text(
                text = stringResource(R.string.program_unsupported),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(
                    R.string.program_policies,
                    association.facts.lifecyclePolicyVersion,
                    association.facts.configurationPolicyVersion
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProgramConfigurationGrid(primary: String, goals: List<String>, frequency: Int) {
    val separator = stringResource(R.string.list_separator)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ProgramConfigItem(
            label = stringResource(R.string.ux_program_primary_goal_label),
            value = goalText(primary)
        )
        ProgramConfigItem(
            label = stringResource(R.string.ux_program_goals_label),
            value = goals.map { goalText(it) }.joinToString(separator)
        )
        ProgramConfigItem(
            label = stringResource(R.string.ux_program_frequency_label),
            value = count(frequency),
            tabular = true
        )
    }
}

@Composable
private fun ProgramConfigItem(label: String, value: String, tabular: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (tabular) {
                MaterialTheme.typography.bodyMedium.withTabularNumbers().copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun goalText(name: String): String =
    FitnessGoal.entries.firstOrNull { it.name == name }?.let { stringResource(it.labelRes) } ?: name

@Composable
internal fun positionText(position: ProgramPosition): String = stringResource(
    R.string.program_position,
    count(position.blockNumber),
    count(position.weekNumber),
    count(position.sessionInWeek)
)

@Composable
private fun count(number: Int) = LocaleFormatting.formatCount(number, LocalConfiguration.current.locales[0])

@Composable
private fun formatTimestamp(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, LocalConfiguration.current.locales[0])
        .format(Date(timestamp))

@Composable
private fun programSuccessColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) SuccessGreen else SuccessGreenDeep

private fun TextStyle.withTabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")

private fun objectiveRes(objective: ProgramObjective) = when (objective) {
    ProgramObjective.ESTABLISH_ROUTINE -> R.string.program_objective_first
    ProgramObjective.CONTINUE_AND_RECORD -> R.string.program_objective_second
}

@Composable
internal fun ProgramPlanningChoice(
    selected: WorkoutPlanningIntent,
    programAvailable: Boolean,
    enabled: Boolean,
    onSelect: (WorkoutPlanningIntent) -> Unit
) {
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        WorkoutPlanningIntent.entries.forEach { intent ->
            val available = enabled && (intent == WorkoutPlanningIntent.ORDINARY || programAvailable)
            Row(
                Modifier
                    .fillMaxWidth()
                    .testTag("planning-${intent.name}")
                    .selectable(
                        selected = selected == intent,
                        enabled = available,
                        role = Role.RadioButton,
                        onClick = { onSelect(intent) }
                    )
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selected == intent, onClick = null, enabled = available)
                Text(
                    stringResource(
                        if (intent == WorkoutPlanningIntent.PROGRAM) R.string.program_session_choice
                        else R.string.guided_train_ordinary
                    ),
                    color = if (available) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}


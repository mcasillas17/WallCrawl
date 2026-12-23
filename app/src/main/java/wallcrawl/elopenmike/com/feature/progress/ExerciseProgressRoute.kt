package wallcrawl.elopenmike.com.feature.progress

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.StateFlow
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.ui.adaptive.LocalWindowWidthClass
import wallcrawl.elopenmike.com.core.ui.components.WallCrawlCard
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider

internal const val PROGRESS_LOADING_SKELETON_TAG = "progress-loading-skeleton"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExerciseProgressRoute(
    viewModel: ProgressViewModel,
    onOpenProfile: () -> Unit,
    onOpenTrain: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenTrends: () -> Unit,
    onOpenMuscles: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenSession: (String) -> Unit,
    visualProvider: ExerciseVisualProvider? = null
) {
    RefreshProgressOnClockChange(viewModel)
    val history by viewModel.exerciseHistoryState.collectWhileResumed(ExerciseHistoryUiState.Loading)
    val chartState = rememberSaveableStateHolder()

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val compactHeader = LocalWindowInfo.current.containerDpSize.width < 305.dp * LocalDensity.current.fontScale
            Text(
                stringResource(R.string.nav_progress),
                Modifier.weight(1f).semantics { heading() },
                style = if (compactHeader) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge
            )
            if (compactHeader) {
                IconButton(onClick = onOpenHistory) {
                    Icon(Icons.Default.History, stringResource(R.string.history_title), tint = MaterialTheme.colorScheme.primary)
                }
            } else TextButton(onClick = onOpenHistory, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.progress_history))
            }
            if (!LocalWindowWidthClass.current.usesNavigationRail) {
                IconButton(onClick = onOpenProfile) {
                    Icon(Icons.Outlined.AccountCircle, stringResource(R.string.guided_profile_settings))
                }
            }
        }

        // Share the width on phones, but allow longer translations and larger fonts to scroll.
        val tabWidth = ((LocalWindowInfo.current.containerDpSize.width - 24.dp) / 4).coerceIn(48.dp, 144.dp)
        PrimaryScrollableTabRow(
            selectedTabIndex = 0,
            edgePadding = 12.dp,
            minTabWidth = tabWidth,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = true,
                onClick = {},
                text = { Text(stringResource(R.string.progress_tab_lifts), maxLines = 1) }
            )
            Tab(
                selected = false,
                onClick = onOpenActivity,
                text = {
                    Text(
                        stringResource(R.string.progress_tab_activity),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            )
            Tab(
                selected = false,
                onClick = onOpenTrends,
                text = {
                    Text(
                        stringResource(R.string.progress_tab_trends),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            )
            Tab(
                selected = false,
                onClick = onOpenMuscles,
                text = {
                    Text(
                        stringResource(R.string.progress_tab_muscles),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            )
        }

        when (val state = history) {
            ExerciseHistoryUiState.Loading -> ProgressLoading()
            ExerciseHistoryUiState.NoProfile -> ProgressAction(R.string.progress_no_profile, R.string.guided_progress_train, onOpenTrain)
            ExerciseHistoryUiState.Error -> ProgressAction(R.string.progress_error, R.string.action_try_again, viewModel::refresh, isError = true)
            is ExerciseHistoryUiState.Loaded -> chartState.SaveableStateProvider("chart") {
                Column(
                    Modifier.align(Alignment.CenterHorizontally).widthIn(max = 760.dp).fillMaxWidth()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    ExerciseHistoryContent(state, viewModel::selectHistoryExercise, viewModel::selectHistoryPeriod,
                        viewModel::selectHistoryCustom, onOpenTrain, visualProvider, onOpenSession, onOpenHistory)
                }
            }
        }
    }
}

@Composable
internal fun rememberSkeletonColor(): Color {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHighest
    if (reduceMotion) return baseColor.copy(alpha = 0.6f)
    val transition = rememberInfiniteTransition(label = "progress-skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "progress-skeleton-alpha"
    )
    return baseColor.copy(alpha = alpha)
}

@Composable
internal fun ProgressLoading() {
    val skeletonColor = rememberSkeletonColor()
    val loadingLabel = stringResource(R.string.progress_loading_label)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(PROGRESS_LOADING_SKELETON_TAG)
            .clearAndSetSemantics { contentDescription = loadingLabel },
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Picker bar placeholder
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(skeletonColor)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.fillMaxWidth(.42f).height(24.dp).clip(RoundedCornerShape(8.dp)).background(skeletonColor))
            Box(Modifier.width(96.dp).height(24.dp).clip(RoundedCornerShape(8.dp)).background(skeletonColor))
        }
        // Main chart / summary card placeholder
        WallCrawlCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = MaterialTheme.colorScheme.outlineVariant
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Box(Modifier.fillMaxWidth(0.35f).height(16.dp).clip(RoundedCornerShape(6.dp)).background(skeletonColor))
                    Box(Modifier.width(56.dp).height(16.dp).clip(RoundedCornerShape(6.dp)).background(skeletonColor))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    listOf(0.45f, 0.65f, 0.55f, 0.85f, 0.72f).forEach { fraction ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((112 * fraction).dp)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(skeletonColor)
                        )
                    }
                }
                Box(Modifier.fillMaxWidth(0.5f).height(14.dp).clip(RoundedCornerShape(6.dp)).background(skeletonColor))
            }
        }
        // Secondary metrics card placeholder
        WallCrawlCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = MaterialTheme.colorScheme.outlineVariant
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth(0.45f).height(16.dp).clip(RoundedCornerShape(6.dp)).background(skeletonColor))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(10.dp)).background(skeletonColor))
                    Box(Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(10.dp)).background(skeletonColor))
                }
            }
        }
    }
}

@Composable
internal fun ProgressAction(
    @StringRes message: Int,
    @StringRes action: Int,
    onClick: () -> Unit,
    isError: Boolean = false
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(message),
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onClick) { Text(stringResource(action)) }
    }
}

@Composable
internal fun <T> StateFlow<T>.collectWhileResumed(initial: T): State<T> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(initial, this, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { collect { value = it } }
    }
}

@Composable
internal fun RefreshProgressOnClockChange(viewModel: ProgressViewModel) {
    val context = LocalContext.current
    DisposableEffect(viewModel, context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = viewModel.refresh()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
}

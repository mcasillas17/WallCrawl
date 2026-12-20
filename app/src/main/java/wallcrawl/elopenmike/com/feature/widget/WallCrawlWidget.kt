package wallcrawl.elopenmike.com.feature.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.WallCrawlApplication
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.theme.GraphiteBorder
import wallcrawl.elopenmike.com.core.ui.theme.GraphiteSurface
import wallcrawl.elopenmike.com.core.ui.theme.GraphiteSurfaceElevated
import wallcrawl.elopenmike.com.core.ui.theme.LightBorder
import wallcrawl.elopenmike.com.core.ui.theme.LightSurface
import wallcrawl.elopenmike.com.core.ui.theme.LightSurfaceCard
import wallcrawl.elopenmike.com.core.ui.theme.LightTextPrimary
import wallcrawl.elopenmike.com.core.ui.theme.LightTextSecondary
import wallcrawl.elopenmike.com.core.ui.theme.SpiderRedPrimary
import wallcrawl.elopenmike.com.core.ui.theme.TextPrimary
import wallcrawl.elopenmike.com.core.ui.theme.TextSecondary
import wallcrawl.elopenmike.com.core.ui.theme.TextWhite
import wallcrawl.elopenmike.com.core.widget.WallCrawlLaunchAction
import wallcrawl.elopenmike.com.core.widget.WallCrawlWidgetState

/**
 * Offline Jetpack Glance home screen widget showing weekly workout progress, current week streak,
 * and a 1-tap Start Today's Workout / Resume Active Workout action.
 */
class WallCrawlWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = runCatching {
            val container = (context.applicationContext as? WallCrawlApplication)?.container
            container?.widgetSnapshotReader?.readSnapshot()
        }.getOrNull() ?: WallCrawlWidgetState.NeedsOnboarding

        provideContent {
            GlanceTheme {
                WallCrawlWidgetContent(state = state)
            }
        }
    }
}

@Composable
private fun WallCrawlWidgetContent(state: WallCrawlWidgetState) {
    val context = LocalContext.current
    val locale = context.resources.configuration.locales[0]

    val surfaceColor = ColorProvider(day = LightSurface, night = GraphiteSurface)
    val badgeBgColor = ColorProvider(day = LightSurfaceCard, night = GraphiteSurfaceElevated)
    val primaryTextColor = ColorProvider(day = LightTextPrimary, night = TextPrimary)
    val secondaryTextColor = ColorProvider(day = LightTextSecondary, night = TextSecondary)
    val emptySlotColor = ColorProvider(day = LightBorder, night = GraphiteBorder)
    val accentColor = ColorProvider(day = SpiderRedPrimary, night = SpiderRedPrimary)
    val onAccentColor = ColorProvider(day = TextWhite, night = TextWhite)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(20.dp)
            .background(surfaceColor)
            .padding(14.dp)
    ) {
        when (state) {
            WallCrawlWidgetState.NeedsOnboarding -> {
                Column(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = context.getString(R.string.app_name),
                        style = TextStyle(
                            color = primaryTextColor,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1
                    )
                    Spacer(modifier = GlanceModifier.height(6.dp))
                    Text(
                        text = context.getString(R.string.widget_setup_prompt),
                        style = TextStyle(
                            color = secondaryTextColor,
                            fontSize = 12.sp
                        ),
                        maxLines = 2
                    )
                    Spacer(modifier = GlanceModifier.defaultWeight())
                    WidgetActionPill(
                        label = context.getString(R.string.widget_action_setup),
                        backgroundColor = accentColor,
                        textColor = onAccentColor,
                        onClick = actionStartActivity(WallCrawlLaunchAction.openAppIntent(context))
                    )
                }
            }

            is WallCrawlWidgetState.Ready -> {
                val completedText = LocaleFormatting.formatCount(state.completedThisWeek, locale)
                val goalText = LocaleFormatting.formatCount(state.weeklyGoal, locale)
                val streakText = LocaleFormatting.formatCount(state.currentStreakWeeks, locale)
                val streakLabel = context.resources.getQuantityString(
                    R.plurals.widget_streak_weeks,
                    state.currentStreakWeeks,
                    streakText
                )
                val weeklyLabel = context.getString(
                    R.string.widget_weekly_progress,
                    completedText,
                    goalText
                )

                Column(modifier = GlanceModifier.fillMaxSize()) {
                    Row(
                        modifier = GlanceModifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = context.getString(R.string.app_name),
                            style = TextStyle(
                                color = primaryTextColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = GlanceModifier.defaultWeight())
                        Box(
                            modifier = GlanceModifier
                                .cornerRadius(10.dp)
                                .background(badgeBgColor)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = streakLabel,
                                style = TextStyle(
                                    color = primaryTextColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = GlanceModifier.height(8.dp))

                    Text(
                        text = weeklyLabel,
                        style = TextStyle(
                            color = secondaryTextColor,
                            fontSize = 12.sp
                        ),
                        maxLines = 1
                    )

                    Spacer(modifier = GlanceModifier.height(6.dp))

                    Row(modifier = GlanceModifier.fillMaxWidth()) {
                        val slots = state.weeklyGoal.coerceIn(1, 7)
                        for (index in 0 until slots) {
                            if (index > 0) Spacer(modifier = GlanceModifier.width(4.dp))
                            Box(
                                modifier = GlanceModifier
                                    .defaultWeight()
                                    .height(5.dp)
                                    .cornerRadius(3.dp)
                                    .background(
                                        if (index < state.completedThisWeek) accentColor else emptySlotColor
                                    )
                            ) {}
                        }
                    }

                    if (state.hasActiveWorkout) {
                        Spacer(modifier = GlanceModifier.height(6.dp))
                        val setsSummary = context.getString(
                            R.string.widget_active_sets_progress,
                            state.activeSessionName ?: context.getString(R.string.widget_active_workout_fallback),
                            LocaleFormatting.formatCount(state.activeCompletedSets, locale),
                            LocaleFormatting.formatCount(state.activeTotalSets, locale)
                        )
                        Text(
                            text = setsSummary,
                            style = TextStyle(
                                color = secondaryTextColor,
                                fontSize = 11.sp
                            ),
                            maxLines = 1
                        )
                    }

                    Spacer(modifier = GlanceModifier.defaultWeight())

                    val actionLabel = if (state.hasActiveWorkout) {
                        context.getString(R.string.widget_action_resume)
                    } else {
                        context.getString(R.string.widget_action_start_today)
                    }
                    val launchIntent = if (state.activeSessionId != null) {
                        WallCrawlLaunchAction.resumeWorkoutIntent(context, state.activeSessionId)
                    } else {
                        WallCrawlLaunchAction.startTodayWorkoutIntent(context)
                    }

                    WidgetActionPill(
                        label = actionLabel,
                        backgroundColor = accentColor,
                        textColor = onAccentColor,
                        onClick = actionStartActivity(launchIntent)
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetActionPill(
    label: String,
    backgroundColor: androidx.glance.unit.ColorProvider,
    textColor: androidx.glance.unit.ColorProvider,
    onClick: androidx.glance.action.Action
) {
    Box(
        modifier = GlanceModifier
            .fillMaxWidth()
            .cornerRadius(12.dp)
            .background(backgroundColor)
            .clickable(onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = TextStyle(
                color = textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
    }
}

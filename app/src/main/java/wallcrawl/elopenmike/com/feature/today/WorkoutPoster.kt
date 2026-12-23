package wallcrawl.elopenmike.com.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.exercise.visual.ExerciseVisualProvider
import wallcrawl.elopenmike.com.core.model.WorkoutTitleSpec
import wallcrawl.elopenmike.com.core.ui.components.ExerciseStill
import wallcrawl.elopenmike.com.core.ui.localization.generatedWorkoutTitle
import wallcrawl.elopenmike.com.core.ui.localization.labelRes
import wallcrawl.elopenmike.com.core.ui.theme.GraphiteSurface
import wallcrawl.elopenmike.com.core.ui.theme.SpiderRedDeep
import wallcrawl.elopenmike.com.core.ui.theme.TextPrimary
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlDisplayFont
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

@Composable
internal fun WorkoutPoster(
    title: WorkoutTitleSpec,
    exerciseId: String?,
    visualProvider: ExerciseVisualProvider?
) {
    CompositionLocalProvider(LocalContentColor provides TextPrimary) {
        val accent = WallCrawlTheme.extendedColors.brandCta
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).drawWithCache {
            val stripes = Brush.linearGradient(
                .52f to GraphiteSurface, .52f to SpiderRedDeep, .56f to SpiderRedDeep,
                .56f to GraphiteSurface, .58f to GraphiteSurface, .58f to accent.copy(alpha = .58f),
                .66f to accent.copy(alpha = .58f), .66f to GraphiteSurface,
                .68f to GraphiteSurface, .68f to accent,
                end = Offset(size.width, size.width * .38f)
            )
            onDrawBehind {
                drawRect(GraphiteSurface)
                drawRect(stripes)
            }
        }.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val split = stringResource(title.split.labelRes).uppercase(LocalConfiguration.current.locales[0])
                val shortScreen = LocalWindowInfo.current.containerDpSize.height < 680.dp
                val compact = shortScreen || maxWidth < 280.dp
                val preferredStyle = MaterialTheme.typography.displayLarge.copy(
                    fontFamily = WallCrawlDisplayFont,
                    fontSize = if (compact) 42.sp else if (split.length <= 5) 62.sp else 46.sp,
                    lineHeight = if (compact) 44.sp else if (split.length <= 5) 62.sp else 48.sp,
                    fontWeight = FontWeight.Black,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = (-0.5).sp
                )
                // Keep each localized title word intact before assigning space to the figure.
                val measurer = rememberTextMeasurer()
                fun longestWord(label: String, style: TextStyle) =
                    measurer.measure(label.replace(' ', '\n'), style).size.width
                val wordWidth = with(LocalDensity.current) { longestWord(split, preferredStyle).toDp() }
                val emphasis = stringResource(title.emphasis.labelRes)
                val subtitleWidth = with(LocalDensity.current) {
                    longestWord(emphasis, MaterialTheme.typography.titleSmall).toDp()
                }
                // Allow for italic overhang. At large text sizes the art moves to its own row.
                val usable = (maxWidth - 12.dp).coerceAtLeast(1.dp)
                val hasArt = exerciseId != null && visualProvider != null
                val minimumArt = 84.dp
                val stackArt = hasArt && maxOf(wordWidth * .7f, subtitleWidth) + minimumArt > usable
                val room = if (hasArt && !stackArt) usable - minimumArt else usable
                val sideSpace = usable - maxOf(subtitleWidth, minOf(wordWidth, room))
                val style = if (wordWidth > room) {
                    val scale = room / wordWidth
                    preferredStyle.copy(
                        fontSize = preferredStyle.fontSize * scale,
                        lineHeight = preferredStyle.lineHeight * scale
                    )
                } else preferredStyle
                val art: @Composable (Modifier) -> Unit = { modifier ->
                    if (exerciseId != null && visualProvider != null) {
                        ExerciseStill(exerciseId, visualProvider, modifier.clipToBounds(), onDarkSurface = true)
                    }
                }
                if (!hasArt) {
                    PosterTitle(title, split, style, Modifier.fillMaxWidth())
                } else if (stackArt) {
                    Column(Modifier.fillMaxWidth()) {
                        PosterTitle(title, split, style, Modifier.fillMaxWidth())
                        art(Modifier.align(Alignment.End).size(112.dp))
                    }
                } else {
                    val artWidth = minOf(maxWidth * 0.52f, sideSpace, 180.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        PosterTitle(title, split, style, Modifier.weight(1f))
                        art(Modifier.width(artWidth).height(artWidth.coerceAtMost(if (shortScreen) 88.dp else 152.dp)))
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterTitle(title: WorkoutTitleSpec, split: String, style: TextStyle, modifier: Modifier) {
    val spokenTitle = generatedWorkoutTitle(title)
    Column(modifier.clearAndSetSemantics {
        heading()
        text = AnnotatedString(spokenTitle)
    }.padding(vertical = 6.dp)) {
        Text(split, Modifier.fillMaxWidth(), style = style)
        Text(stringResource(title.emphasis.labelRes), Modifier.fillMaxWidth().padding(top = 8.dp),
            style = MaterialTheme.typography.titleSmall)
        if (title.isReEntry) {
            Text(stringResource(R.string.train_reentry_label), color = Color(0xFFDFC4CD),
                style = MaterialTheme.typography.bodySmall)
        }
    }
}

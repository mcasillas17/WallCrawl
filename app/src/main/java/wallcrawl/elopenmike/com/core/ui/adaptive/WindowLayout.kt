package wallcrawl.elopenmike.com.core.ui.adaptive

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Material 3 window width breakpoint separating Compact (< 600dp) from Medium (600–839dp). */
val COMPACT_MAX_WIDTH: Dp = 600.dp

/** Material 3 window width breakpoint separating Medium (600–839dp) from Expanded (>= 840dp). */
val MEDIUM_MAX_WIDTH: Dp = 840.dp

/** Readable maximum column width for single-column surfaces on wide screens. */
val ADAPTIVE_CONTENT_MAX_WIDTH: Dp = 840.dp

/**
 * Pure-Compose Material 3 window width classification without external Gradle dependencies.
 *
 * - [COMPACT]: phones in portrait (`< 600.dp`) — bottom navigation bar and single-pane layouts.
 * - [MEDIUM]: landscape phones, unfolded foldables, small tablets (`600.dp..<840.dp`) —
 *   navigation rail and two-pane active workout.
 * - [EXPANDED]: large tablets and desktop windows (`>= 840.dp`) — navigation rail, centered
 *   readable column width for single-column screens, and two-pane active workout.
 */
enum class WallCrawlWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED;

    val usesNavigationRail: Boolean
        get() = this != COMPACT

    val usesTwoPaneLayout: Boolean
        get() = this != COMPACT

    companion object {
        fun fromWidth(width: Dp): WallCrawlWidthClass = when {
            width < COMPACT_MAX_WIDTH -> COMPACT
            width < MEDIUM_MAX_WIDTH -> MEDIUM
            else -> EXPANDED
        }

        fun fromWidthDp(widthDp: Int): WallCrawlWidthClass = fromWidth(widthDp.dp)
    }
}

/**
 * Active window width class provided at the app shell root. Defaults to [WallCrawlWidthClass.COMPACT]
 * so standalone phone previews and isolated screen tests preserve compact behavior automatically.
 */
val LocalWindowWidthClass = compositionLocalOf { WallCrawlWidthClass.COMPACT }

/**
 * Centers single-column screens within [maxWidth] on wide viewports while keeping full-bleed
 * layout on compact screens and preserving a stable composition tree across resizes/rotations.
 */
@Composable
fun AdaptiveContentContainer(
    modifier: Modifier = Modifier,
    maxWidth: Dp = ADAPTIVE_CONTENT_MAX_WIDTH,
    enabled: Boolean = LocalWindowWidthClass.current != WallCrawlWidthClass.COMPACT,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val innerModifier = if (enabled && maxWidth != Dp.Unspecified) {
            Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
        } else {
            Modifier.fillMaxSize()
        }
        Box(modifier = innerModifier, content = content)
    }
}

package wallcrawl.elopenmike.com.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlDisplayFont
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

/**
 * Brand wordmark for WallCrawl set in Roboto Condensed Black with high-contrast coloring.
 * "WALL" uses the current theme's primary ink, and "CRAWL" renders in white inside the
 * signature scarlet badge (4.77:1 contrast in both Light and Dark themes).
 */
@Composable
fun WallCrawlWordmark(
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    pillScaleFactor: Float = 0.82f,
    spacing: Dp = 5.dp,
    pillCornerRadius: Dp = 5.dp,
    pillHorizontalPadding: Dp = 6.dp,
    pillVerticalPadding: Dp = 2.dp,
    wallModifier: Modifier = Modifier,
    crawlModifier: Modifier = Modifier
) {
    val extendedColors = WallCrawlTheme.extendedColors
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = "WallCrawl" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing)
    ) {
        Text(
            text = "WALL",
            fontFamily = WallCrawlDisplayFont,
            fontSize = fontSize,
            lineHeight = (fontSize.value * 1.1f).sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = wallModifier
        )
        Box(
            modifier = crawlModifier
                .background(extendedColors.brandCta, RoundedCornerShape(pillCornerRadius))
                .padding(horizontal = pillHorizontalPadding, vertical = pillVerticalPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "CRAWL",
                fontFamily = WallCrawlDisplayFont,
                fontSize = (fontSize.value * pillScaleFactor).sp,
                lineHeight = (fontSize.value * pillScaleFactor * 1.1f).sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                color = extendedColors.onBrandCta
            )
        }
    }
}

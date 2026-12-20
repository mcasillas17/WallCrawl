package wallcrawl.elopenmike.com.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting

const val ANALYTICS_CHART_TEST_TAG = "analytics-bar-chart"

/**
 * A readable bar chart: one rounded-top bar per value, scaled to the largest, with [hatched] bars
 * drawn as a softly tinted outline with diagonal lines so a partial week is not marked by colour
 * alone. Reference Y-axis labels/gridlines and optional X-axis markers aid quick visual scanning.
 *
 * It is a picture with a text [description], not an interactive control: every value, and every
 * drill-down, lives in the data list beside it. Nothing is resampled, so the caller bounds the
 * number of values (at most 52: weekly buckets, or a short performance series).
 */
@Composable
fun AnalyticsBarChart(
    values: List<Double>,
    description: String,
    modifier: Modifier = Modifier,
    hatched: Set<Int> = emptySet(),
    startLabel: String? = null,
    endLabel: String? = null,
    midLabel: String? = null,
    formatScaleValue: ((Double) -> String)? = null
) {
    val barColor = MaterialTheme.colorScheme.primary
    val axisColor = MaterialTheme.colorScheme.outline
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val locale = LocalConfiguration.current.locales[0]
    val tabularLabelStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")

    val sanitized = remember(values) {
        values.map { if (it.isFinite() && it > 0.0) it else 0.0 }
    }
    val maximum = remember(sanitized) { sanitized.maxOrNull()?.takeIf { it > 0.0 } ?: 0.0 }
    val hasData = sanitized.isNotEmpty() && maximum > 0.0

    val formatValue: (Double) -> String = formatScaleValue ?: { value ->
        LocaleFormatting.formatMeasurement(value, locale)
    }
    val zeroLabel = formatValue(0.0)
    val topLabel = if (hasData) formatValue(maximum) else ""
    val midScaleLabel = if (hasData) {
        formatValue(maximum / 2.0).takeIf { it != topLabel && it != zeroLabel } ?: ""
    } else ""

    val textMeasurer = rememberTextMeasurer()
    val axisWidth = with(LocalDensity.current) {
        listOf(topLabel, midScaleLabel, zeroLabel)
            .filter(String::isNotEmpty)
            .maxOfOrNull { textMeasurer.measure(it, tabularLabelStyle).size.width }
            ?.toDp()
            ?.plus(8.dp)
            ?: 24.dp
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ANALYTICS_CHART_TEST_TAG)
            .clearAndSetSemantics { contentDescription = description }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(axisWidth)
                    .fillMaxHeight()
                    .padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = topLabel,
                    style = tabularLabelStyle,
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = midScaleLabel,
                    style = tabularLabelStyle,
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = zeroLabel,
                    style = tabularLabelStyle,
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                val topInset = 4.dp.toPx()
                val bottomInset = 2.dp.toPx()
                val plotHeight = (size.height - topInset - bottomInset).coerceAtLeast(1f)
                val baselineY = size.height - bottomInset
                val midY = topInset + plotHeight / 2f
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
                val gridStroke = 1.dp.toPx()

                // Max and mid reference gridlines.
                drawLine(gridColor, Offset(0f, topInset), Offset(size.width, topInset), gridStroke, pathEffect = dashEffect)
                drawLine(gridColor, Offset(0f, midY), Offset(size.width, midY), gridStroke, pathEffect = dashEffect)

                val stroke = 1.5.dp.toPx()
                val hatchStep = 6.dp.toPx()

                if (hasData) {
                    val slot = size.width / sanitized.size.coerceAtLeast(1)
                    val gap = (slot * 0.24f)
                        .coerceIn(1.dp.toPx(), 10.dp.toPx())
                        .coerceAtMost(slot * 0.45f)
                    val barWidth = (slot - gap).coerceAtLeast(1.dp.toPx())

                    sanitized.forEachIndexed { index, value ->
                        val left = index * slot + (slot - barWidth) / 2f
                        val right = left + barWidth
                        if (value <= 0.0) {
                            val tickHeight = 2.dp.toPx()
                            drawRoundRect(
                                color = gridColor,
                                topLeft = Offset(left, baselineY - tickHeight),
                                size = Size(barWidth, tickHeight),
                                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                            )
                        } else {
                            val barHeight = ((value / maximum).toFloat() * plotHeight)
                                .coerceAtLeast(3.dp.toPx())
                            val top = (baselineY - barHeight).coerceAtLeast(topInset)
                            val radius = minOf(6.dp.toPx(), barWidth / 2f, barHeight)
                            val barPath = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        left = left,
                                        top = top,
                                        right = right,
                                        bottom = baselineY,
                                        topLeftCornerRadius = CornerRadius(radius, radius),
                                        topRightCornerRadius = CornerRadius(radius, radius),
                                        bottomLeftCornerRadius = CornerRadius.Zero,
                                        bottomRightCornerRadius = CornerRadius.Zero
                                    )
                                )
                            }
                            if (index in hatched) {
                                drawPath(barPath, color = barColor.copy(alpha = 0.14f))
                                clipPath(barPath) {
                                    var x = left - plotHeight
                                    while (x < right) {
                                        drawLine(
                                            color = barColor,
                                            start = Offset(x, baselineY),
                                            end = Offset(x + plotHeight, topInset),
                                            strokeWidth = stroke
                                        )
                                        x += hatchStep
                                    }
                                }
                                drawPath(barPath, color = barColor, style = Stroke(width = stroke))
                            } else {
                                drawPath(barPath, color = barColor)
                            }
                        }
                    }
                }

                drawLine(axisColor, Offset(0f, baselineY), Offset(size.width, baselineY), stroke)
            }
        }

        if (startLabel != null || endLabel != null || midLabel != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = axisWidth, top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = startLabel.orEmpty(),
                    style = tabularLabelStyle,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (midLabel != null) {
                    Text(
                        text = midLabel,
                        style = tabularLabelStyle,
                        color = labelColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = endLabel.orEmpty(),
                    style = tabularLabelStyle,
                    color = labelColor,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

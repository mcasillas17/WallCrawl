package wallcrawl.elopenmike.com.feature.progress

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import wallcrawl.elopenmike.com.R
import wallcrawl.elopenmike.com.core.model.PerformanceSeries
import wallcrawl.elopenmike.com.core.model.PerformanceShape
import wallcrawl.elopenmike.com.core.ui.format.LocaleFormatting
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

internal data class ChartYAxisRange(
    val min: Double,
    val mid: Double,
    val max: Double
) {
    val span: Double get() = max(max - min, 0.000001)
}

internal fun computeChartYAxisRange(
    values: List<Double>,
    integerAxis: Boolean = false
): ChartYAxisRange {
    val finite = values.filter(Double::isFinite)
    if (finite.isEmpty()) return ChartYAxisRange(0.0, 0.5, 1.0)
    val dataMin = finite.min()
    val dataMax = finite.max()
    if (dataMax <= 0.0 && dataMin >= 0.0) {
        return if (integerAxis) ChartYAxisRange(0.0, 1.0, 2.0) else ChartYAxisRange(0.0, 0.5, 1.0)
    }
    if (dataMax == dataMin) {
        val rawPad = niceAxisStep(abs(dataMax) * 0.2)
        val pad = if (integerAxis) max(1.0, ceil(rawPad)) else rawPad
        val rawMin = dataMax - pad
        val min = if (dataMin >= 0.0 && rawMin < 0.0) 0.0 else rawMin
        val max = if (min == 0.0 && dataMax > 0.0) dataMax * 2.0 else dataMax + pad
        return ChartYAxisRange(min = min, mid = (min + max) / 2.0, max = max)
    }
    val span = dataMax - dataMin
    val rawStep = niceAxisStep(span / 4.0)
    val step = if (integerAxis) max(1.0, ceil(rawStep)) else rawStep
    val rawMin = dataMin - span * 0.15
    val rawMax = dataMax + span * 0.15
    var yMin = floor(rawMin / step) * step
    if (dataMin >= 0.0 && yMin < 0.0) yMin = 0.0
    var yMax = ceil(rawMax / step) * step
    if (yMax <= yMin) yMax = yMin + step * 2.0
    return ChartYAxisRange(min = yMin, mid = (yMin + yMax) / 2.0, max = yMax)
}

private fun niceAxisStep(rawStep: Double): Double {
    if (!rawStep.isFinite() || rawStep <= 0.0) return 1.0
    val exponent = floor(log10(rawStep))
    val magnitude = 10.0.pow(exponent)
    val fraction = rawStep / magnitude
    val niceFraction = when {
        fraction <= 1.0 -> 1.0
        fraction <= 2.0 -> 2.0
        fraction <= 2.5 -> 2.5
        fraction <= 5.0 -> 5.0
        else -> 10.0
    }
    return niceFraction * magnitude
}

@Composable
internal fun ExerciseHistoryChart(
    state: ExerciseHistoryUiState.Loaded,
    series: PerformanceSeries,
    dateFormat: DateTimeFormatter,
    locale: Locale
) {
    val points = series.observations
    var selectedSession by rememberSaveable { mutableStateOf<String?>(null) }
    val index = remember(points, selectedSession) {
        points.indexOfFirst { it.sessionId == selectedSession }.takeIf { it >= 0 } ?: points.lastIndex
    }
    val point = points[index]
    val onSelect: (Int) -> Unit = { selectedSession = points[it].sessionId }
    val weighted = series.shape == PerformanceShape.WEIGHTED_REPS
    // When the only observations are from one day, a month-wide axis can put them
    // within a fraction of a pixel. Keep the filter and show the actual times on the axis.
    val first = Instant.ofEpochMilli(points.first().completedAtTimestamp).atZone(state.zoneId)
    val last = Instant.ofEpochMilli(points.last().completedAtTimestamp).atZone(state.zoneId)
    val intraday = first.toLocalDate() == last.toLocalDate() && first.isBefore(last)
    val fractions = remember(points, state.start, state.end, state.zoneId) {
        val start = if (intraday) points.first().completedAtTimestamp else
            state.start.atStartOfDay(state.zoneId).toInstant().toEpochMilli()
        val end = if (intraday) points.last().completedAtTimestamp else
            state.end.plusDays(1).atStartOfDay(state.zoneId).toInstant().toEpochMilli()
        FloatArray(points.size) { i ->
            ((points[i].completedAtTimestamp - start).toDouble() / (end - start)).toFloat().coerceIn(0f, 1f)
        }
    }
    val timestamp = Instant.ofEpochMilli(point.completedAtTimestamp).atZone(state.zoneId)
    val sameDay = remember(points, index, state.zoneId) {
        listOfNotNull(points.getOrNull(index - 1), points.getOrNull(index + 1)).any {
            Instant.ofEpochMilli(it.completedAtTimestamp).atZone(state.zoneId).toLocalDate() == timestamp.toLocalDate()
        }
    }
    val selectedDate = if (sameDay) DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale).format(timestamp) else dateFormat.format(timestamp)
    val primary = MaterialTheme.colorScheme.primary
    val tabularLabelSmall = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    Column(
        Modifier.fillMaxWidth().testTag("exercise-history-chart"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (!series.shape.charted) {
            Text(stringResource(if (series.shape == PerformanceShape.ASSISTED_REPS) R.string.analytics_shape_assisted
                else R.string.analytics_shape_distance_time), style = MaterialTheme.typography.labelMedium)
        }
        val value = observationValue(series.shape, point, state.preferredUnit)
        val previous = points.getOrNull(index - 1)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                value,
                style = (when {
                    value.length <= 8 -> MaterialTheme.typography.displayMedium
                    value.length <= 18 -> MaterialTheme.typography.headlineMedium
                    else -> MaterialTheme.typography.titleLarge
                }).copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold)
            )
            if (previous != null && series.shape.charted) {
                // A heavier set with fewer reps is not necessarily an improvement.
                if (weighted) {
                    Text(stringResource(R.string.history_chart_prior,
                        observationValue(series.shape, previous, state.preferredUnit)),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            performanceChange(series.shape, previous, point, state.preferredUnit),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = if (point.value > previous.value) WallCrawlTheme.extendedColors.success else MaterialTheme.colorScheme.onSurface
                        )
                        Text(stringResource(R.string.history_chart_vs_previous), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (points.size == 1) {
            Text(selectedDate, style = MaterialTheme.typography.titleSmall)
            if (series.shape.charted) {
                Text(stringResource(R.string.history_chart_baseline), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (series.shape.charted) {
            val metrics = remember(points, series.shape) {
                buildList {
                    add(points.map { it.value })
                    if (weighted) add(points.map { requireNotNull(it.reps).toDouble() })
                }
            }
            val ranges = remember(metrics, series.shape) {
                metrics.mapIndexed { axis, values ->
                    val integerAxis = when {
                        weighted && axis == 1 -> true
                        series.shape == PerformanceShape.BODYWEIGHT_REPS -> true
                        series.shape == PerformanceShape.HOLD_DURATION -> true
                        series.shape == PerformanceShape.TIME_ONLY -> true
                        else -> false
                    }
                    computeChartYAxisRange(values, integerAxis = integerAxis)
                }
            }
            val scaleLabels = remember(ranges, locale) {
                ranges.map { range ->
                    Triple(
                        LocaleFormatting.formatMeasurement(range.max, locale),
                        LocaleFormatting.formatMeasurement(range.mid, locale),
                        LocaleFormatting.formatMeasurement(range.min, locale)
                    )
                }
            }
            val measure = rememberTextMeasurer()
            val axisWidth = with(LocalDensity.current) {
                scaleLabels
                    .flatMap { listOf(it.first, it.second, it.third) }
                    .maxOf { measure.measure(it, tabularLabelSmall).size.width }
                    .toDp() + 8.dp
            }
            metrics.forEachIndexed { axis, values ->
                val (label, readout) = when {
                    weighted && axis == 0 -> stringResource(R.string.history_chart_weight) to
                        stringResource(R.string.progress_volume_value, LocaleFormatting.formatMeasurement(point.value, locale), state.preferredUnit.symbol)
                    weighted || series.shape == PerformanceShape.BODYWEIGHT_REPS -> stringResource(R.string.analytics_metric_reps) to
                        LocaleFormatting.formatCount(values[index].toInt(), locale)
                    else -> stringResource(if (series.shape == PerformanceShape.DISTANCE_ONLY) R.string.history_chart_distance
                        else R.string.summary_metric_duration) to observationValue(series.shape, point, state.preferredUnit)
                }
                val (maxLabel, midLabel, minLabel) = scaleLabels[axis]
                Plot(
                    showHeader = weighted,
                    label = label,
                    readout = readout,
                    date = selectedDate,
                    values = values,
                    range = ranges[axis],
                    fractions = fractions,
                    selected = index,
                    onSelect = onSelect,
                    color = if (axis == 0) primary else MaterialTheme.colorScheme.secondary,
                    maxLabel = maxLabel,
                    midLabel = midLabel,
                    minLabel = minLabel,
                    axisWidth = axisWidth,
                    height = if (weighted) 72.dp else 180.dp
                )
            }
            Row(Modifier.fillMaxWidth().padding(start = axisWidth), horizontalArrangement = Arrangement.SpaceBetween) {
                if (intraday) {
                    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
                    AxisText(time.format(first), Modifier.weight(1f))
                    AxisText(time.format(last), Modifier.weight(1f), TextAlign.End)
                } else if (state.start == state.end) {
                    AxisText(dateFormat.format(state.start), Modifier.fillMaxWidth(), TextAlign.Center)
                } else {
                    AxisText(dateFormat.format(state.start), Modifier.weight(1f))
                    AxisText(dateFormat.format(state.end), Modifier.weight(1f), TextAlign.End)
                }
            }
        }
        if (points.size > 1) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onSelect(index - 1) }, enabled = index > 0) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.history_chart_previous))
                }
                Text(
                    selectedDate,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    textAlign = TextAlign.Center
                )
                IconButton(onClick = { onSelect(index + 1) }, enabled = index < points.lastIndex) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.history_chart_next))
                }
            }
        }
    }
}

@Composable
private fun AxisText(label: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) {
    Text(
        text = label,
        modifier = modifier,
        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align
    )
}

@Composable
private fun Plot(
    showHeader: Boolean,
    label: String,
    readout: String,
    date: String,
    values: List<Double>,
    range: ChartYAxisRange,
    fractions: FloatArray,
    selected: Int,
    onSelect: (Int) -> Unit,
    color: Color,
    maxLabel: String,
    midLabel: String,
    minLabel: String,
    axisWidth: Dp,
    height: Dp
) {
    if (showHeader) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        Text(
            text = readout,
            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
    val selectedDescription = stringResource(R.string.history_chart_selected_point, date, readout)
    val latestSelection by rememberUpdatedState(onSelect)
    val selectedIndex = rememberUpdatedState(selected)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val baseline = MaterialTheme.colorScheme.outline
    val surface = MaterialTheme.colorScheme.background
    val inset = with(LocalDensity.current) { 8.dp.toPx() }
    fun position(i: Int, size: Size): Offset {
        val normalized = ((values[i] - range.min) / range.span).toFloat().coerceIn(0f, 1f)
        return Offset(
            inset + fractions[i] * (size.width - 2 * inset),
            size.height - inset - normalized * (size.height - 2 * inset)
        )
    }
    Row(Modifier.fillMaxWidth().height(height).padding(vertical = 2.dp)) {
        Column(
            Modifier.width(axisWidth).fillMaxHeight().padding(end = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            AxisText(maxLabel)
            AxisText(midLabel)
            AxisText(minLabel)
        }
        Box(Modifier.weight(1f).fillMaxHeight()
            .semantics {
                contentDescription = label
                stateDescription = selectedDescription
                if (values.size > 1) {
                    progressBarRangeInfo = ProgressBarRangeInfo(selected.toFloat(), 0f..values.lastIndex.toFloat(), values.size - 2)
                    setProgress { position ->
                        latestSelection(position.roundToInt().coerceIn(values.indices))
                        true
                    }
                }
            }
            .pointerInput(fractions, values, range, inset) {
                detectTapGestures { tap ->
                    val bounds = size.toSize()
                    latestSelection(fractions.indices.minBy { (position(it, bounds) - tap).getDistanceSquared() })
                }
            }
            .drawWithCache {
                val bottom = size.height - inset
                val mid = inset + (bottom - inset) / 2f
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f)
                val line = Path().apply {
                    val first = position(0, size)
                    moveTo(first.x, first.y)
                    for (i in 1..values.lastIndex) {
                        val next = position(i, size)
                        lineTo(next.x, next.y)
                    }
                }
                val area = if (values.size > 1) {
                    Path().apply {
                        val first = position(0, size)
                        val last = position(values.lastIndex, size)
                        moveTo(first.x, bottom)
                        lineTo(first.x, first.y)
                        for (i in 1..values.lastIndex) {
                            val next = position(i, size)
                            lineTo(next.x, next.y)
                        }
                        lineTo(last.x, bottom)
                        close()
                    }
                } else null
                val areaBrush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.16f), Color.Transparent),
                    startY = inset,
                    endY = bottom
                )
                onDrawBehind {
                    drawLine(grid, Offset(inset, inset), Offset(size.width - inset, inset), 1.dp.toPx(), pathEffect = dashEffect)
                    drawLine(grid, Offset(inset, mid), Offset(size.width - inset, mid), 1.dp.toPx(), pathEffect = dashEffect)
                    drawLine(baseline, Offset(inset, bottom), Offset(size.width - inset, bottom), 1.dp.toPx())
                    if (area != null) {
                        drawPath(area, brush = areaBrush)
                    }
                    val current = position(selectedIndex.value, size)
                    drawLine(
                        color = color.copy(alpha = 0.35f),
                        start = Offset(current.x, inset),
                        end = Offset(current.x, bottom),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    if (values.size > 1) {
                        drawPath(
                            path = line,
                            color = color,
                            style = Stroke(width = 2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    if (values.size <= size.width / 10.dp.toPx()) {
                        for (i in values.indices) {
                            if (i == selectedIndex.value) continue
                            val center = position(i, size)
                            drawCircle(color, 3.dp.toPx(), center)
                            drawCircle(surface, 1.5.dp.toPx(), center)
                        }
                    }
                    // Selected-point emphasis: translucent halo + crisp ring + solid core.
                    drawCircle(color.copy(alpha = 0.22f), 10.dp.toPx(), current)
                    drawCircle(surface, 6.dp.toPx(), current)
                    drawCircle(color, 6.dp.toPx(), current, style = Stroke(width = 2.25.dp.toPx()))
                    drawCircle(color, 3.dp.toPx(), current)
                }
            })
    }
}

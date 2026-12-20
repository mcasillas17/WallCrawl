package wallcrawl.elopenmike.com.feature.progress

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element

class ProgressFormattingAndScaleTest {

    @Test
    fun narrowStrengthProgressionUsesPaddedRangeInsteadOfZeroBaseline() {
        val range = computeChartYAxisRange(listOf(180.0, 185.0, 190.0))
        assertThat(range.min).isGreaterThan(150.0)
        assertThat(range.min).isLessThan(180.0)
        assertThat(range.max).isGreaterThan(190.0)
        assertThat(range.mid).isWithin(0.0001).of((range.min + range.max) / 2.0)
    }

    @Test
    fun singlePositiveValueCentersBetweenPaddedBounds() {
        val loadRange = computeChartYAxisRange(listOf(185.0))
        assertThat(loadRange.min).isLessThan(185.0)
        assertThat(loadRange.max).isGreaterThan(185.0)
        assertThat(loadRange.mid).isWithin(0.0001).of(185.0)

        val repRange = computeChartYAxisRange(listOf(1.0), integerAxis = true)
        assertThat(repRange.min).isEqualTo(0.0)
        assertThat(repRange.mid).isEqualTo(1.0)
        assertThat(repRange.max).isEqualTo(2.0)
    }

    @Test
    fun zeroAndEmptySeriesProduceValidPositiveSpan() {
        listOf(
            computeChartYAxisRange(emptyList()),
            computeChartYAxisRange(listOf(0.0, 0.0)),
            computeChartYAxisRange(listOf(Double.NaN, Double.POSITIVE_INFINITY)),
            computeChartYAxisRange(listOf(0.0), integerAxis = true)
        ).forEach { range ->
            assertThat(range.min).isEqualTo(0.0)
            assertThat(range.max).isGreaterThan(0.0)
            assertThat(range.mid).isWithin(0.0001).of((range.min + range.max) / 2.0)
            assertThat(range.span).isGreaterThan(0.0)
        }
    }

    @Test
    fun rangeNearZeroNeverGoesNegativeForNonNegativeValues() {
        val range = computeChartYAxisRange(listOf(2.0, 10.0), integerAxis = true)
        assertThat(range.min).isAtLeast(0.0)
        assertThat(range.max).isAtLeast(10.0)
        assertThat(range.min % 1.0).isEqualTo(0.0)
        assertThat(range.max % 1.0).isEqualTo(0.0)
    }

    @Test
    fun friendlyTimeZoneAvoidsRawIanaRegionStrings() {
        assertThat(formatFriendlyTimeZone(ZoneOffset.UTC, Locale.ENGLISH)).isEqualTo("UTC")
        assertThat(formatFriendlyTimeZone(ZoneId.of("UTC"), Locale.ENGLISH)).isEqualTo("UTC")
        assertThat(formatFriendlyTimeZone(ZoneId.of("Etc/UTC"), Locale.ENGLISH)).isEqualTo("UTC")

        val pacificEn = formatFriendlyTimeZone(ZoneId.of("America/Los_Angeles"), Locale.ENGLISH)
        assertThat(pacificEn).doesNotContain("/")
        assertThat(pacificEn).doesNotContain("America/Los_Angeles")
        assertThat(pacificEn).isNotEmpty()

        val pacificEs = formatFriendlyTimeZone(
            ZoneId.of("America/Los_Angeles"),
            Locale.forLanguageTag("es-MX")
        )
        assertThat(pacificEs).doesNotContain("/")
        assertThat(pacificEs).doesNotContain("America/Los_Angeles")
        assertThat(pacificEs).isNotEmpty()
    }

    @Test
    fun searchNormalizationIsCaseAndDiacriticInsensitive() {
        val spanish = Locale.forLanguageTag("es-MX")
        assertThat(normalizeForSearch("Flexión de brazos", spanish))
            .contains(normalizeForSearch("flexion", spanish))
        assertThat(normalizeForSearch("  Bench Press ", Locale.ENGLISH))
            .contains(normalizeForSearch("bench", Locale.ENGLISH))
    }

    @Test
    fun progressAndExerciseHistoryResourcesMaintainEnglishSpanishParity() {
        listOf("progress_navigation.xml", "exercise_history.xml").forEach { fileName ->
            val enFile = File(RESOURCE_ROOT, "values/$fileName")
            val esFile = File(RESOURCE_ROOT, "values-es/$fileName")
            assertWithMessage(enFile.path).that(enFile.exists()).isTrue()
            assertWithMessage(esFile.path).that(esFile.exists()).isTrue()

            val enStrings = readTagMap(enFile, "string")
            val esStrings = readTagMap(esFile, "string")
            assertWithMessage("$fileName string keys").that(esStrings.keys).isEqualTo(enStrings.keys)

            enStrings.forEach { (key, enValue) ->
                val esValue = esStrings.getValue(key)
                assertWithMessage("$fileName:$key format args")
                    .that(formatArguments(esValue))
                    .isEqualTo(formatArguments(enValue))
                if (key != "history_chart_period_dates" && key != "history_chart_selected_point") {
                    assertWithMessage("$fileName:$key should be translated")
                        .that(esValue)
                        .isNotEqualTo(enValue)
                }
            }

            val enPlurals = readTagMap(enFile, "plurals")
            val esPlurals = readTagMap(esFile, "plurals")
            assertWithMessage("$fileName plural keys").that(esPlurals.keys).isEqualTo(enPlurals.keys)
        }
    }

    private fun formatArguments(value: String): Set<String> =
        Regex("""%\d+\$[sd]""").findAll(value).map { it.value }.toSet()

    private fun readTagMap(file: File, tag: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName(tag)
        return buildMap {
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as Element
                put(element.getAttribute("name"), element.textContent)
            }
        }
    }

    private companion object {
        val RESOURCE_ROOT: File = generateSequence(File(".").absoluteFile) { it.parentFile }
            .map { File(it, "app/src/main/res") }
            .firstOrNull(File::isDirectory)
            ?: File("src/main/res")
    }
}

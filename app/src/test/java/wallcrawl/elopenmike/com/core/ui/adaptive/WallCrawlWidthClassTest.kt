package wallcrawl.elopenmike.com.core.ui.adaptive

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class WallCrawlWidthClassTest {

    @Test
    fun widthsBelow600dpClassifyAsCompact() {
        listOf(0.dp, 320.dp, 360.dp, 412.dp, 599.dp, 599.9.dp).forEach { width ->
            val widthClass = WallCrawlWidthClass.fromWidth(width)
            assertThat(widthClass).isEqualTo(WallCrawlWidthClass.COMPACT)
            assertThat(widthClass.usesNavigationRail).isFalse()
            assertThat(widthClass.usesTwoPaneLayout).isFalse()
        }
        assertThat(WallCrawlWidthClass.fromWidthDp(599)).isEqualTo(WallCrawlWidthClass.COMPACT)
    }

    @Test
    fun widthsFrom600dpToBelow840dpClassifyAsMedium() {
        listOf(600.dp, 640.dp, 720.dp, 839.dp, 839.9.dp).forEach { width ->
            val widthClass = WallCrawlWidthClass.fromWidth(width)
            assertThat(widthClass).isEqualTo(WallCrawlWidthClass.MEDIUM)
            assertThat(widthClass.usesNavigationRail).isTrue()
            assertThat(widthClass.usesTwoPaneLayout).isTrue()
        }
        assertThat(WallCrawlWidthClass.fromWidthDp(600)).isEqualTo(WallCrawlWidthClass.MEDIUM)
        assertThat(WallCrawlWidthClass.fromWidthDp(839)).isEqualTo(WallCrawlWidthClass.MEDIUM)
    }

    @Test
    fun widthsAtOrAbove840dpClassifyAsExpanded() {
        listOf(840.dp, 900.dp, 1024.dp, 1280.dp).forEach { width ->
            val widthClass = WallCrawlWidthClass.fromWidth(width)
            assertThat(widthClass).isEqualTo(WallCrawlWidthClass.EXPANDED)
            assertThat(widthClass.usesNavigationRail).isTrue()
            assertThat(widthClass.usesTwoPaneLayout).isTrue()
        }
        assertThat(WallCrawlWidthClass.fromWidthDp(840)).isEqualTo(WallCrawlWidthClass.EXPANDED)
        assertThat(WallCrawlWidthClass.fromWidthDp(1200)).isEqualTo(WallCrawlWidthClass.EXPANDED)
    }
}

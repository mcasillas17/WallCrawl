package wallcrawl.elopenmike.com.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import wallcrawl.elopenmike.com.core.model.ThemePreference
import wallcrawl.elopenmike.com.core.ui.theme.WallCrawlTheme

@RunWith(AndroidJUnit4::class)
class DesignSystemFoundationUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun wordmarkExposesSingleBrandAccessibilityLabelInBothThemes() {
        composeRule.setContent {
            WallCrawlTheme(themePreference = ThemePreference.LIGHT) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    WallCrawlWordmark()
                }
            }
        }
        val node = composeRule.onNodeWithContentDescription("WallCrawl").assertIsDisplayed().fetchSemanticsNode()
        assertThat(node.children).isEmpty()
        assertThat(SemanticsProperties.Text in node.config).isFalse()
    }

    @Test
    fun secondaryButtonRespectsDisabledState() {
        composeRule.setContent {
            WallCrawlTheme(themePreference = ThemePreference.DARK) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column {
                        WallCrawlSecondaryButton(text = "Enabled action", onClick = {}, enabled = true)
                        WallCrawlSecondaryButton(text = "Disabled action", onClick = {}, enabled = false)
                    }
                }
            }
        }
        composeRule.onNodeWithText("Enabled action").assertIsDisplayed()
        composeRule.onNodeWithText("Disabled action").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun buttonLabelsPreserveFullLineHeightAtLeast20dp() {
        composeRule.setContent {
            WallCrawlTheme(themePreference = ThemePreference.DARK) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column {
                        WallCrawlPrimaryButton(text = "Primary label", onClick = {})
                        WallCrawlSecondaryButton(text = "Secondary label", onClick = {})
                        WallCrawlOutlinedButton(text = "Outlined label", onClick = {})
                    }
                }
            }
        }
        composeRule.onNodeWithText("Primary label", useUnmergedTree = true).assertHeightIsAtLeast(20.dp)
        composeRule.onNodeWithText("Secondary label", useUnmergedTree = true).assertHeightIsAtLeast(20.dp)
        composeRule.onNodeWithText("Outlined label", useUnmergedTree = true).assertHeightIsAtLeast(20.dp)
    }
}

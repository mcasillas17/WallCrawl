package wallcrawl.elopenmike.com.feature.today

import com.google.common.truth.Truth.assertThat
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Test
import org.w3c.dom.Element

class GuidedTrainResourcesParityTest {

    private val english = readStrings(ENGLISH_FILE)
    private val spanish = readStrings(SPANISH_FILE)

    @Test
    fun englishAndSpanishGuidedTrainResourcesHaveExactKeyAndFormatParity() {
        assertThat(english).isNotEmpty()
        assertThat(spanish.keys).isEqualTo(english.keys)
        english.forEach { (key, enValue) ->
            val esValue = spanish.getValue(key)
            assertThat(esValue).isNotEmpty()
            assertThat(formatPlaceholders(esValue)).isEqualTo(formatPlaceholders(enValue))
        }
    }

    private fun formatPlaceholders(value: String): List<String> =
        PLACEHOLDER.findAll(value).map { it.value }.toList()

    private fun readStrings(file: File): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        return buildMap {
            for (index in 0 until nodes.length) {
                val element = nodes.item(index) as Element
                put(element.getAttribute("name"), element.textContent)
            }
        }
    }

    private companion object {
        val PLACEHOLDER = Regex("""%\d+\$[a-zA-Z]""")
        val RESOURCE_ROOT: File = generateSequence(File(".").absoluteFile) { it.parentFile }
            .map { File(it, "app/src/main/res") }
            .firstOrNull(File::isDirectory)
            ?: File("src/main/res")
        val ENGLISH_FILE = File(RESOURCE_ROOT, "values/guided_train.xml")
        val SPANISH_FILE = File(RESOURCE_ROOT, "values-es/guided_train.xml")
    }
}

package ru.nya.nyeios

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Паритет RU/EN для ключей `teacher_search_*`: одинаковый набор ключей и плейсхолдеров. */
class TeacherSearchStringsParityTest {

    private val placeholderRegex = Regex("""%(\d+)\$[a-zA-Z]""")
    private val cyrillicRegex = Regex("""[\u0400-\u04FF]""")

    private fun stringsFile(path: String): File {
        val candidates = listOf(File(path), File("app/$path"), File("../app/$path"))
        return candidates.firstOrNull { it.isFile }
            ?: error("Cannot locate $path (cwd=${File("").absolutePath})")
    }

    private fun parseStrings(path: String): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val document = factory.newDocumentBuilder().parse(stringsFile(path))
        val result = LinkedHashMap<String, String>()
        val nodes = document.getElementsByTagName("string")
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as? Element ?: continue
            val name = element.getAttribute("name")
            if (name.isNotBlank()) result[name] = element.textContent.orEmpty()
        }
        return result
    }

    private fun placeholders(value: String): Set<String> =
        placeholderRegex.findAll(value).map { it.value }.toSet()

    private fun ruStrings() = parseStrings("src/main/res/values/strings.xml")
        .filterKeys { it.startsWith("teacher_search_") }

    private fun enStrings() = parseStrings("src/main/res/values-en/strings.xml")
        .filterKeys { it.startsWith("teacher_search_") }

    @Test
    fun teacherSearchKeysMatchBetweenLocales() {
        val ru = ruStrings()
        val en = enStrings()
        assertTrue("expected teacher_search_* keys, got ${ru.size}", ru.size >= 20)
        assertEquals(ru.keys, en.keys)
        ru.forEach { (key, value) ->
            assertEquals("placeholders differ for $key", placeholders(value), placeholders(en.getValue(key)))
            assertTrue("blank RU string: $key", value.isNotBlank())
        }
        val cyrillic = en.filterValues { cyrillicRegex.containsMatchIn(it) }
        assertTrue("Cyrillic in EN teacher_search_*: ${cyrillic.keys}", cyrillic.isEmpty())
    }
}

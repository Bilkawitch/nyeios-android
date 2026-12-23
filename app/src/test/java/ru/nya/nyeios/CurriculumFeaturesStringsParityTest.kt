package ru.nya.nyeios

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.w3c.dom.Element
import ru.nya.nyeios.data.curriculum.AssessmentKind
import ru.nya.nyeios.ui.common.upcomingAssessmentMessageRes
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Паритет ресурсов RU/EN для заметок БРС и плашек ближайших зачётов/экзаменов (AGENTS.md §12.4):
 * полный одинаковый набор ключей, одинаковый состав позиционных плейсхолдеров,
 * отсутствие кириллицы в английском файле (кроме самоназвания языка `language_ru_title`).
 * Также проверяет выбор строкового ресурса плашки для всех видов контроля и дней.
 */
class CurriculumFeaturesStringsParityTest {

    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale("ru"))
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    private val placeholderRegex = Regex("""%(\d+)\$[a-zA-Z]""")
    private val cyrillicRegex = Regex("""[\u0400-\u04FF]""")

    private fun stringsFile(path: String): File {
        val candidates = listOf(
            File(path),
            File("app/$path"),
            File("../app/$path")
        )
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
            if (name.isNotBlank()) {
                result[name] = element.textContent.orEmpty()
            }
        }
        return result
    }

    private fun placeholders(value: String): Set<String> =
        placeholderRegex.findAll(value).map { it.value }.toSet()

    private fun ruStrings(): Map<String, String> = parseStrings("src/main/res/values/strings.xml")
    private fun enStrings(): Map<String, String> = parseStrings("src/main/res/values-en/strings.xml")

    @Test
    fun allStringsKeysMatchBetweenLocales() {
        assertEquals(
            "string keys differ between RU and EN",
            ruStrings().keys,
            enStrings().keys
        )
    }

    @Test
    fun allPlaceholderSetsMatchBetweenLocales() {
        val ru = ruStrings()
        val en = enStrings()
        ru.forEach { (key, value) ->
            assertEquals(
                "placeholders differ for $key (RU=$value, EN=${en[key]})",
                placeholders(value),
                placeholders(en.getValue(key))
            )
        }
    }

    @Test
    fun englishStringsContainNoCyrillic() {
        val offenders = enStrings().filter { (key, value) ->
            key != "language_ru_title" && cyrillicRegex.containsMatchIn(value)
        }
        assertTrue("Cyrillic found in EN strings: ${offenders.keys}", offenders.isEmpty())
    }

    @Test
    fun russianStringsAreNotBlank() {
        val blank = ruStrings().filter { (_, value) -> value.isBlank() }
        assertTrue("blank RU strings: ${blank.keys}", blank.isEmpty())
    }

    @Test
    fun curriculumNotesAndUpcomingKeysExist() {
        val expected = listOf(
            "curriculum_notes_editor_title",
            "curriculum_notes_button_cd",
            "curriculum_upcoming_credit_today",
            "curriculum_upcoming_graded_credit_today",
            "curriculum_upcoming_exam_today",
            "curriculum_upcoming_credit_one",
            "curriculum_upcoming_graded_credit_one",
            "curriculum_upcoming_exam_one",
            "curriculum_upcoming_credit_few",
            "curriculum_upcoming_graded_credit_few",
            "curriculum_upcoming_exam_few",
            "curriculum_upcoming_credit_many",
            "curriculum_upcoming_graded_credit_many",
            "curriculum_upcoming_exam_many"
        )
        val ru = ruStrings()
        val missing = expected.filter { it !in ru }
        assertTrue("missing RU keys: $missing", missing.isEmpty())
    }

    @Test
    fun upcomingAssessmentMessageResToday() {
        assertEquals(R.string.curriculum_upcoming_credit_today, upcomingAssessmentMessageRes(AssessmentKind.CREDIT, 0))
        assertEquals(R.string.curriculum_upcoming_graded_credit_today, upcomingAssessmentMessageRes(AssessmentKind.GRADED_CREDIT, 0))
        assertEquals(R.string.curriculum_upcoming_exam_today, upcomingAssessmentMessageRes(AssessmentKind.EXAM, 0))
    }

    @Test
    fun upcomingAssessmentMessageResOneDay() {
        assertEquals(R.string.curriculum_upcoming_credit_one, upcomingAssessmentMessageRes(AssessmentKind.CREDIT, 1))
        assertEquals(R.string.curriculum_upcoming_graded_credit_one, upcomingAssessmentMessageRes(AssessmentKind.GRADED_CREDIT, 1))
        assertEquals(R.string.curriculum_upcoming_exam_one, upcomingAssessmentMessageRes(AssessmentKind.EXAM, 1))
    }

    @Test
    fun upcomingAssessmentMessageResFewDays() {
        for (days in listOf(2, 3, 4, 22, 24)) {
            assertEquals(R.string.curriculum_upcoming_credit_few, upcomingAssessmentMessageRes(AssessmentKind.CREDIT, days))
            assertEquals(R.string.curriculum_upcoming_graded_credit_few, upcomingAssessmentMessageRes(AssessmentKind.GRADED_CREDIT, days))
            assertEquals(R.string.curriculum_upcoming_exam_few, upcomingAssessmentMessageRes(AssessmentKind.EXAM, days))
        }
    }

    @Test
    fun upcomingAssessmentMessageResManyDays() {
        for (days in listOf(5, 6, 11, 12, 14, 20, 25)) {
            assertEquals(R.string.curriculum_upcoming_credit_many, upcomingAssessmentMessageRes(AssessmentKind.CREDIT, days))
            assertEquals(R.string.curriculum_upcoming_graded_credit_many, upcomingAssessmentMessageRes(AssessmentKind.GRADED_CREDIT, days))
            assertEquals(R.string.curriculum_upcoming_exam_many, upcomingAssessmentMessageRes(AssessmentKind.EXAM, days))
        }
    }

    @Test
    fun upcomingAssessmentMessageResEnglishUsesManyForAllDaysAboveOne() {
        val en = Locale.ENGLISH
        for (days in listOf(2, 3, 4, 21, 22, 24, 25)) {
            assertEquals(
                "EN credit plural for $days",
                R.string.curriculum_upcoming_credit_many,
                upcomingAssessmentMessageRes(AssessmentKind.CREDIT, days, en)
            )
            assertEquals(
                "EN graded credit plural for $days",
                R.string.curriculum_upcoming_graded_credit_many,
                upcomingAssessmentMessageRes(AssessmentKind.GRADED_CREDIT, days, en)
            )
            assertEquals(
                "EN exam plural for $days",
                R.string.curriculum_upcoming_exam_many,
                upcomingAssessmentMessageRes(AssessmentKind.EXAM, days, en)
            )
        }
        assertEquals(R.string.curriculum_upcoming_exam_one, upcomingAssessmentMessageRes(AssessmentKind.EXAM, 1, en))
        assertEquals(R.string.curriculum_upcoming_exam_today, upcomingAssessmentMessageRes(AssessmentKind.EXAM, 0, en))
    }
}

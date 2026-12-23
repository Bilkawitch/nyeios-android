package ru.nya.nyeios

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.data.notes.CurriculumNoteKey

class CurriculumNoteKeyTest {

    @Test
    fun canonicalSubject_normalizesCaseYoAndPunctuation() {
        assertEquals(
            "физическая_культура_и_спорт",
            CurriculumNoteKey.canonicalSubject("  Физическая   культура, и спорт! ")
        )
        assertEquals(
            "все_о_чете",
            CurriculumNoteKey.canonicalSubject("Всё о чёте")
        )
        assertEquals(
            "все_о_чете",
            CurriculumNoteKey.canonicalSubject("ВСЕ О ЧЕТЕ")
        )
        assertEquals(
            "пакеты_прикладных_программ_современного_учителя",
            CurriculumNoteKey.canonicalSubject("Пакеты прикладных программ (современного учителя)")
        )
        assertEquals(
            "алгебра_2_курс",
            CurriculumNoteKey.canonicalSubject("Алгебра 2 курс")
        )
        assertEquals(
            "abc_123",
            CurriculumNoteKey.canonicalSubject("...ABC---123___")
        )
        assertEquals("", CurriculumNoteKey.canonicalSubject("   ---!!!   "))
    }

    @Test
    fun buildKey_hasExpectedFormat() {
        val key = CurriculumNoteKey.buildKey(
            termNum = 2,
            subject = "Физика",
            controlCategory = CurriculumControlType.TEST
        )
        assertTrue(
            "Формат ключа: brs_<term>_<category>_<slug>_<hash>, получено: $key",
            Regex("""^brs_2_test_физика_[0-9a-f]{8}$""").matches(key)
        )
    }

    @Test
    fun buildKey_categoryIsLowercaseEnumName() {
        val graded = CurriculumNoteKey.buildKey(1, "Математика", CurriculumControlType.GRADED_TEST)
        val exam = CurriculumNoteKey.buildKey(1, "Математика", CurriculumControlType.EXAM)
        val other = CurriculumNoteKey.buildKey(1, "Математика", CurriculumControlType.OTHER)
        assertTrue(graded.startsWith("brs_1_graded_test_математика_"))
        assertTrue(exam.startsWith("brs_1_exam_математика_"))
        assertTrue(other.startsWith("brs_1_other_математика_"))
    }

    @Test
    fun buildKey_sameSubjectVariantsProduceSameKey() {
        val first = CurriculumNoteKey.buildKey(
            3,
            "Пакеты прикладных программ (современного учителя)",
            CurriculumControlType.EXAM
        )
        val second = CurriculumNoteKey.buildKey(
            3,
            "  ПАКЕТЫ ПРИКЛАДНЫХ ПРОГРАММ, СОВРЕМЕННОГО УЧИТЕЛЯ! ",
            CurriculumControlType.EXAM
        )
        assertEquals(first, second)
    }

    @Test
    fun buildKey_termNumAndCategorySeparateNotes() {
        val base = CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.EXAM)
        val otherTerm = CurriculumNoteKey.buildKey(3, "Физика", CurriculumControlType.EXAM)
        val otherCategory = CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.TEST)
        val otherSubject = CurriculumNoteKey.buildKey(2, "Химия", CurriculumControlType.EXAM)
        assertNotEquals(base, otherTerm)
        assertNotEquals(base, otherCategory)
        assertNotEquals(base, otherSubject)
    }

    @Test
    fun buildKey_longSubjectsWithSamePrefixDoNotCollide() {
        val sharedPrefix = "Очень длинное название дисциплины с абсолютно одинаковым началом "
        assertTrue("Префикс должен быть длиннее 48 символов", sharedPrefix.length > 48)
        val firstSubject = sharedPrefix + "вариант первый"
        val secondSubject = sharedPrefix + "вариант второй"

        val firstKey = CurriculumNoteKey.buildKey(1, firstSubject, CurriculumControlType.OTHER)
        val secondKey = CurriculumNoteKey.buildKey(1, secondSubject, CurriculumControlType.OTHER)

        assertNotEquals(firstKey, secondKey)
        // Первые 48 символов slug совпадают, различие — в хеш-суффиксе.
        val firstSlug = CurriculumNoteKey.canonicalSubject(firstSubject)
        val secondSlug = CurriculumNoteKey.canonicalSubject(secondSubject)
        assertEquals(firstSlug.take(48), secondSlug.take(48))
    }

    @Test
    fun buildKey_longSubjectDeterministicAcrossVariants() {
        val longSubject = "Теория и методика преподавания иностранного языка в общеобразовательной организации"
        val first = CurriculumNoteKey.buildKey(4, longSubject, CurriculumControlType.EXAM)
        val second = CurriculumNoteKey.buildKey(
            4,
            "  теория и методика преподавания иностранного языка, в общеобразовательной организации ",
            CurriculumControlType.EXAM
        )
        assertEquals(first, second)
        assertTrue(first.length < 100)
    }

    @Test
    fun buildKey_blankSubjectIsDeterministicAndNonCrashing() {
        val first = CurriculumNoteKey.buildKey(0, "", CurriculumControlType.OTHER)
        val second = CurriculumNoteKey.buildKey(0, "   ", CurriculumControlType.OTHER)
        assertEquals(first, second)
        assertTrue(first.startsWith("brs_0_other__"))
    }
}

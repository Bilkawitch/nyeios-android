package ru.nya.nyeios

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.data.model.CurriculumScoreRules
import ru.nya.nyeios.data.model.CurriculumSubject

/**
 * JVM-проверки правил отображения «N\M» в БРС: нынешний балл — по приоритету
 * UI (finalRating -> currentScore -> currentRating -> termRating), нужный балл —
 * порог целевой оценки (зачёт: 51; экзамен/диф. зачёт: 51 для «3», 68 для «4»).
 */
class CurriculumScoreRulesTest {

    private fun subject(
        category: CurriculumControlType = CurriculumControlType.EXAM,
        currentScore: String = "",
        currentRating: String = "",
        termRating: String = "",
        finalRating: String = "",
        examScore: String = ""
    ) = CurriculumSubject(
        subject = "Предмет",
        controlType = "Контроль",
        controlCategory = category,
        currentScore = currentScore,
        currentRating = currentRating,
        termRating = termRating,
        examScore = examScore,
        finalRating = finalRating
    )

    // --- normalizeTargetGrade -------------------------------------------------

    @Test
    fun normalizeTargetGradeKeepsThreeAndFour() {
        assertEquals(3, CurriculumScoreRules.normalizeTargetGrade(3))
        assertEquals(4, CurriculumScoreRules.normalizeTargetGrade(4))
    }

    @Test
    fun normalizeTargetGradeFallsBackToFour() {
        assertEquals(4, CurriculumScoreRules.normalizeTargetGrade(0))
        assertEquals(4, CurriculumScoreRules.normalizeTargetGrade(5))
        assertEquals(4, CurriculumScoreRules.normalizeTargetGrade(-1))
    }

    // --- targetScore ----------------------------------------------------------

    @Test
    fun testAlwaysNeeds51RegardlessOfTargetGrade() {
        assertEquals(51, CurriculumScoreRules.targetScore(CurriculumControlType.TEST, 3))
        assertEquals(51, CurriculumScoreRules.targetScore(CurriculumControlType.TEST, 4))
    }

    @Test
    fun examNeeds51ForThreeAnd68ForFour() {
        assertEquals(51, CurriculumScoreRules.targetScore(CurriculumControlType.EXAM, 3))
        assertEquals(68, CurriculumScoreRules.targetScore(CurriculumControlType.EXAM, 4))
    }

    @Test
    fun gradedTestNeeds51ForThreeAnd68ForFour() {
        assertEquals(51, CurriculumScoreRules.targetScore(CurriculumControlType.GRADED_TEST, 3))
        assertEquals(68, CurriculumScoreRules.targetScore(CurriculumControlType.GRADED_TEST, 4))
    }

    @Test
    fun courseworkAndOtherHaveNoTarget() {
        assertNull(CurriculumScoreRules.targetScore(CurriculumControlType.COURSEWORK, 4))
        assertNull(CurriculumScoreRules.targetScore(CurriculumControlType.COURSEWORK, 3))
        assertNull(CurriculumScoreRules.targetScore(CurriculumControlType.OTHER, 4))
    }

    @Test
    fun invalidTargetGradeUsesFourThresholdForExam() {
        assertEquals(68, CurriculumScoreRules.targetScore(CurriculumControlType.EXAM, 5))
    }

    // --- targetScoreFor -------------------------------------------------------

    @Test
    fun targetScoreForExamSubject() {
        assertEquals(68, CurriculumScoreRules.targetScoreFor(subject(), 4))
        assertEquals(51, CurriculumScoreRules.targetScoreFor(subject(category = CurriculumControlType.TEST), 4))
        assertNull(CurriculumScoreRules.targetScoreFor(subject(category = CurriculumControlType.COURSEWORK), 4))
    }

    // --- primaryScore ---------------------------------------------------------

    @Test
    fun primaryScorePrefersFinalRating() {
        assertEquals(
            "85",
            CurriculumScoreRules.primaryScore(subject(finalRating = "85", currentScore = "40"))
        )
    }

    @Test
    fun primaryScoreFallsBackInUiPriority() {
        assertEquals("40", CurriculumScoreRules.primaryScore(subject(currentScore = "40", currentRating = "50")))
        assertEquals("50", CurriculumScoreRules.primaryScore(subject(currentRating = "50", termRating = "70")))
        assertEquals("70", CurriculumScoreRules.primaryScore(subject(termRating = "70")))
    }

    @Test
    fun primaryScoreSkipsBlankAndZero() {
        assertEquals(
            "44",
            CurriculumScoreRules.primaryScore(
                subject(finalRating = "", currentScore = "0", currentRating = " 44 ", termRating = "70")
            )?.trim()
        )
    }

    @Test
    fun primaryScoreNullWhenNothingPresent() {
        assertNull(CurriculumScoreRules.primaryScore(subject()))
        assertNull(CurriculumScoreRules.primaryScore(subject(currentScore = "0", termRating = "0")))
    }
}

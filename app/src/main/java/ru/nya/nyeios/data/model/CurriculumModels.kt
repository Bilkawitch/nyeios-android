package ru.nya.nyeios.data.model

enum class CurriculumControlType(val title: String) {
    @com.google.gson.annotations.SerializedName("EXAM") EXAM("Экзамен"),
    @com.google.gson.annotations.SerializedName("GRADED_TEST") GRADED_TEST("Диф. зачёт"),
    @com.google.gson.annotations.SerializedName("TEST") TEST("Зачёт"),
    @com.google.gson.annotations.SerializedName("COURSEWORK") COURSEWORK("Курсовая"),
    @com.google.gson.annotations.SerializedName("OTHER") OTHER("Контроль")
}

data class CurriculumSubject(
    val subject: String,
    val controlType: String,
    val controlCategory: CurriculumControlType = CurriculumControlType.OTHER,
    val hours: String = "",
    val zet: String = "",
    val currentScore: String = "",
    val currentRating: String = "",
    val termRating: String = "",
    val examScore: String = "",
    val finalRating: String = "",
    val grade: String = ""
)

/**
 * Правила отображения баллов БРС («N\M»): нынешний балл и нужный для целевой оценки.
 *
 * Нынешний балл повторяет приоритет UI: finalRating -> currentScore -> currentRating
 * -> termRating, пустые и «0» считаются отсутствием. Нужный балл: зачёт — всегда 51
 * («Зачтено»); экзамен и диф. зачёт — 51 для целевой «3», 68 для «4». Прочие типы
 * контроля целевой системы не имеют и отображаются как раньше ([targetScore] = null).
 */
object CurriculumScoreRules {

    const val TARGET_GRADE_GOOD = 3
    const val TARGET_GRADE_GREAT = 4
    const val DEFAULT_TARGET_GRADE = TARGET_GRADE_GREAT
    const val TARGET_SCORE_PASS = 51
    const val TARGET_SCORE_GOOD = 51
    const val TARGET_SCORE_GREAT = 68

    /** Допустимые цели — только «3» и «4»; всё остальное откатывается к «4». */
    fun normalizeTargetGrade(value: Int): Int =
        if (value == TARGET_GRADE_GOOD) TARGET_GRADE_GOOD else TARGET_GRADE_GREAT

    /** Нынешний балл предмета по приоритету UI; null — балла ещё нет ни в одном поле. */
    fun primaryScore(subject: CurriculumSubject): String? = listOf(
        subject.finalRating,
        subject.currentScore,
        subject.currentRating,
        subject.termRating
    ).firstOrNull { it.isNotBlank() && it.trim() != "0" }

    /** Нужный балл для получения целевой оценки; null — целевой системы нет. */
    fun targetScore(controlCategory: CurriculumControlType, targetGrade: Int): Int? =
        when (controlCategory) {
            CurriculumControlType.TEST -> TARGET_SCORE_PASS
            CurriculumControlType.EXAM,
            CurriculumControlType.GRADED_TEST ->
                if (normalizeTargetGrade(targetGrade) == TARGET_GRADE_GOOD) {
                    TARGET_SCORE_GOOD
                } else {
                    TARGET_SCORE_GREAT
                }

            CurriculumControlType.COURSEWORK,
            CurriculumControlType.OTHER -> null
        }

    fun targetScoreFor(subject: CurriculumSubject, targetGrade: Int): Int? =
        targetScore(subject.controlCategory, targetGrade)
}

data class CurriculumTerm(
    val termNum: Int,
    val termTitle: String,
    val isOpened: Boolean = false,
    val isCurrent: Boolean = false,
    val subjects: List<CurriculumSubject> = emptyList()
)

sealed interface CurriculumUiState {
    data object Loading : CurriculumUiState
    data object NotLoggedIn : CurriculumUiState
    data class Success(
        val terms: List<CurriculumTerm>,
        val selectedTermNum: Int,
        val isRefreshing: Boolean = false
    ) : CurriculumUiState
    data class Error(
        val message: String,
        val cachedTerms: List<CurriculumTerm>? = null
    ) : CurriculumUiState
}

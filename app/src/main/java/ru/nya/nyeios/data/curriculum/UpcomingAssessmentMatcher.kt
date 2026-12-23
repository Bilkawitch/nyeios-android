package ru.nya.nyeios.data.curriculum

import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.data.model.CurriculumSubject
import ru.nya.nyeios.data.model.CurriculumTerm
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.WeekSchedule
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class AssessmentKind {
    CREDIT,        // Зачёт
    GRADED_CREDIT, // Зачёт с оценкой / Диф. зачёт
    EXAM           // Экзамен
}

data class UpcomingAssessment(
    val kind: AssessmentKind,
    val daysUntil: Int,      // 0 = сегодня, 1..6 = через N дней на этой неделе
    val dateDisplay: String, // "dd.MM", например "25.12"
    val date: LocalDate
)

/**
 * Чистый матчер зачётов/экзаменов текущей недели для предметов БРС.
 * Не зависит от Android: работает по расписанию недели 0, выбранному семестру БРС и дате.
 */
object UpcomingAssessmentMatcher {

    private val DATE_DISPLAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM", Locale.ROOT)
    private val FULL_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)
    private val DAY_MONTH_REGEX = Regex("""(\d{1,2})\.(\d{1,2})""")

    private val MOSCOW_ZONE: ZoneId = try {
        ZoneId.of("Europe/Moscow")
    } catch (_: Exception) {
        ZoneId.systemDefault()
    }

    fun matchForTerm(
        term: CurriculumTerm,
        allTerms: List<CurriculumTerm>,
        currentWeek: WeekSchedule?,
        today: LocalDate = LocalDate.now(MOSCOW_ZONE)
    ): Map<Pair<String, String>, UpcomingAssessment> {
        if (currentWeek == null) return emptyMap()

        // 1. Подсветка только для актуального (текущего) семестра.
        val targetTermNum = allTerms.firstOrNull { it.isCurrent }?.termNum
            ?: allTerms.lastOrNull { it.isOpened }?.termNum
            ?: allTerms.lastOrNull()?.termNum
            ?: return emptyMap()
        if (term.termNum != targetTermNum) return emptyMap()

        // 2. Границы текущей календарной недели относительно today.
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)

        val weekStart = parseStartDate(currentWeek.startDate)

        // 3. Группируем предметы БРС по нормализованному названию, исключая курсовые.
        val subjectsByNorm = term.subjects
            .filter { it.controlCategory != CurriculumControlType.COURSEWORK }
            .groupBy { normalizeSubjectName(it.subject) }

        val result = mutableMapOf<Pair<String, String>, UpcomingAssessment>()

        for (day in currentWeek.days) {
            val dayDate = resolveDayDate(day, weekStart, monday) ?: continue
            if (dayDate < monday || dayDate > sunday) continue
            val daysUntil = ChronoUnit.DAYS.between(today, dayDate).toInt()
            if (daysUntil < 0) continue

            for (lesson in day.lessons) {
                val match = matchLesson(lesson, subjectsByNorm) ?: continue
                val (subject, kind) = match
                val key = Pair(subject.subject, subject.controlType)
                val assessment = UpcomingAssessment(
                    kind = kind,
                    daysUntil = daysUntil,
                    dateDisplay = dayDate.format(DATE_DISPLAY_FORMATTER),
                    date = dayDate
                )
                val existing = result[key]
                if (existing == null || assessment.daysUntil < existing.daysUntil) {
                    result[key] = assessment
                }
            }
        }

        return result
    }

    private fun matchLesson(
        lesson: LessonItem,
        subjectsByNorm: Map<String, List<CurriculumSubject>>
    ): Pair<CurriculumSubject, AssessmentKind>? {
        val normSubject = normalizeSubjectName(lesson.subject)
        if (normSubject.isEmpty()) return null
        val candidates = subjectsByNorm[normSubject] ?: return null
        if (candidates.isEmpty()) return null

        val raw = (lesson.rawType as String?).orEmpty()
        val normRaw = raw.lowercase(Locale.ROOT).replace('ё', 'е').trim()

        if (normRaw.isNotEmpty()) {
            val hasSpecial = normRaw.contains("экз") || normRaw.contains("зач") || normRaw.contains("диф")
            val isGenericControl = normRaw.contains("контр") ||
                normRaw.contains("конс") ||
                normRaw.contains("коллок") ||
                normRaw.contains("тест") ||
                normRaw.contains("кср")
            if (isGenericControl && !hasSpecial) return null

            var kind = when {
                normRaw.contains("экз") -> AssessmentKind.EXAM
                normRaw.contains("диф") || normRaw.contains("с оценк") -> AssessmentKind.GRADED_CREDIT
                normRaw.contains("зач") -> AssessmentKind.CREDIT
                else -> return null
            }

            val subject = pickSubject(candidates, kind) ?: return null
            if (kind == AssessmentKind.CREDIT && subject.controlCategory == CurriculumControlType.GRADED_TEST) {
                kind = AssessmentKind.GRADED_CREDIT
            }
            return subject to kind
        }

        // Legacy-кэш расписания до обновления: rawType пуст.
        if (lesson.type != LessonType.EXAM) return null

        val subject = when {
            candidates.size == 1 -> candidates[0]
            else -> candidates.firstOrNull { it.controlCategory == CurriculumControlType.EXAM }
                ?: candidates.firstOrNull {
                    it.controlCategory == CurriculumControlType.GRADED_TEST ||
                        it.controlCategory == CurriculumControlType.TEST
                }
        } ?: return null

        val kind = when (subject.controlCategory) {
            CurriculumControlType.EXAM -> AssessmentKind.EXAM
            CurriculumControlType.GRADED_TEST -> AssessmentKind.GRADED_CREDIT
            CurriculumControlType.TEST -> AssessmentKind.CREDIT
            CurriculumControlType.COURSEWORK,
            CurriculumControlType.OTHER -> null
        } ?: return null

        return subject to kind
    }

    private fun pickSubject(
        candidates: List<CurriculumSubject>,
        kind: AssessmentKind
    ): CurriculumSubject? {
        if (candidates.size == 1) return candidates[0]
        return when (kind) {
            AssessmentKind.EXAM ->
                candidates.firstOrNull { it.controlCategory == CurriculumControlType.EXAM }
            AssessmentKind.CREDIT,
            AssessmentKind.GRADED_CREDIT ->
                candidates.firstOrNull {
                    it.controlCategory == CurriculumControlType.TEST ||
                        it.controlCategory == CurriculumControlType.GRADED_TEST
                }
        }
    }

    private fun parseStartDate(raw: String): LocalDate? {
        if (raw.isBlank()) return null
        return try {
            LocalDate.parse(raw.trim(), FULL_DATE_FORMATTER)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Определяет точную дату дня расписания.
     * При наличии startDate недели ищет совпадение dd.MM среди 7 дат [weekStart .. weekStart+6]
     * (корректно переносит переход года), иначе — среди дней текущей недели [monday .. sunday].
     */
    private fun resolveDayDate(day: DaySchedule, weekStart: LocalDate?, monday: LocalDate): LocalDate? {
        val source = day.dateString.ifEmpty { day.dayTitle }
        val match = DAY_MONTH_REGEX.find(source) ?: return null
        val dayOfMonth = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null

        val base = weekStart ?: monday
        for (i in 0..6) {
            val candidate = base.plusDays(i.toLong())
            if (candidate.dayOfMonth == dayOfMonth && candidate.monthValue == month) {
                return candidate
            }
        }
        return null
    }

    private fun normalizeSubjectName(raw: String): String {
        val sb = StringBuilder()
        for (ch in raw.lowercase(Locale.ROOT)) {
            when (ch) {
                'ё' -> sb.append('е')
                '«', '»', '"', '„', '“', '”', '\'', '’', '‘' -> {}
                '–', '—', '−' -> sb.append('-')
                else -> sb.append(ch)
            }
        }
        return sb.toString().replace(Regex("""\s+"""), " ").trim()
    }
}

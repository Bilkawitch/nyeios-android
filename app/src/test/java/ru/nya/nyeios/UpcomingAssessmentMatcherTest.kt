package ru.nya.nyeios

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.curriculum.AssessmentKind
import ru.nya.nyeios.data.curriculum.UpcomingAssessmentMatcher
import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.data.model.CurriculumSubject
import ru.nya.nyeios.data.model.CurriculumTerm
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.WeekSchedule
import java.time.LocalDate

class UpcomingAssessmentMatcherTest {

    private fun subject(
        name: String,
        control: String,
        category: CurriculumControlType
    ) = CurriculumSubject(
        subject = name,
        controlType = control,
        controlCategory = category
    )

    private fun curriculumTerm(
        num: Int = 8,
        subjects: List<CurriculumSubject>,
        isCurrent: Boolean = true,
        isOpened: Boolean = true
    ) = CurriculumTerm(
        termNum = num,
        termTitle = "$num семестр",
        isOpened = isOpened,
        isCurrent = isCurrent,
        subjects = subjects
    )

    private fun lesson(
        subject: String,
        rawType: String = "",
        type: LessonType = LessonType.OTHER
    ) = LessonItem(
        time = "08:30 - 10:00",
        lessonNumber = "1",
        subject = subject,
        room = "101",
        teacher = "Иванов И.И.",
        type = type,
        rawType = rawType
    )

    private fun day(date: String, lessons: List<LessonItem>) = DaySchedule(
        dayTitle = "День $date",
        dayName = "Пн",
        dateString = date,
        lessons = lessons
    )

    private fun week(
        startDate: String = "21.12.2026",
        endDate: String = "27.12.2026",
        days: List<DaySchedule>
    ) = WeekSchedule(
        weekTitle = "Неделя",
        group = "23АН-о-41",
        startDate = startDate,
        endDate = endDate,
        offsetWeeks = 0,
        days = days
    )

    private val today = LocalDate.of(2026, 12, 23) // среда, неделя 21.12–27.12.2026

    @Test
    fun testFutureDayWithinWeekHighlighted() {
        val examSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val term = curriculumTerm(subjects = listOf(examSubject))
        val schedule = week(days = listOf(day("25.12", listOf(lesson("Математика", "Экзамен")))))

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        val assessment = result[Pair("Математика", "Экзамен")]
        assertTrue(assessment != null)
        assertEquals(AssessmentKind.EXAM, assessment!!.kind)
        assertEquals(2, assessment.daysUntil)
        assertEquals("25.12", assessment.dateDisplay)
        assertEquals(LocalDate.of(2026, 12, 25), assessment.date)
    }

    @Test
    fun testTodayHighlighted() {
        val testSubject = subject("Философия", "Зачёт", CurriculumControlType.TEST)
        val term = curriculumTerm(subjects = listOf(testSubject))
        val schedule = week(days = listOf(day("23.12", listOf(lesson("Философия", "Зачёт")))))

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        val assessment = result[Pair("Философия", "Зачёт")]
        assertTrue(assessment != null)
        assertEquals(AssessmentKind.CREDIT, assessment!!.kind)
        assertEquals(0, assessment.daysUntil)
        assertEquals("23.12", assessment.dateDisplay)
        assertEquals(LocalDate.of(2026, 12, 23), assessment.date)
    }

    @Test
    fun testPastDayOfCurrentWeekNotHighlighted() {
        val examSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val term = curriculumTerm(subjects = listOf(examSubject))
        val schedule = week(days = listOf(day("21.12", listOf(lesson("Математика", "Экзамен")))))

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        assertTrue(result.isEmpty())
    }

    @Test
    fun testControlWorkNotHighlighted() {
        val examSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val term = curriculumTerm(subjects = listOf(examSubject))
        val schedule = week(
            days = listOf(
                day(
                    "25.12",
                    listOf(
                        lesson("Математика", "Контрольная"),
                        lesson("Математика", "Консультация"),
                        lesson("Математика", "КСР")
                    )
                )
            )
        )

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        assertTrue(result.isEmpty())
    }

    @Test
    fun testCreditWithYoHighlighted() {
        val testSubject = subject("Физика", "Зачёт", CurriculumControlType.TEST)
        val term = curriculumTerm(subjects = listOf(testSubject))
        val schedule = week(days = listOf(day("24.12", listOf(lesson("Физика", "Зачёт")))))

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        val assessment = result[Pair("Физика", "Зачёт")]
        assertTrue(assessment != null)
        assertEquals(AssessmentKind.CREDIT, assessment!!.kind)
        assertEquals(1, assessment.daysUntil)
    }

    @Test
    fun testGradedCreditWithYoAndDiffCreditHighlighted() {
        val gradedSubject = subject("Педагогика", "Зачёт с оценкой", CurriculumControlType.GRADED_TEST)
        val diffSubject = subject("Практика", "Диф. зачёт", CurriculumControlType.GRADED_TEST)
        val term = curriculumTerm(subjects = listOf(gradedSubject, diffSubject))
        val schedule = week(
            days = listOf(
                day(
                    "25.12",
                    listOf(
                        lesson("Педагогика", "Зачёт с оценкой"),
                        lesson("Практика", "Диф. зачёт")
                    )
                )
            )
        )

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        assertEquals(AssessmentKind.GRADED_CREDIT, result[Pair("Педагогика", "Зачёт с оценкой")]?.kind)
        assertEquals(AssessmentKind.GRADED_CREDIT, result[Pair("Практика", "Диф. зачёт")]?.kind)
    }

    @Test
    fun testSchedulePlainCreditPromotedToGradedWhenCurriculumIsGraded() {
        val gradedSubject = subject("Педагогика", "Зачёт с оценкой", CurriculumControlType.GRADED_TEST)
        val term = curriculumTerm(subjects = listOf(gradedSubject))
        val schedule = week(days = listOf(day("25.12", listOf(lesson("Педагогика", "Зачет")))))

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        val assessment = result[Pair("Педагогика", "Зачёт с оценкой")]
        assertTrue(assessment != null)
        assertEquals(AssessmentKind.GRADED_CREDIT, assessment!!.kind)
    }

    @Test
    fun testExamHighlighted() {
        val examSubject = subject("История", "Экзамен", CurriculumControlType.EXAM)
        val term = curriculumTerm(subjects = listOf(examSubject))
        val schedule = week(days = listOf(day("26.12", listOf(lesson("История", "Экзамен")))))

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        val assessment = result[Pair("История", "Экзамен")]
        assertTrue(assessment != null)
        assertEquals(AssessmentKind.EXAM, assessment!!.kind)
        assertEquals(3, assessment.daysUntil)
    }

    @Test
    fun testYearTransitionWeekResolvedCorrectly() {
        val todayDec30 = LocalDate.of(2026, 12, 30) // среда, неделя 28.12.2026–03.01.2027
        val examSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val term = curriculumTerm(subjects = listOf(examSubject))
        val schedule = week(
            startDate = "28.12.2026",
            endDate = "03.01.2027",
            days = listOf(
                day("29.12", listOf(lesson("Математика", "Экзамен"))),
                day("02.01", listOf(lesson("Математика", "Экзамен")))
            )
        )

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, todayDec30)

        val assessment = result[Pair("Математика", "Экзамен")]
        assertTrue(assessment != null)
        assertEquals(3, assessment!!.daysUntil)
        assertEquals("02.01", assessment.dateDisplay)
        assertEquals(LocalDate.of(2027, 1, 2), assessment.date)
    }

    @Test
    fun testNonCurrentTermIgnored() {
        val oldSubject = subject("Иностранный язык", "Экзамен", CurriculumControlType.EXAM)
        val currentSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val oldTerm = curriculumTerm(num = 7, subjects = listOf(oldSubject), isCurrent = false, isOpened = false)
        val currentTerm = curriculumTerm(num = 8, subjects = listOf(currentSubject), isCurrent = true, isOpened = true)
        val allTerms = listOf(currentTerm, oldTerm)
        val schedule = week(
            days = listOf(
                day(
                    "25.12",
                    listOf(
                        lesson("Иностранный язык", "Экзамен"),
                        lesson("Математика", "Экзамен")
                    )
                )
            )
        )

        val oldResult = UpcomingAssessmentMatcher.matchForTerm(oldTerm, allTerms, schedule, today)
        val currentResult = UpcomingAssessmentMatcher.matchForTerm(currentTerm, allTerms, schedule, today)

        assertTrue(oldResult.isEmpty())
        assertEquals(1, currentResult.size)
        assertTrue(currentResult.containsKey(Pair("Математика", "Экзамен")))
    }

    @Test
    fun testStaleCacheFromAnotherWeekIgnored() {
        val examSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val term = curriculumTerm(subjects = listOf(examSubject))

        val pastWeek = week(
            startDate = "14.12.2026",
            endDate = "20.12.2026",
            days = listOf(day("18.12", listOf(lesson("Математика", "Экзамен"))))
        )
        val nextWeek = week(
            startDate = "28.12.2026",
            endDate = "03.01.2027",
            days = listOf(day("30.12", listOf(lesson("Математика", "Экзамен"))))
        )

        assertTrue(UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), pastWeek, today).isEmpty())
        assertTrue(UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), nextWeek, today).isEmpty())
    }

    @Test
    fun testLegacyCacheWithEmptyRawTypeInferredFromCurriculum() {
        val examSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val gradedSubject = subject("Педагогика", "Зачёт с оценкой", CurriculumControlType.GRADED_TEST)
        val testSubject = subject("Философия", "Зачёт", CurriculumControlType.TEST)
        val coursework = subject("Курсовая работа", "Курсовая", CurriculumControlType.COURSEWORK)
        val term = curriculumTerm(subjects = listOf(examSubject, gradedSubject, testSubject, coursework))

        val schedule = week(
            days = listOf(
                day(
                    "25.12",
                    listOf(
                        lesson("Математика", rawType = "", type = LessonType.EXAM),
                        lesson("Педагогика", rawType = "", type = LessonType.EXAM),
                        lesson("Философия", rawType = "", type = LessonType.EXAM),
                        lesson("Курсовая работа", rawType = "", type = LessonType.EXAM),
                        lesson("Математика", rawType = "", type = LessonType.LECTURE)
                    )
                )
            )
        )

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        assertEquals(AssessmentKind.EXAM, result[Pair("Математика", "Экзамен")]?.kind)
        assertEquals(AssessmentKind.GRADED_CREDIT, result[Pair("Педагогика", "Зачёт с оценкой")]?.kind)
        assertEquals(AssessmentKind.CREDIT, result[Pair("Философия", "Зачёт")]?.kind)
        assertTrue(result.keys.none { it.second == "Курсовая" })
    }

    @Test
    fun testMultipleSlotsChooseNearest() {
        val examSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val term = curriculumTerm(subjects = listOf(examSubject))
        val schedule = week(
            days = listOf(
                day("25.12", listOf(lesson("Математика", "Экзамен"))),
                day("24.12", listOf(lesson("Математика", "Экзамен")))
            )
        )

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        val assessment = result[Pair("Математика", "Экзамен")]
        assertTrue(assessment != null)
        assertEquals(1, assessment!!.daysUntil)
        assertEquals("24.12", assessment.dateDisplay)
    }

    @Test
    fun testTwoCurriculumRowsSeparatedByKind() {
        val examRow = subject("Иностранный язык", "Экзамен", CurriculumControlType.EXAM)
        val creditRow = subject("Иностранный язык", "Зачёт", CurriculumControlType.TEST)
        val term = curriculumTerm(subjects = listOf(examRow, creditRow))
        val schedule = week(
            days = listOf(
                day(
                    "25.12",
                    listOf(
                        lesson("Иностранный язык", "Экзамен"),
                        lesson("Иностранный язык", "Зачёт")
                    )
                )
            )
        )

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        assertEquals(AssessmentKind.EXAM, result[Pair("Иностранный язык", "Экзамен")]?.kind)
        assertEquals(AssessmentKind.CREDIT, result[Pair("Иностранный язык", "Зачёт")]?.kind)
        assertEquals(2, result.size)
    }

    @Test
    fun testSubjectNameNormalizationQuotesAndDashes() {
        val quoted = subject("«Иностранный язык»", "Зачёт", CurriculumControlType.TEST)
        val dashed = subject("История — России", "Экзамен", CurriculumControlType.EXAM)
        val term = curriculumTerm(subjects = listOf(quoted, dashed))
        val schedule = week(
            days = listOf(
                day(
                    "25.12",
                    listOf(
                        lesson("Иностранный язык", "Зачёт"),
                        lesson("История - России", "Экзамен")
                    )
                )
            )
        )

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), schedule, today)

        assertTrue(result.containsKey(Pair("«Иностранный язык»", "Зачёт")))
        assertTrue(result.containsKey(Pair("История — России", "Экзамен")))
    }

    @Test
    fun testNullWeekReturnsEmpty() {
        val term = curriculumTerm(subjects = listOf(subject("Математика", "Экзамен", CurriculumControlType.EXAM)))

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), null, today)

        assertTrue(result.isEmpty())
    }

    @Test
    fun testLegacyGsonCacheWithoutRawTypeMatchesExamAndControlCategory() {
        val legacyJson = """
            {
              "weekTitle": "Неделя",
              "group": "23АН-о-41",
              "startDate": "21.12.2026",
              "endDate": "27.12.2026",
              "offsetWeeks": 0,
              "days": [
                {
                  "dayTitle": "Пятница 25.12",
                  "dayName": "Пт",
                  "dateString": "25.12.2026",
                  "lessons": [
                    {
                      "time": "08:30 - 10:00",
                      "lessonNumber": "1",
                      "subject": "Математика",
                      "room": "101",
                      "teacher": "Иванов И.И.",
                      "type": "EXAM"
                    },
                    {
                      "time": "10:15 - 11:45",
                      "lessonNumber": "2",
                      "subject": "Педагогика",
                      "room": "202",
                      "teacher": "Петров П.П.",
                      "type": "EXAM"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = Gson().fromJson(legacyJson, WeekSchedule::class.java)
        val examSubject = subject("Математика", "Экзамен", CurriculumControlType.EXAM)
        val gradedSubject = subject("Педагогика", "Зачёт с оценкой", CurriculumControlType.GRADED_TEST)
        val term = curriculumTerm(subjects = listOf(examSubject, gradedSubject))

        val result = UpcomingAssessmentMatcher.matchForTerm(term, listOf(term), parsed, today)

        val exam = result[Pair("Математика", "Экзамен")]
        assertTrue(exam != null)
        assertEquals(AssessmentKind.EXAM, exam!!.kind)
        assertEquals(2, exam.daysUntil)
        assertEquals("25.12", exam.dateDisplay)

        val graded = result[Pair("Педагогика", "Зачёт с оценкой")]
        assertTrue(graded != null)
        assertEquals(AssessmentKind.GRADED_CREDIT, graded!!.kind)
        assertEquals(2, graded.daysUntil)
    }
}

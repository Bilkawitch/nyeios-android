package ru.nya.nyeios.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ru.nya.nyeios.R
import ru.nya.nyeios.data.curriculum.AssessmentKind
import ru.nya.nyeios.data.curriculum.UpcomingAssessment
import ru.nya.nyeios.data.floormap.FloorLevel
import ru.nya.nyeios.data.floormap.RoomType
import ru.nya.nyeios.data.floormap.RoomWing
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.GroupShortName
import ru.nya.nyeios.data.model.FlowWeekState
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonScope
import ru.nya.nyeios.data.model.LessonScopeParser
import ru.nya.nyeios.data.model.LessonScopeResolver
import java.util.Locale

/**
 * Domain enums keep Russian titles because the data layer has no localized Context available.
 * UI resolves display titles through string resources here.
 */
@Composable
fun localizedLessonType(type: LessonType): String = stringResource(
    when (type) {
        LessonType.LECTURE -> R.string.lesson_type_lecture
        LessonType.SEMINAR -> R.string.lesson_type_seminar
        LessonType.PRACTICE -> R.string.lesson_type_practice
        LessonType.LAB -> R.string.lesson_type_lab
        LessonType.EXAM -> R.string.lesson_type_exam
        LessonType.OTHER -> R.string.lesson_type_other
    }
)

/**
 * Подпись принадлежности пары: «АН подгруппа 1», «ПОТОК» или «ГРУППА».
 * null — уровень ещё неизвестен (идёт тихая сверка недели с соседними группами).
 */
@Composable
fun localizedLessonScopeLabel(
    lesson: LessonItem,
    group: String?,
    dayIndex: Int,
    flow: FlowWeekState?
): String? {
    return when (LessonScopeResolver.scopeOf(lesson, dayIndex, flow)) {
        LessonScope.STREAM -> stringResource(R.string.lesson_scope_stream)
        LessonScope.GROUP -> stringResource(R.string.lesson_scope_group)
        LessonScope.SUBGROUP -> {
            val number = LessonScopeParser.subgroupNumber(lesson.subgroup)
            if (number != null) {
                stringResource(
                    R.string.lesson_scope_subgroup_fmt,
                    GroupShortName.of(group),
                    number
                ).trim()
            } else {
                // Нестандартная отметка портала: показываем как есть, но с кодом группы.
                val raw = lesson.subgroup.trim()
                val code = GroupShortName.of(group)
                if (code.isEmpty()) raw else "$code $raw"
            }
        }
        null -> null
    }
}

@Composable
fun localizedRoomType(type: RoomType): String = stringResource(
    when (type) {
        RoomType.CLASSROOM -> R.string.room_type_classroom
        RoomType.DEAN_OFFICE -> R.string.room_type_dean_office
        RoomType.STAIRS -> R.string.room_type_stairs
        RoomType.RESTROOM -> R.string.room_type_restroom
        RoomType.OTHER -> R.string.room_type_other
    }
)

@Composable
fun localizedRoomWing(wing: RoomWing): String = stringResource(
    when (wing) {
        RoomWing.TOP -> R.string.room_wing_top
        RoomWing.BOTTOM -> R.string.room_wing_bottom
        RoomWing.VERTICAL -> R.string.room_wing_vertical
        RoomWing.LEFT -> R.string.room_wing_left
    }
)

@Composable
fun localizedFloorLevel(level: FloorLevel): String = stringResource(R.string.floor_level_fmt, level.number)

@Composable
fun localizedDayTitle(day: DaySchedule): String {
    val full = when (day.dayName.trim().uppercase()) {
        "ПН" -> stringResource(R.string.day_full_mon)
        "ВТ" -> stringResource(R.string.day_full_tue)
        "СР" -> stringResource(R.string.day_full_wed)
        "ЧТ" -> stringResource(R.string.day_full_thu)
        "ПТ" -> stringResource(R.string.day_full_fri)
        "СБ" -> stringResource(R.string.day_full_sat)
        "ВС" -> stringResource(R.string.day_full_sun)
        else -> day.dayTitle.substringBefore(" - ").uppercase()
    }
    val date = day.dayTitle.substringAfter(" - ", "").ifBlank { day.dateString }
    return if (date.isBlank()) full else "$full - $date"
}

/**
 * Chooses the string resource for an upcoming assessment/credit banner according to
 * its kind and remaining days (Russian pluralization: today / one / few / many).
 * Pure function without Android dependencies, covered by JVM tests.
 */
fun upcomingAssessmentMessageRes(
    kind: AssessmentKind,
    daysUntil: Int,
    locale: Locale = Locale.getDefault()
): Int {
    if (daysUntil <= 0) {
        return when (kind) {
            AssessmentKind.CREDIT -> R.string.curriculum_upcoming_credit_today
            AssessmentKind.GRADED_CREDIT -> R.string.curriculum_upcoming_graded_credit_today
            AssessmentKind.EXAM -> R.string.curriculum_upcoming_exam_today
        }
    }
    val form = if (locale.language == "en") {
        // English has only singular (1 day) and plural (N days), no Slavic plural categories.
        if (daysUntil == 1) 1 else 3
    } else {
        val lastTwo = daysUntil % 100
        val lastOne = daysUntil % 10
        when {
            lastOne == 1 && lastTwo != 11 -> 1
            lastOne in 2..4 && lastTwo !in 12..14 -> 2
            else -> 3
        }
    }
    return when (kind) {
        AssessmentKind.CREDIT -> when (form) {
            1 -> R.string.curriculum_upcoming_credit_one
            2 -> R.string.curriculum_upcoming_credit_few
            else -> R.string.curriculum_upcoming_credit_many
        }
        AssessmentKind.GRADED_CREDIT -> when (form) {
            1 -> R.string.curriculum_upcoming_graded_credit_one
            2 -> R.string.curriculum_upcoming_graded_credit_few
            else -> R.string.curriculum_upcoming_graded_credit_many
        }
        AssessmentKind.EXAM -> when (form) {
            1 -> R.string.curriculum_upcoming_exam_one
            2 -> R.string.curriculum_upcoming_exam_few
            else -> R.string.curriculum_upcoming_exam_many
        }
    }
}

@Composable
fun localizedUpcomingAssessmentText(assessment: UpcomingAssessment): String {
    val res = upcomingAssessmentMessageRes(assessment.kind, assessment.daysUntil)
    return if (assessment.daysUntil <= 0) {
        stringResource(res, assessment.dateDisplay)
    } else {
        stringResource(res, assessment.daysUntil, assessment.dateDisplay)
    }
}

/**
 * Staircase names arrive from the floor map JSON in Russian. Only the three known staircases
 * are translated; anything unknown is passed through untouched.
 */
@Composable
fun localizedStairsName(name: String): String {
    val value = name.trim()
    return when {
        value.isEmpty() -> name
        value.contains("Запад", ignoreCase = true) -> stringResource(R.string.stairs_west)
        value.contains("Централь", ignoreCase = true) -> stringResource(R.string.stairs_central)
        value.contains("Восточ", ignoreCase = true) -> stringResource(R.string.stairs_east)
        else -> name
    }
}

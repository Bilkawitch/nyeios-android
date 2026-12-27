package ru.nya.nyeios.data.share

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import ru.nya.nyeios.data.model.DaySchedule
import ru.nya.nyeios.data.model.LessonItem
import ru.nya.nyeios.data.model.LessonType
import ru.nya.nyeios.data.model.WeekSchedule

/**
 * JSON-снимок расписания для передачи (schema=1, app=NyEIOS).
 * Волатильные поля кэша (offsetWeeks, isCached, isToday) в формат не попадают.
 */
object ScheduleShareCodec {

    const val SCHEMA_VERSION = 1
    const val APP_NAME = "NyEIOS"

    private val gson = Gson()

    data class ExportPayload(
        val schema: Int,
        val app: String,
        val exportedAtMs: Long,
        val group: String,
        val weeks: List<SharedWeek>
    )

    data class SharedWeek(
        val weekTitle: String,
        val startDate: String,
        val endDate: String,
        val days: List<SharedDay>
    )

    data class SharedDay(
        val dayTitle: String,
        val dayName: String,
        val dateString: String,
        val lessons: List<LessonItem>
    )

    fun fromWeek(week: WeekSchedule, group: String? = week.group): SharedWeek =
        SharedWeek(
            weekTitle = week.weekTitle,
            startDate = week.startDate,
            endDate = week.endDate,
            days = week.days.map { day ->
                SharedDay(
                    dayTitle = day.dayTitle,
                    dayName = day.dayName,
                    dateString = day.dateString,
                    lessons = day.lessons.map { lesson ->
                        lesson.copy(
                            time = lesson.time.trim(),
                            lessonNumber = lesson.lessonNumber.trim(),
                            subgroup = lesson.subgroup.trim(),
                            subject = lesson.subject.trim(),
                            room = lesson.room.trim(),
                            teacher = lesson.teacher.trim(),
                            rawType = lesson.rawType.orEmpty()
                        )
                    }
                )
            }
        )

    fun toWeekSchedule(
        week: SharedWeek,
        group: String?,
        offsetWeeks: Int = 0
    ): WeekSchedule = WeekSchedule(
        weekTitle = week.weekTitle,
        group = group,
        startDate = week.startDate,
        endDate = week.endDate,
        offsetWeeks = offsetWeeks,
        days = week.days.map { day ->
            DaySchedule(
                dayTitle = day.dayTitle,
                dayName = day.dayName,
                dateString = day.dateString,
                isToday = false,
                lessons = day.lessons
            )
        },
        isCached = true
    )

    fun encode(payload: ExportPayload): String {
        val wire = WirePayload(
            schema = payload.schema,
            app = payload.app,
            exportedAt = payload.exportedAtMs,
            group = payload.group,
            weeks = payload.weeks.map { it.toWire() }
        )
        return gson.toJson(wire)
    }

    fun decode(json: String): ExportPayload? {
        if (json.isBlank()) return null
        val wire = runCatching { gson.fromJson(json, WirePayload::class.java) }.getOrNull() ?: return null
        if (wire.schema != SCHEMA_VERSION) return null
        if (wire.app != APP_NAME) return null
        val weeks = wire.weeks ?: return null
        if (weeks.isEmpty()) return null
        return ExportPayload(
            schema = SCHEMA_VERSION,
            app = APP_NAME,
            exportedAtMs = wire.exportedAt ?: 0L,
            group = wire.group.orEmpty(),
            weeks = weeks.mapNotNull { it.toSharedWeek() }
        ).takeIf { it.weeks.size == weeks.size }
    }

    private fun SharedWeek.toWire() = WireWeek(
        weekTitle = weekTitle,
        startDate = startDate,
        endDate = endDate,
        days = days.map { day ->
            WireDay(
                dayTitle = day.dayTitle,
                dayName = day.dayName,
                dateString = day.dateString,
                lessons = day.lessons.map { lesson ->
                    WireLesson(
                        time = lesson.time,
                        lessonNumber = lesson.lessonNumber,
                        subgroup = lesson.subgroup,
                        subject = lesson.subject,
                        room = lesson.room,
                        teacher = lesson.teacher,
                        type = lesson.type.name,
                        rawType = lesson.rawType
                    )
                }
            )
        }
    )

    private fun WireWeek.toSharedWeek(): SharedWeek? {
        if (weekTitle == null || startDate == null || endDate == null) return null
        return SharedWeek(
            weekTitle = weekTitle,
            startDate = startDate,
            endDate = endDate,
            days = days.orEmpty().mapNotNull { it.toSharedDay() }
        ).takeIf { candidates -> days.orEmpty().size == candidates.days.size }
    }

    private fun WireDay.toSharedDay(): SharedDay? {
        if (dayTitle == null || dayName == null || dateString == null) return null
        return SharedDay(
            dayTitle = dayTitle,
            dayName = dayName,
            dateString = dateString,
            lessons = lessons.orEmpty().map { it.toLessonItem() }
        )
    }

    private fun WireLesson.toLessonItem(): LessonItem = LessonItem(
        time = time.orEmpty(),
        lessonNumber = lessonNumber.orEmpty(),
        subgroup = subgroup.orEmpty(),
        subject = subject.orEmpty(),
        room = room.orEmpty(),
        teacher = teacher.orEmpty(),
        type = parseLessonType(type),
        rawType = rawType.orEmpty()
    )

    private fun parseLessonType(raw: String?): LessonType {
        val value = raw?.trim().orEmpty()
        return LessonType.entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: LessonType.OTHER
    }

    private data class WirePayload(
        @SerializedName("schema") val schema: Int?,
        @SerializedName("app") val app: String?,
        @SerializedName("exportedAt") val exportedAt: Long?,
        @SerializedName("group") val group: String?,
        @SerializedName("weeks") val weeks: List<WireWeek>?
    )

    private data class WireWeek(
        @SerializedName("weekTitle") val weekTitle: String?,
        @SerializedName("startDate") val startDate: String?,
        @SerializedName("endDate") val endDate: String?,
        @SerializedName("days") val days: List<WireDay>?
    )

    private data class WireDay(
        @SerializedName("dayTitle") val dayTitle: String?,
        @SerializedName("dayName") val dayName: String?,
        @SerializedName("dateString") val dateString: String?,
        @SerializedName("lessons") val lessons: List<WireLesson>?
    )

    private data class WireLesson(
        @SerializedName("time") val time: String?,
        @SerializedName("lessonNumber") val lessonNumber: String?,
        @SerializedName("subgroup") val subgroup: String?,
        @SerializedName("subject") val subject: String?,
        @SerializedName("room") val room: String?,
        @SerializedName("teacher") val teacher: String?,
        @SerializedName("type") val type: String?,
        @SerializedName("rawType") val rawType: String?
    )
}

package ru.nya.nyeios.data.autoupdate

import ru.nya.nyeios.data.AppLocale
import ru.nya.nyeios.data.changes.CurriculumChanges
import ru.nya.nyeios.data.changes.LessonChangeKind
import ru.nya.nyeios.data.changes.LessonField
import ru.nya.nyeios.data.changes.LessonFieldChange
import ru.nya.nyeios.data.changes.LessonRef
import ru.nya.nyeios.data.changes.ScheduleChanges
import ru.nya.nyeios.data.changes.ScoreChange
import ru.nya.nyeios.data.changes.ScoreField
import ru.nya.nyeios.data.history.ScoreHistoryValues
import java.security.MessageDigest
import java.util.Locale

/**
 * Чистое форматирование текстов уведомлений автообновления (JVM-тестируемое).
 *
 * Data-слой не имеет доступа к локализованному Activity-контексту, поэтому тексты
 * подбираются через [AppLocale.pick] — формулировки совпадают с ключами `notif_*`
 * из `values/strings.xml` и `values-en/strings.xml`.
 */
object AutoUpdateNotificationText {

    /** Максимальная длина названия пары/предмета в строке уведомления. */
    const val MAX_LINE_LENGTH = 64

    /** Обрезка с хвостовым многоточием: `truncate("abcdef", 4) == "abc…"`. */
    fun truncate(text: String, max: Int = MAX_LINE_LENGTH): String {
        val limit = max.coerceAtLeast(0)
        if (text.length <= limit) return text
        if (limit == 0) return ""
        if (limit == 1) return "…"
        return text.take(limit - 1).trimEnd() + "…"
    }

    /** Строка изменения расписания: `26.07 ЧТ добавлена: Лексика`. */
    fun scheduleLine(change: LessonRef, kind: LessonChangeKind): String {
        val day = change.dayName.uppercase(Locale.getDefault())
        val subject = truncate(change.subject)
        val date = change.dateString
        return when (kind) {
            LessonChangeKind.ADDED ->
                AppLocale.pick("$date $day добавлена: $subject", "$date $day added: $subject")
            LessonChangeKind.REMOVED ->
                AppLocale.pick("$date $day удален(а): $subject", "$date $day removed: $subject")
            LessonChangeKind.MODIFIED ->
                AppLocale.pick("$date $day изменена: $subject", "$date $day changed: $subject")
        }
    }

    /** Строка изменения баллов БРС: `Математика: 5 → 8`. */
    fun scoreLine(change: ScoreChange): String {
        val subject = truncate(change.subject)
        val oldValue = change.oldValue.ifBlank { "—" }
        val newValue = change.newValue.ifBlank { "—" }
        return "$subject: $oldValue → $newValue"
    }

    /** Вид под-уведомления в сгруппированном уведомлении (выбирает иконку и тон). */
    enum class ChangeChildKind { ADDED, REMOVED, MODIFIED, SCORE }

    /**
     * Одно под-уведомление: [title] — в свёрнутой строке группы, [text] — одна строка
     * под ним, [bigText] — раскрытый вид (детали полевых изменений / дельта баллов).
     */
    data class ChangeChildSpec(
        val kind: ChangeChildKind,
        val title: String,
        val text: String,
        val bigText: String
    )

    /**
     * Под-уведомления по одному на каждое изменение: сначала расписание (недели по
     * возрастанию ключа; внутри недели добавленные, изменённые, удалённые), затем БРС
     * (семестры по возрастанию). Потребитель сам режет список под лимит показа.
     */
    fun childSpecs(
        schedule: ScheduleChanges,
        curriculum: CurriculumChanges
    ): List<ChangeChildSpec> {
        val result = ArrayList<ChangeChildSpec>()
        schedule.weeks.toSortedMap().values.forEach { week ->
            week.added.forEach { result += lessonSpec(it, LessonChangeKind.ADDED) }
            week.modified.forEach { result += lessonSpec(it, LessonChangeKind.MODIFIED) }
            week.removed.forEach { result += lessonSpec(it, LessonChangeKind.REMOVED) }
        }
        curriculum.terms.toSortedMap().values.forEach { term ->
            term.scoreChanges.forEach { result += scoreSpec(it) }
        }
        return result
    }

    /** Одна строка сводного (группового) уведомления со счётчиками по секциям. */
    fun groupSummaryText(schedule: ScheduleChanges, curriculum: CurriculumChanges): String {
        val total = schedule.totalChanges + curriculum.totalChanges
        val parts = ArrayList<String>(3)
        parts += AppLocale.pick("Изменений: $total", "Changes: $total")
        if (schedule.totalChanges > 0) {
            parts += AppLocale.pick(
                "расписание: ${schedule.totalChanges}",
                "schedule: ${schedule.totalChanges}"
            )
        }
        if (curriculum.totalChanges > 0) {
            parts += AppLocale.pick(
                "БРС: ${curriculum.totalChanges}",
                "grades: ${curriculum.totalChanges}"
            )
        }
        return parts.joinToString(" · ")
    }

    /**
     * Стабильная подпись пакета под-уведомлений для дедупликации между циклами
     * автообновления: одинаковый набор непросмотренных изменений (тот же порядок
     * и тексты [childSpecs], включая хвост сверх лимита показа) — та же подпись.
     * Потребитель запоминает подпись показанного пакета и не показывает его повторно,
     * пока состав изменений не изменится.
     */
    fun notifiedSignature(specs: List<ChangeChildSpec>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val separator = byteArrayOf(0)
        for (spec in specs) {
            digest.update(spec.kind.name.toByteArray(Charsets.UTF_8))
            digest.update(separator)
            digest.update(spec.title.toByteArray(Charsets.UTF_8))
            digest.update(separator)
            digest.update(spec.text.toByteArray(Charsets.UTF_8))
            digest.update(separator)
            digest.update(spec.bigText.toByteArray(Charsets.UTF_8))
            digest.update(separator)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun lessonSpec(change: LessonRef, kind: LessonChangeKind): ChangeChildSpec {
        val day = change.dayName.uppercase(Locale.getDefault())
        val header = "${change.dateString} $day · ${truncate(change.subject)}"
        val title = when (kind) {
            LessonChangeKind.ADDED -> AppLocale.pick("Добавлена пара", "Lesson added")
            LessonChangeKind.REMOVED -> AppLocale.pick("Удалена пара", "Lesson removed")
            LessonChangeKind.MODIFIED -> AppLocale.pick("Изменена пара", "Lesson changed")
        }
        val childKind = when (kind) {
            LessonChangeKind.ADDED -> ChangeChildKind.ADDED
            LessonChangeKind.REMOVED -> ChangeChildKind.REMOVED
            LessonChangeKind.MODIFIED -> ChangeChildKind.MODIFIED
        }

        val fieldChanges = change.fieldChanges.orEmpty()
        if (kind == LessonChangeKind.MODIFIED && fieldChanges.isEmpty()) {
            // Легаси-JSON без деталей: прежняя однострочная формулировка.
            val line = scheduleLine(change, kind)
            return ChangeChildSpec(childKind, title, line, line)
        }

        val body = if (kind == LessonChangeKind.MODIFIED) {
            val lines = fieldChanges.map { change ->
                "${lessonFieldLabel(change.field)}: ${fieldValue(change.field, change.oldValue)} → ${fieldValue(change.field, change.newValue)}"
            }
            (listOf(header) + lines).joinToString("\n")
        } else {
            val parts = ArrayList<String>()
            if (change.time.isNotBlank()) parts += change.time
            if (change.room.isNotBlank()) {
                parts += AppLocale.pick("Кабинет: ${change.room}", "Room: ${change.room}")
            }
            if (change.teacher.isNotBlank()) parts += change.teacher
            val typeLabel = lessonTypeLabel(change.type)
            if (typeLabel.isNotBlank()) parts += typeLabel
            if (change.subgroup.isNotBlank()) {
                parts += AppLocale.pick("подгруппа ${change.subgroup}", "subgroup ${change.subgroup}")
            }
            if (parts.isEmpty()) header else header + "\n" + parts.joinToString(" · ")
        }
        return ChangeChildSpec(childKind, title, header, body)
    }

    private fun lessonFieldLabel(field: LessonField): String = when (field) {
        LessonField.SUBJECT -> AppLocale.pick("Предмет", "Subject")
        LessonField.ROOM -> AppLocale.pick("Кабинет", "Room")
        LessonField.TEACHER -> AppLocale.pick("Преподаватель", "Teacher")
        LessonField.TYPE -> AppLocale.pick("Тип пары", "Lesson type")
        LessonField.TIME -> AppLocale.pick("Время", "Time")
    }

    private fun fieldValue(field: LessonField, raw: String): String {
        val value = raw.ifBlank { "—" }
        return if (field == LessonField.TYPE) lessonTypeLabel(value) else value
    }

    /** Человекочитаемый тип пары по сырому имени enum; неизвестные значения — как есть. */
    private fun lessonTypeLabel(rawType: String): String = when (rawType.trim().uppercase(Locale.ROOT)) {
        "LECTURE" -> AppLocale.pick("лекция", "lecture")
        "PRACTICE" -> AppLocale.pick("практика", "practice")
        "LAB" -> AppLocale.pick("лабораторная", "lab")
        "EXAM" -> AppLocale.pick("экзамен / зачёт", "exam / test")
        "OTHER" -> AppLocale.pick("прочее", "other")
        "—" -> "—"
        else -> rawType.trim()
    }

    private fun scoreSpec(change: ScoreChange): ChangeChildSpec {
        val oldText = change.oldValue.ifBlank { "—" }
        val newText = change.newValue.ifBlank { "—" }
        val delta = scoreDeltaSuffix(change.oldValue, change.newValue)
        val firstLine = "${scoreFieldLabel(change.field)}: $oldText → $newText$delta"

        val metaParts = ArrayList<String>(2)
        if (change.controlType.isNotBlank()) metaParts += change.controlType
        metaParts += AppLocale.pick("семестр ${change.termNum}", "term ${change.termNum}")
        val bigText = firstLine + "\n" + metaParts.joinToString(" · ")

        return ChangeChildSpec(
            kind = ChangeChildKind.SCORE,
            title = truncate(change.subject),
            text = firstLine,
            bigText = bigText
        )
    }

    private fun scoreFieldLabel(field: ScoreField): String = when (field) {
        ScoreField.CURRENT_SCORE -> AppLocale.pick("Текущий балл", "Current score")
        ScoreField.CURRENT_RATING -> AppLocale.pick("Рейтинг текущей успеваемости", "Current rating")
        ScoreField.TERM_RATING -> AppLocale.pick("Семестровый рейтинг", "Semester rating")
        ScoreField.EXAM_SCORE -> AppLocale.pick("Баллы на экзамене / зачёте", "Exam / test points")
        ScoreField.FINAL_RATING -> AppLocale.pick("Итоговый рейтинг", "Final rating")
        ScoreField.GRADE -> AppLocale.pick("Итоговая оценка", "Final grade")
    }

    /** « (+3)» / « (-2,5)»; пусто, если значения не числятся или не изменились. */
    private fun scoreDeltaSuffix(oldValue: String, newValue: String): String {
        val oldNum = ScoreHistoryValues.parseNumber(oldValue) ?: return ""
        val newNum = ScoreHistoryValues.parseNumber(newValue) ?: return ""
        val delta = newNum - oldNum
        if (delta == 0.0) return ""
        val formatted = if (delta % 1.0 == 0.0) {
            String.format(Locale.getDefault(), "%+.0f", delta)
        } else {
            String.format(Locale.getDefault(), "%+.1f", delta)
        }
        return " ($formatted)"
    }

    /**
     * Строки для `NotificationCompat.InboxStyle` (всего не больше [maxLines] строк).
     *
     * Порядок: сначала секция расписания (заголовок + строки по неделям), затем секция БРС.
     * Если изменения не помещаются, последняя строка — `+N ещё`. Пустые секции не показываются.
     */
    fun summaryLines(
        schedule: ScheduleChanges,
        curriculum: CurriculumChanges,
        maxLines: Int = 6
    ): List<String> {
        if (maxLines <= 0) return emptyList()

        val scheduleRows = scheduleRows(schedule)
        val scoreRows = scoreRows(curriculum)
        if (scheduleRows.isEmpty() && scoreRows.isEmpty()) return emptyList()

        val budget = maxLines.coerceAtLeast(1)
        val sections = mutableListOf<Pair<String, List<String>>>()
        if (scheduleRows.isNotEmpty()) sections += sectionScheduleHeader() to scheduleRows
        if (scoreRows.isNotEmpty()) sections += sectionScoresHeader() to scoreRows

        // Совсем мало места: показываем один самый важный факт без заголовка секции.
        if (budget == 1) return listOf(sections.first().second.first())

        // Каждой секции нужно минимум заголовок + одна строка.
        var visible: List<Pair<String, List<String>>> = sections
        while (visible.size > 1 && budget < visible.size * 2) {
            visible = visible.dropLast(1)
        }

        val sectionCount = visible.size
        val rowsBudget = budget - sectionCount
        val totalRows = visible.sumOf { it.second.size }

        if (totalRows <= rowsBudget) {
            return visible.flatMap { (header, rows) -> listOf(header) + rows }
        }

        // Есть переполнение. Если остаётся лишняя строка — отдаём её под «+N ещё».
        val withOverflow = rowsBudget > sectionCount
        val rowsAllowance = if (withOverflow) rowsBudget - 1 else rowsBudget
        val allocation = allocate(visible.map { it.second.size }, rowsAllowance)

        val result = mutableListOf<String>()
        var shown = 0
        visible.forEachIndexed { index, (header, rows) ->
            result += header
            val part = rows.take(allocation[index])
            result += part
            shown += part.size
        }
        val hidden = totalRows - shown
        if (withOverflow && hidden > 0) result += moreLine(hidden)
        return result
    }

    fun sectionScheduleHeader(): String =
        AppLocale.pick("Изменения расписания:", "Schedule changes:")

    fun sectionScoresHeader(): String =
        AppLocale.pick("Изменения БРС:", "Grade changes:")

    fun resultTitle(hasChanges: Boolean): String = if (hasChanges) {
        AppLocale.pick("NyEIOS: есть изменения", "NyEIOS: new changes")
    } else {
        AppLocale.pick("NyEIOS обновлён", "NyEIOS updated")
    }

    /** Проценты прогресс-нотификации для каждой стадии цикла. */
    fun progressPercentFor(stage: AutoUpdateStage): Int = when (stage) {
        AutoUpdateStage.START -> 5
        AutoUpdateStage.SCHEDULE -> 45
        AutoUpdateStage.NEXT_WEEK -> 65
        AutoUpdateStage.CURRICULUM -> 85
        AutoUpdateStage.COMPARE -> 100
    }

    private fun moreLine(count: Int): String =
        AppLocale.pick("+$count ещё", "+$count more")

    private fun scheduleRows(schedule: ScheduleChanges): List<String> {
        val result = mutableListOf<String>()
        // Сортировка по ключу недели: порядок строк детерминирован и проверяем в тестах.
        schedule.weeks.toSortedMap().values.forEach { week ->
            week.added.forEach { result += scheduleLine(it, LessonChangeKind.ADDED) }
            week.modified.forEach { result += scheduleLine(it, LessonChangeKind.MODIFIED) }
            week.removed.forEach { result += scheduleLine(it, LessonChangeKind.REMOVED) }
        }
        return result
    }

    private fun scoreRows(curriculum: CurriculumChanges): List<String> {
        val result = mutableListOf<String>()
        curriculum.terms.toSortedMap().values.forEach { term ->
            term.scoreChanges.forEach { result += scoreLine(it) }
        }
        return result
    }

    /**
     * Делит [budget] строк между секциями максимально ровно, не превышая [capacities].
     * Сначала каждой непустой секции гарантируется строка, остаток раздаётся по кругу.
     */
    private fun allocate(capacities: List<Int>, budget: Int): IntArray {
        val allocation = IntArray(capacities.size)
        var remaining = budget.coerceIn(0, capacities.sum())
        for (index in capacities.indices) {
            if (remaining <= 0) break
            if (capacities[index] > 0) {
                allocation[index] = 1
                remaining--
            }
        }
        while (remaining > 0) {
            var progressed = false
            for (index in capacities.indices) {
                if (remaining <= 0) break
                if (allocation[index] < capacities[index]) {
                    allocation[index]++
                    remaining--
                    progressed = true
                }
            }
            if (!progressed) break
        }
        return allocation
    }
}

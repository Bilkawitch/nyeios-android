package ru.nya.nyeios.data.model

import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/**
 * Канонический ключ преподавателя для поиска и дедупликации между источниками
 * (ЭИОС пишет «Иванов Иван Иванович»/«доц. Иванов И.И.», публичный сайт —
 * «Иванов И. И.»; ключ обязан совпасть).
 *
 * Ключ: `фамилия[ вторая часть]|инициалы`, напр. `иванов|ии`,
 * `салтыкова щедрина|ме` для двойной фамилии (дефис не склеивает слова).
 *
 * Порядок обработки важен: сначала снимаются учёные степени и звания
 * (иначе «к.ф.н.,» после сплита по запятой станет отдельным «преподавателем»),
 * только потом строка режется на нескольких преподавателей.
 */
object TeacherNameCanonicalizer {

    private val DEGREE = Regex("""\b[кд]\.[а-яa-z]{1,3}\.н\.?""")
    private val TITLES = Regex(
        """\b(доцент|профессор|преподаватель|кандидат|доктор|старший|доц|проф|преп|ст|наук)\b\.?"""
    )
    private val DOTTED_INITIAL = Regex("""(?<![а-яa-z])([а-яa-z])\.""")

    /** Все канонические ключи преподавателей из сырой строки (может быть несколько через `,`/`;`). */
    fun keys(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        val cleaned = stripDegreesAndTitles(raw)
        return cleaned.split(',', ';')
            .mapNotNull { keyOfPart(it.trim().lowercase(Locale.ROOT)) }
            .distinct()
    }

    fun key(raw: String?): String? = keys(raw).firstOrNull()

    /** Ключ пары с несколькими преподавателями: сортированный список ключей (порядок не важен). */
    fun multiKey(raw: String?): String = keys(raw).sorted().joinToString("+")

    fun surnameOf(canonicalKey: String): String = canonicalKey.substringBefore('|')

    fun initialsOf(canonicalKey: String): String = canonicalKey.substringAfter('|', "")

    /**
     * Совпадает ли преподаватель [teacherRaw] с запросом [queryRaw]:
     * фамилия совпала и (в запросе нет инициалов, или они совпали).
     */
    fun matches(teacherRaw: String?, queryRaw: String?): Boolean =
        matchesCanonicalKeys(keys(teacherRaw), keys(queryRaw))

    /**
     * Совпадение по уже посчитанным ключам. Горячие циклы (индекс недели,
     * порядок свипа) обязаны считать ключи запроса один раз и переиспользовать
     * здесь, а не канонизировать запрос на каждую пару.
     */
    fun matchesCanonicalKeys(teacherKeys: List<String>, queryKeys: List<String>): Boolean =
        queryKeys.isNotEmpty() && teacherKeys.any { t ->
            queryKeys.any { q ->
                surnameOf(t) == surnameOf(q) &&
                    (initialsOf(q).isEmpty() || initialsOf(t).isEmpty() || initialsOf(t) == initialsOf(q))
            }
        }

    private fun stripDegreesAndTitles(raw: String): String {
        var text = raw.lowercase(Locale.ROOT).replace('ё', 'е')
        // Степени вида «к.ф.н.», «д.п.н.» снимаем до сплита по запятым.
        text = DEGREE.replace(text, " ")
        text = TITLES.replace(text, " ")
        return text
    }

    private fun keyOfPart(part: String): String? {
        if (part.isBlank()) return null
        val dotted = DOTTED_INITIAL.findAll(part).map { it.groupValues[1] }.toList()
        val tokens = part.split(TOKEN_SPLIT).filter { it.isNotEmpty() }
        val surnameIndex = tokens.indexOfFirst { token ->
            val bare = token.replace("-", "")
            bare.any { it.isLetter() } && bare.length >= 3 && token !in RESIDUAL_TITLES
        }
        if (surnameIndex < 0) return null
        val surnameWord = tokens[surnameIndex]
        val surnameParts = surnameWord.split('-').filter { it.length >= 2 }
        if (surnameParts.isEmpty()) return null

        val initials = if (dotted.isNotEmpty()) {
            dotted.take(2)
        } else {
            tokens.drop(surnameIndex + 1).flatMap { token ->
                val letters = token.filter { it.isLetter() }
                when {
                    letters.length == 1 -> listOf(letters)
                    letters.length == 2 -> letters.toList().map { it.toString() }
                    letters.length >= 3 -> listOf(letters.first().toString())
                    else -> emptyList()
                }
            }.take(2)
        }
        return surnameParts.joinToString(" ") + "|" + initials.joinToString("")
    }

    private val RESIDUAL_TITLES = setOf(
        "доц", "проф", "преп", "ст", "старший", "кандидат", "доктор", "наук", "преподаватель"
    )

    // Компилируется один раз: keyOfPart сидит в горячем цикле подсказок/индекса.
    private val TOKEN_SPLIT = Regex("""[\s.,;()\[\]«»"']+""")
}

/**
 * Кэш индекса недели для поиска преподавателя: пары ВСЕХ групп.
 * [fetchedGroupIds] — успешно скачанные группы (включая пустые недели);
 * [failedGroupIds] — упавшие (при возобновлении докачиваются только недостающие).
 * Это снимок расписания, а не справочник преподавателей: ФИО лежат внутри пар.
 */
data class TeacherWeekIndex(
    val version: Int = 2,
    val weekKey: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val savedAt: Long = 0L,
    val groups: List<PublicGroupInfo> = emptyList(),
    val fetchedGroupIds: Set<String> = emptySet(),
    val failedGroupIds: Set<String> = emptySet(),
    val lessonsByCompound: Map<String, List<PublicLesson>> = emptyMap()
)

/** Одна пара преподавателя в найденном расписании (после дедупликации по группам). */
data class TeacherLessonOccurrence(
    val date: LocalDate,
    val dayIndex: Int,
    val time: String,
    val subject: String,
    val roomRaw: String,
    val teacherDisplay: String,
    val typeRaw: String,
    val groups: List<String> = emptyList(),
    val fromEios: Boolean = false
)

/**
 * Статус преподавателя в выбранный день относительно текущего времени.
 * Слот — временной интервал пар; в одном слоте может быть несколько пар
 * (подгруппы/параллельные потоки), поэтому везде списки, а не одиночные пары.
 */
object TeacherDayStatusResolver {

    sealed interface Status {
        data class Now(val lessons: List<TeacherLessonOccurrence>) : Status
        data class Break(
            val previous: List<TeacherLessonOccurrence>,
            val next: List<TeacherLessonOccurrence>
        ) : Status

        data class BeforeFirst(val next: List<TeacherLessonOccurrence>) : Status
        data class AfterLast(val last: List<TeacherLessonOccurrence>) : Status
        data object NoLessons : Status
        data object UnknownTime : Status
    }

    private val TIME_RANGE = Regex("""(\d{1,2}:\d{2})\s*[-—–]\s*(\d{1,2}:\d{2})""")

    fun parseTimeRange(time: String): Pair<LocalTime, LocalTime>? {
        val match = TIME_RANGE.find(time) ?: return null
        return try {
            LocalTime.parse(match.groupValues[1]) to LocalTime.parse(match.groupValues[2])
        } catch (_: Exception) {
            null
        }
    }

    fun resolve(
        lessons: List<TeacherLessonOccurrence>,
        now: LocalTime
    ): Status {
        if (lessons.isEmpty()) return Status.NoLessons
        val slots = lessons
            .mapNotNull { occ -> parseTimeRange(occ.time)?.let { it to occ } }
            .groupBy({ it.first }, { it.second })
            .entries
            .sortedBy { it.key.first }
        if (slots.isEmpty()) return Status.UnknownTime

        for ((range, slotLessons) in slots) {
            val (start, end) = range
            if (!now.isBefore(start) && now.isBefore(end)) {
                return Status.Now(slotLessons)
            }
        }
        val finished = slots.filter { (_, rangeLessons) ->
            val end = parseTimeRange(rangeLessons.first().time)?.second
            end != null && !now.isBefore(end)
        }
        val upcoming = slots.filter { now.isBefore(it.key.first) }
        return when {
            finished.isNotEmpty() && upcoming.isNotEmpty() ->
                Status.Break(finished.last().value, upcoming.first().value)

            upcoming.isNotEmpty() -> Status.BeforeFirst(upcoming.first().value)
            else -> Status.AfterLast(finished.last().value)
        }
    }
}

/**
 * Обычный поиск останавливается, как только на выбранный день найдены пары
 * преподавателя: полный проход по всем группам обычно не нужен и бьёт
 * в антифлуд сервера. Полная проверка недели — отдельный явный режим.
 */
object TeacherEarlyStopPolicy {
    fun shouldStop(foundForSelectedDate: Boolean, fullCheck: Boolean, sweepRunning: Boolean): Boolean =
        foundForSelectedDate && !fullCheck && sweepRunning

    /**
     * Пауза после своего факультета: группы идут в порядке «свой факультет →
     * факультеты преподавателя → остальные» (см. TeacherScheduleRepository.orderGroups),
     * и дойдя до границы своего факультета без единого совпадения на выбранный
     * день, свип останавливается под предупреждение пользователя.
     */
    fun shouldPauseAfterOwnFaculty(
        doneGroups: Int,
        ownFacultyTotal: Int,
        foundForSelectedDate: Boolean,
        fullCheck: Boolean,
        warningAcknowledged: Boolean,
        sweepRunning: Boolean
    ): Boolean =
        sweepRunning && !fullCheck && !warningAcknowledged &&
            ownFacultyTotal > 0 && doneGroups >= ownFacultyTotal && !foundForSelectedDate
}

/** Сырая запись истории для построения подсказок (преподаватель из кэша ЭИОС/снимков изменений). */
data class TeacherHistoryEntry(
    val rawTeacher: String,
    val date: LocalDate? = null
)

data class TeacherSuggestion(
    val canonicalKey: String,
    val displayName: String,
    val lessonCount: Int = 0,
    val lastSeen: LocalDate? = null
)

/**
 * Подсказки преподавателей выводятся из уже сохранённых расписаний
 * (ЭИОС-кэш своей группы + снимки изменений) — отдельного справочника
 * преподавателей приложение не хранит и не предустанавливает.
 */
object TeacherSuggester {

    fun pinned(entries: List<TeacherHistoryEntry>): List<TeacherSuggestion> {
        // Аккумулятор вместо списка записей на ключ: на входе могут быть десятки
        // тысяч уроков из кэшей свипов, объекты на каждую запись — лишние аллокации.
        class Accumulator {
            val raws = mutableListOf<String>()
            var lastSeen: LocalDate? = null
        }

        val byKey = mutableMapOf<String, Accumulator>()
        for (entry in entries) {
            // Сырая строка может содержать нескольких преподавателей через запятую:
            // группируем и показываем по одному имени на ключ, а не всю строку целиком.
            for (segment in entry.rawTeacher.split(',', ';')) {
                val display = cleanDisplaySegment(segment) ?: continue
                // Канонизация одна на сегмент: cleanDisplaySegment больше не проверяет
                // ключ сам — финальным фильтром служит этот вызов.
                val key = TeacherNameCanonicalizer.key(segment) ?: continue
                val acc = byKey.getOrPut(key) { Accumulator() }
                acc.raws += display
                if (entry.date != null && (acc.lastSeen == null || entry.date > acc.lastSeen)) {
                    acc.lastSeen = entry.date
                }
            }
        }
        return byKey.map { (key, acc) ->
            TeacherSuggestion(
                canonicalKey = key,
                displayName = bestDisplayName(acc.raws),
                lessonCount = acc.raws.size,
                lastSeen = acc.lastSeen
            )
        }.sortedWith(SUGGESTION_ORDER)
    }

    /**
     * Слияние двух [pinned]-списков (статика кэшей + живой индекс недели):
     * счётчики складываются, дата — максимум, имя — самое полное из двух победителей.
     * Нужен, чтобы на каждый чих не переканонизировать все источники разом.
     */
    fun merge(first: List<TeacherSuggestion>, second: List<TeacherSuggestion>): List<TeacherSuggestion> {
        if (first.isEmpty()) return second
        if (second.isEmpty()) return first
        val byKey = LinkedHashMap<String, TeacherSuggestion>()
        for (suggestion in first + second) {
            val existing = byKey[suggestion.canonicalKey]
            byKey[suggestion.canonicalKey] = if (existing == null) {
                suggestion
            } else {
                existing.copy(
                    displayName = pickDisplayName(existing.displayName, suggestion.displayName),
                    lessonCount = existing.lessonCount + suggestion.lessonCount,
                    lastSeen = maxOf(existing.lastSeen ?: LocalDate.MIN, suggestion.lastSeen ?: LocalDate.MIN)
                        .takeIf { it != LocalDate.MIN }
                )
            }
        }
        return byKey.values.sortedWith(SUGGESTION_ORDER)
    }

    private fun pickDisplayName(a: String, b: String): String {
        val byScore = compareValues(displayScore(a), displayScore(b))
        if (byScore != 0) return if (byScore > 0) a else b
        return if (a.length >= b.length) a else b
    }

    private val SUGGESTION_ORDER: Comparator<TeacherSuggestion> =
        compareByDescending<TeacherSuggestion> { it.lastSeen ?: LocalDate.MIN }
            .thenByDescending { it.lessonCount }
            .thenBy { it.displayName.lowercase(Locale.ROOT) }

    fun suggest(query: String, candidates: List<TeacherSuggestion>): List<TeacherSuggestion> {
        val q = query.trim().lowercase(Locale.ROOT).replace('ё', 'е')
        if (q.isEmpty()) return candidates
        val qSurname = TeacherNameCanonicalizer.key(q)
            ?.let { TeacherNameCanonicalizer.surnameOf(it) }
            ?: q.split(Regex("""[\s.,;]+""")).firstOrNull().orEmpty()
        if (qSurname.isEmpty()) return candidates
        return candidates.withIndex()
            .mapNotNull { (index, candidate) ->
                val surname = TeacherNameCanonicalizer.surnameOf(candidate.canonicalKey)
                val rank = when {
                    surname == qSurname -> 0
                    surname.startsWith(qSurname) -> 1
                    qSurname.startsWith(surname) -> 2
                    qSurname.length >= 5 && kotlin.math.abs(qSurname.length - surname.length) <= 1 &&
                        levenshtein(qSurname, surname) <= 1 -> 3
                    surname.contains(qSurname) -> 4
                    else -> return@mapNotNull null
                }
                Triple(rank, index, candidate)
            }
            .sortedWith(compareBy<Triple<Int, Int, TeacherSuggestion>> { it.first }.thenBy { it.second })
            .map { it.third }
    }

    private val LEADING_TITLE = Regex(
        """^(доц\.?|проф\.?|ст\.?\s*преп\.?|преп\.?|кандидат\s+наук|доктор\s+наук)\s+""",
        RegexOption.IGNORE_CASE
    )
    private val DEGREE_TOKEN = Regex(
        """\b[кд]\.[а-яa-z]{1,3}\.н\.?\s*""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Сегмент одного преподавателя для отображения; сегменты-степени («к.ф.н.») отбрасываются.
     * Валидность сегмента проверяет вызывающий по каноническому ключу сегмента —
     * здесь вторая канонизация того же текста на горячем пути не нужна.
     */
    private fun cleanDisplaySegment(segment: String): String? {
        var text = segment.trim()
        if (text.isEmpty()) return null
        text = DEGREE_TOKEN.replace(text, "")
        text = LEADING_TITLE.replace(text, "")
        text = text.trim().trim(',', ' ', '-')
        return text.takeIf { it.isNotEmpty() }
    }

    private fun bestDisplayName(raws: List<String>): String {
        val counts = raws.groupingBy { it }.eachCount()
        return counts.entries.maxWithOrNull(
            compareBy<Map.Entry<String, Int>> { displayScore(it.key) }
                .thenBy { it.value }
                .thenBy { it.key.length }
        )?.key.orEmpty()
    }

    private val WORD_SPLIT = Regex("""[\s.,;]+""")

    /** Полное ФИО (3+ слов) лучше инициалов («Иванов И.И.»). */
    private fun displayScore(raw: String): Int {
        val words = raw.split(WORD_SPLIT).count { it.length >= 3 }
        return words * 10 + raw.length
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        var previous = (0..b.length).toList()
        for (i in 1..a.length) {
            var current = MutableList(b.length + 1) { if (it == 0) i else 0 }
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
            }
            previous = current
        }
        return previous[b.length]
    }
}

/** Строит дедуплицированный список пар преподавателя на день из индекса недели. */
object TeacherOccurrenceIndex {

    fun build(
        index: TeacherWeekIndex,
        date: LocalDate,
        teacherQuery: String,
        ownCompoundKey: String? = null
    ): List<TeacherLessonOccurrence> {
        val dayIndex = date.dayOfWeek.value - 1
        // Ключи запроса — один раз на весь скан индекса, а не на каждую пару:
        // канонизация преподавателя здесь тоже одна (переиспользуется в dedupKey).
        val queryKeys = TeacherNameCanonicalizer.keys(teacherQuery)
        if (queryKeys.isEmpty()) return emptyList()
        val groupsByCompound = index.groups.orEmpty().associateBy { it.compoundKey }
        val accumulated = linkedMapOf<String, MutableAccumulator>()

        for ((compound, lessons) in index.lessonsByCompound.orEmpty()) {
            val groupName = groupsByCompound[compound]?.name ?: continue
            for (lesson in lessons.orEmpty()) {
                if (lesson.dayIndex != dayIndex) continue
                val teacherKeys = TeacherNameCanonicalizer.keys(lesson.teacherOrEmpty)
                if (!TeacherNameCanonicalizer.matchesCanonicalKeys(teacherKeys, queryKeys)) continue
                val dedupKey = listOf(
                    teacherKeys.sorted().joinToString("+"),
                    PublicLessonKey.canonical(lesson.time).replace(" ", ""),
                    PublicLessonKey.canonical(lesson.subject),
                    PublicLessonKey.canonicalRoom(lesson.room),
                    PublicLessonKey.canonical(lesson.typeOrEmpty)
                ).joinToString("|")
                val acc = accumulated.getOrPut(dedupKey) {
                    MutableAccumulator(
                        date = date,
                        dayIndex = dayIndex,
                        time = lesson.time,
                        subject = lesson.subject,
                        roomRaw = lesson.room,
                        typeRaw = lesson.typeOrEmpty,
                        fromEios = compound == ownCompoundKey
                    )
                }
                acc.groups += groupName
                acc.teacherCounts[lesson.teacherOrEmpty] =
                    (acc.teacherCounts[lesson.teacherOrEmpty] ?: 0) + 1
                if (compound == ownCompoundKey) acc.fromEios = true
            }
        }

        return accumulated.values.map { acc ->
            TeacherLessonOccurrence(
                date = acc.date,
                dayIndex = acc.dayIndex,
                time = acc.time,
                subject = acc.subject,
                roomRaw = acc.roomRaw,
                teacherDisplay = acc.teacherCounts.entries
                    .maxWithOrNull(compareBy<Map.Entry<String, Int>> { it.value }.thenBy { it.key.length })
                    ?.key.orEmpty(),
                typeRaw = acc.typeRaw,
                groups = acc.groups.sorted(),
                fromEios = acc.fromEios
            )
        }.sortedWith(
            compareBy<TeacherLessonOccurrence> {
                TeacherDayStatusResolver.parseTimeRange(it.time)?.first ?: LocalTime.MAX
            }.thenBy { it.subject.lowercase(Locale.ROOT) }
        )
    }

    private class MutableAccumulator(
        val date: LocalDate,
        val dayIndex: Int,
        val time: String,
        val subject: String,
        val roomRaw: String,
        val typeRaw: String,
        var fromEios: Boolean
    ) {
        val groups = mutableSetOf<String>()
        val teacherCounts = mutableMapOf<String, Int>()
    }
}

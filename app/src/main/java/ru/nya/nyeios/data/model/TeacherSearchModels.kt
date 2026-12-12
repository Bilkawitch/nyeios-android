package ru.nya.nyeios.data.model

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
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
        """\b(доцент|профессор|преподаватель|кандидат|доктор|старший|заведующий|зав|кафедры|каф|доц|проф|преп|ст|наук)\b\.?"""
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
        "доц", "проф", "преп", "ст", "старший", "кандидат", "доктор", "наук", "преподаватель",
        "зав", "каф", "заведующий", "кафедры"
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
    /**
     * Период доказанно опубликован: в свипе встретилась таблица или разрешённая группа.
     * Персистится, чтобы возобновление полностью пустой (каникулярной) недели не теряло
     * это знание только из-за отсутствия пар в индексе. В старом JSON поля нет — Gson
     * даст false для примитива, старые индексы докажут период заново по наличию пар.
     */
    val periodProven: Boolean = false,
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
 * преподавателя И полностью добран приоритетный ярус (группы из истории, см.
 * [TeacherHistoryIndex]): преподаватель обычно ведёт несколько пар в день у разных
 * групп, и стоп по первому хиту показал бы неполную картину. Полная проверка
 * недели — отдельный явный режим.
 */
object TeacherEarlyStopPolicy {
    fun shouldStop(
        foundForSelectedDate: Boolean,
        priorityComplete: Boolean,
        fullCheck: Boolean,
        sweepRunning: Boolean
    ): Boolean =
        foundForSelectedDate && priorityComplete && !fullCheck && sweepRunning

    /**
     * Пауза после приоритетных ярусов (исторические группы + свой факультет, см.
     * TeacherScheduleRepository.orderGroups): счётчики считаются по ярусам
     * *активного* запроса, а не по глобальному числу проверенных групп — смена
     * преподавателя посреди свипа не должна мгновенно триггерить паузу.
     */
    fun shouldPauseAfterPriorityTiers(
        priorityDoneGroups: Int,
        priorityTotal: Int,
        foundForSelectedDate: Boolean,
        fullCheck: Boolean,
        warningAcknowledged: Boolean,
        sweepRunning: Boolean
    ): Boolean =
        sweepRunning && !fullCheck && !warningAcknowledged &&
            priorityTotal > 0 && priorityDoneGroups >= priorityTotal && !foundForSelectedDate
}

/** Отметка в персистентной истории преподавателя: неделя последней встречи и счётчик недель. */
data class TeacherGroupMark(
    val lastSeenWeek: String = "",
    val seenWeeks: Int = 0
)

/**
 * Компактная персистентная история «преподаватель → группы, где он встречался»:
 * маленький JSON вместо перечитывания всех недельных индексов на старте свипа,
 * переживает ротацию файлов недель. Ключи — канонические ([TeacherNameCanonicalizer]).
 */
data class TeacherGroupHistory(
    val version: Int = 1,
    val byTeacher: Map<String, Map<String, TeacherGroupMark>> = emptyMap()
)

object TeacherHistoryIndex {

    /** Сколько групп максимум попадает в приоритетный ярус при запросе без инициалов. */
    const val SURNAME_ONLY_TIER0_CAP = 8

    /** Глубина истории: отметки старше этого окна режутся (смена семестра/набора). */
    const val HISTORY_WINDOW_WEEKS = 26L

    private val WEEK_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.ROOT)

    fun weekDate(value: String?): LocalDate? =
        runCatching { value?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it, WEEK_FORMATTER) } }.getOrNull()

    fun formatWeek(date: LocalDate): String = date.format(WEEK_FORMATTER)

    private fun isLaterWeek(a: String, b: String): Boolean {
        val da = weekDate(a)
        val db = weekDate(b)
        return if (da != null && db != null) da > db else a > b
    }

    /**
     * Записать факт встречи преподавателей [teacherKeys] с группой [compoundKey] в неделю
     * [weekStart]. Одна отметка на ключ/группу/неделю: повторная запись той же недели
     * не раздувает счётчик.
     */
    fun record(
        byTeacher: MutableMap<String, MutableMap<String, TeacherGroupMark>>,
        weekStart: String,
        compoundKey: String,
        teacherKeys: Collection<String>
    ) {
        if (compoundKey.isBlank() || teacherKeys.isEmpty()) return
        for (key in teacherKeys) {
            val groups = byTeacher.getOrPut(key) { mutableMapOf() }
            val prev = groups[compoundKey]
            if (prev == null) {
                groups[compoundKey] = TeacherGroupMark(lastSeenWeek = weekStart, seenWeeks = 1)
            } else if (isLaterWeek(weekStart, prev.lastSeenWeek)) {
                groups[compoundKey] = prev.copy(lastSeenWeek = weekStart, seenWeeks = prev.seenWeeks + 1)
            }
        }
    }

    data class Tier0Mark(val lastSeenWeek: String = "", val exact: Boolean = false)

    /**
     * Группы приоритетного яруса для [query]: совпадение по фамилии, точное — если в
     * запросе есть инициалы и они совпали. Точных совпадений может быть только по
     * нескольким ключам запроса; неточные (тёзки по фамилии) ограничиваются самыми
     * свежими [SURNAME_ONLY_TIER0_CAP] группами, чтобы запрос «Иванов» не заливал
     * ярус десятками чужих групп.
     */
    fun marksForQuery(history: TeacherGroupHistory?, query: String): Map<String, Tier0Mark> {
        if (history == null || query.isBlank()) return emptyMap()
        val queryKeys = TeacherNameCanonicalizer.keys(query)
        if (queryKeys.isEmpty()) return emptyMap()

        val merged = mutableMapOf<String, Tier0Mark>()
        for ((storedKey, groups) in history.byTeacher) {
            val storedSurname = TeacherNameCanonicalizer.surnameOf(storedKey)
            val storedInitials = TeacherNameCanonicalizer.initialsOf(storedKey)
            var surnameMatch = false
            var exact = false
            for (q in queryKeys) {
                if (TeacherNameCanonicalizer.surnameOf(q) != storedSurname) continue
                val qi = TeacherNameCanonicalizer.initialsOf(q)
                if (qi.isEmpty() || storedInitials.isEmpty() || qi == storedInitials) {
                    surnameMatch = true
                    if (qi.isNotEmpty() && qi == storedInitials) exact = true
                }
            }
            if (!surnameMatch) continue
            for ((compound, mark) in groups) {
                val prev = merged[compound]
                merged[compound] = if (prev == null) {
                    Tier0Mark(lastSeenWeek = mark.lastSeenWeek, exact = exact)
                } else {
                    Tier0Mark(
                        lastSeenWeek = if (isLaterWeek(mark.lastSeenWeek, prev.lastSeenWeek)) mark.lastSeenWeek else prev.lastSeenWeek,
                        exact = prev.exact || exact
                    )
                }
            }
        }
        val exactOnes = merged.filterValues { it.exact }
        val surnameOnes = merged.filterValues { !it.exact }.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Tier0Mark>> {
                    weekDate(it.value.lastSeenWeek)?.toEpochDay() ?: Long.MIN_VALUE
                }.thenBy { it.key }
            )
            .take(SURNAME_ONLY_TIER0_CAP)
            .associate { it.key to it.value }
        return exactOnes + surnameOnes
    }

    fun tier0Complete(tier0Ids: Set<String>, fetchedGroupIds: Set<String>): Boolean =
        fetchedGroupIds.containsAll(tier0Ids)

    /** Отсечь отметки старше [cutoffWeekStart] (включительно границу оставляем). */
    fun prune(history: TeacherGroupHistory, cutoffWeekStart: String): TeacherGroupHistory {
        val cutoff = weekDate(cutoffWeekStart) ?: return history
        val byTeacher = history.byTeacher.mapNotNull { (key, groups) ->
            val kept = groups.filter { (_, mark) ->
                weekDate(mark.lastSeenWeek)?.let { !it.isBefore(cutoff) } == true
            }
            kept.takeIf { it.isNotEmpty() }?.let { key to it }
        }.toMap()
        return history.copy(byTeacher = byTeacher)
    }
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
        """^(доц\.?|проф\.?|зав\.?\s*каф\.?|ст\.?\s*преп\.?|преп\.?|кандидат\s+наук|доктор\s+наук)\s+""",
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

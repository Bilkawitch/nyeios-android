package ru.nya.nyeios.data.floormap

import java.util.Locale

/**
 * Нормализация сырой аудитории расписания к виду, который ищет [FloorMapRepository.findRoom]
 * (`312`, `401а`). Возвращает null, если аудитория не относится к главному корпусу:
 * карты есть только для него (этажи 3–4), и чужие `312 (корп. 2)` / `306 (спорт.)`
 * подсвечивать как главные нельзя.
 *
 * Правила:
 * - явно другой корпус (`корп. 2`, `корпус 3`) → null; пометки главного
 *   (`гл.`, `гк`, `главный корпус`, `корпус 1`) отбрасываются;
 * - скобочные пометки, не относящиеся к главному корпусу, → null;
 * - латинские омографы в суффиксе (`312A`) приводятся к кириллице (`312а`);
 * - регистр не важен.
 */
object RoomQueryNormalizer {

    private val LATIN_TO_CYRILLIC = mapOf(
        'a' to 'а', 'b' to 'б', 'c' to 'с', 'e' to 'е', 'h' to 'н',
        'k' to 'к', 'm' to 'м', 'o' to 'о', 'p' to 'р', 't' to 'т',
        'x' to 'х', 'y' to 'у'
    )

    private val CORPUS = Regex("""(корп\.?|корпус|зд\.?|здание|строение)\s*№?\s*0*(\d+)""")
    private val PAREN = Regex("""\(([^)]*)\)""")
    // Суффикс-буква — только вплотную к цифрам или через дефис («401-а»),
    // иначе «312 корпус» съест «к» как суффикс.
    private val LEADING_ROOM = Regex("""^(\d{1,4})(?:([а-яa-z])|-([а-яa-z]))?""")
    private val PREFIX_WORDS = setOf("ауд", "аудитория", "аудит", "каб", "кабинет", "комн", "комната")
    private val MAIN_WORDS = setOf("гл", "гк", "главный", "главном", "главная", "корпус", "корп", "1")

    fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var text = raw.trim().lowercase(Locale.ROOT).replace('ё', 'е')
        text = text.map { LATIN_TO_CYRILLIC[it] ?: it }.joinToString("")

        // Явно другой корпус?
        CORPUS.find(text)?.let { match ->
            if (match.groupValues[2] != "1") return null
        }

        // Скобочные пометки: разрешены только про главный корпус.
        for (paren in PAREN.findAll(text)) {
            val content = paren.groupValues[1]
            val words = content.split(Regex("""[\s.,]+""")).filter { it.isNotEmpty() }
            if (words.isEmpty() || !words.all { it in MAIN_WORDS }) return null
        }
        text = PAREN.replace(text, " ")

        // Снимаем префиксы вида «ауд.», «кабинет» (повторно, на случай «ауд. каб.»).
        var changed = true
        while (changed) {
            changed = false
            val trimmed = text.trim().trimStart('№', ' ').trim()
            val firstWord = trimmed.takeWhile { it.isLetter() }
            val rest = trimmed.removePrefix(firstWord).trimStart('.', ' ', '-')
            if (firstWord in PREFIX_WORDS && trimmed.firstOrNull()?.isDigit() == false) {
                // Префикс снимаем, только если после него (в итоге) есть номер.
                if (rest.any { it.isDigit() }) {
                    text = rest
                    changed = true
                }
            } else if (trimmed.firstOrNull()?.isDigit() == true) {
                text = trimmed
                changed = true
                break
            } else {
                text = trimmed
            }
        }

        val match = LEADING_ROOM.find(text.trim()) ?: return null
        val digits = match.groupValues[1]
        val letter = match.groupValues[2].ifEmpty { match.groupValues[3] }
        val tail = text.trim().substring(match.value.length)
            .split(Regex("""[\s.,;()\-]+"""))
            .filter { it.isNotEmpty() }
        // Хвост разрешён только из служебных пометок главного корпуса/префиксов.
        if (tail.any { it !in PREFIX_WORDS && it !in MAIN_WORDS }) return null
        return digits + letter
    }
}

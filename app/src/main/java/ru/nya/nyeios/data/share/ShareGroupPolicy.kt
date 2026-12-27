package ru.nya.nyeios.data.share

/**
 * Проверка соответствия группы получателя группе отправителя.
 *
 * Получатель уже «зарегистрирован» в какой-то группе (кэш расписания или история баллов).
 * Если группа отправителя (в расписании и/или конверте истории) не совпадает с ней,
 * приём данных отклоняется.
 *
 * Правила:
 * - пустая/неизвестная группа получателя — не блокируем;
 * - пустая группа у отправителя — сравнивать не с чем, не блокируем;
 * - сравнение trim + case-insensitive;
 * - если в payload есть несколько групп и хотя бы одна не совпадает с группой
 *   получателя — отклоняем весь пакет.
 */
object ShareGroupPolicy {

    fun senderGroups(payload: SharePayload): Set<String> =
        listOfNotNull(payload.schedule?.group, payload.scoreHistory?.group)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun isMismatch(payload: SharePayload, ownGroup: String?): Boolean {
        val own = ownGroup?.trim().orEmpty()
        if (own.isEmpty()) return false
        val groups = senderGroups(payload)
        if (groups.isEmpty()) return false
        return groups.any { !it.equals(own, ignoreCase = true) }
    }
}

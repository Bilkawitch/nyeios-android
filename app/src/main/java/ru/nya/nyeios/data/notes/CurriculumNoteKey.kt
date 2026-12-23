package ru.nya.nyeios.data.notes

import ru.nya.nyeios.data.model.CurriculumControlType
import java.security.MessageDigest
import java.util.Locale

/**
 * Канонический ключ заметки БРС: семестр + тип контроля + нормализованная дисциплина.
 *
 * Нормализация дисциплины: trim, lower-case, `ё -> е`, любые не-буквы/не-цифры
 * схлопываются в `_`, ведущие/хвостовые `_` убираются. Длинные названия не
 * склеиваются по префиксу: берутся первые 48 символов slug + 8 hex-символов
 * SHA-256 от полного slug.
 */
object CurriculumNoteKey {

    private const val SUBJECT_SLUG_MAX_LENGTH = 48
    private const val HASH_HEX_LENGTH = 8

    fun buildKey(
        termNum: Int,
        subject: String,
        controlCategory: CurriculumControlType
    ): String {
        val slug = canonicalSubject(subject)
        val subjectPart = "${slug.take(SUBJECT_SLUG_MAX_LENGTH)}_${shortSha256Hex8(slug)}"
        return "brs_${termNum}_${controlCategory.name.lowercase(Locale.ROOT)}_$subjectPart"
    }

    /**
     * Приводит название дисциплины к устойчивому slug без хвостовых разделителей.
     */
    fun canonicalSubject(raw: String): String {
        val normalized = raw.trim()
            .lowercase(Locale.ROOT)
            .replace('ё', 'е')
        val out = StringBuilder(normalized.length)
        var pendingSeparator = false
        for (ch in normalized) {
            if (ch.isLetterOrDigit()) {
                if (pendingSeparator && out.isNotEmpty()) out.append('_')
                out.append(ch)
                pendingSeparator = false
            } else {
                pendingSeparator = true
            }
        }
        return out.toString()
    }

    private fun shortSha256Hex8(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        val hex = StringBuilder(HASH_HEX_LENGTH)
        for (i in 0 until HASH_HEX_LENGTH / 2) {
            val byte = digest[i].toInt() and 0xFF
            hex.append("0123456789abcdef"[byte ushr 4])
            hex.append("0123456789abcdef"[byte and 0x0F])
        }
        return hex.toString()
    }
}

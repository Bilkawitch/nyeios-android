package ru.nya.nyeios.data.notes

import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.ui.notes.editor.RichTextFormatter

/**
 * Domain-модель заметки к дисциплине учебного плана (БРС).
 *
 * Заметка — самостоятельная сущность с форматированным текстом: без фотографий,
 * без напоминаний и без привязки к конкретной паре расписания.
 */
data class CurriculumNote(
    val key: String,
    val termNum: Int,
    val termTitle: String = "",
    val subject: String,
    val controlType: String = "",
    val controlCategory: CurriculumControlType = CurriculumControlType.OTHER,
    val rawText: String = "",
    val plainSnippet: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    /** Детерминированный хэштег-проекция дисциплины; метаданные, не контент. */
    val subjectTag: String?
        get() = LessonTag.fromSubject(subject.orEmpty())

    /**
     * Заметка считается непустой, только если в разметке есть реальный текст.
     * Пустые HTML-теги вроде `<b></b>` видимым содержимым не считаются.
     */
    val hasVisibleContent: Boolean
        get() {
            val html = rawText.orEmpty()
            return html.isNotBlank() && RichTextFormatter.extractPlainSnippet(html).isNotBlank()
        }

    /**
     * Защита от null-полей после десериализации Gson (он умеет обходить конструктор).
     */
    fun normalized(): CurriculumNote {
        val safeCategory = (controlCategory as CurriculumControlType?) ?: CurriculumControlType.OTHER
        return copy(
            key = key.orEmpty(),
            termNum = termNum,
            termTitle = termTitle.orEmpty(),
            subject = subject.orEmpty(),
            controlType = controlType.orEmpty(),
            controlCategory = safeCategory,
            rawText = rawText.orEmpty(),
            plainSnippet = plainSnippet.orEmpty()
        )
    }
}

package ru.nya.nyeios

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ru.nya.nyeios.data.model.CurriculumControlType
import ru.nya.nyeios.data.notes.CurriculumNote
import ru.nya.nyeios.data.notes.CurriculumNoteKey
import ru.nya.nyeios.data.notes.CurriculumNotesRepository
import java.io.File

class CurriculumNotesRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun storageFile(): File = File(tempFolder.root, CurriculumNotesRepository.FILE_NAME)

    private fun newRepository(): CurriculumNotesRepository =
        CurriculumNotesRepository(storageFile())

    private fun note(
        termNum: Int = 2,
        termTitle: String = "2 семестр",
        subject: String = "Физика",
        controlType: String = "Экзамен",
        controlCategory: CurriculumControlType = CurriculumControlType.EXAM,
        rawText: String = "<b>Конспект</b>",
        plainSnippet: String = "Конспект",
        key: String = ""
    ): CurriculumNote = CurriculumNote(
        key = key,
        termNum = termNum,
        termTitle = termTitle,
        subject = subject,
        controlType = controlType,
        controlCategory = controlCategory,
        rawText = rawText,
        plainSnippet = plainSnippet,
        updatedAt = 123456789L
    )

    @Test
    fun fileNameIsDedicatedForCurriculumNotes() {
        assertEquals("curriculum_notes.json", CurriculumNotesRepository.FILE_NAME)
    }

    @Test
    fun saveNote_storesUnderCanonicalKeyAndUpdatesFlow() {
        val repository = newRepository()
        val input = note(key = "ignored_key")
        val canonicalKey = CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.EXAM)

        repository.saveNote(input)

        val stored = repository.getNote(canonicalKey)
        assertNotNull(stored)
        assertEquals(canonicalKey, stored!!.key)
        assertEquals("<b>Конспект</b>", stored.rawText)
        assertEquals("2 семестр", stored.termTitle)
        assertEquals(CurriculumControlType.EXAM, stored.controlCategory)
        assertNull(repository.getNote("ignored_key"))
        assertTrue(repository.notesFlow.value.containsKey(canonicalKey))
    }

    @Test
    fun saveNote_alwaysRecomputesKeyFromFields() {
        val repository = newRepository()
        val canonicalKey = CurriculumNoteKey.buildKey(
            termNum = 1,
            subject = "Химия",
            controlCategory = CurriculumControlType.TEST
        )
        repository.saveNote(
            note(
                termNum = 1,
                subject = "Химия",
                controlType = "Зачёт",
                controlCategory = CurriculumControlType.TEST,
                key = "totally_wrong_key"
            )
        )

        assertNull(repository.getNote("totally_wrong_key"))
        val stored = repository.getNote(canonicalKey)
        assertNotNull(stored)
        assertEquals(canonicalKey, stored!!.key)
    }

    @Test
    fun saveNote_persistsAndReloadsInNewInstance() = runBlocking {
        val first = newRepository()
        val physicsKey = CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.EXAM)
        val mathKey = CurriculumNoteKey.buildKey(2, "Математика", CurriculumControlType.TEST)
        first.saveNote(note(rawText = "<b>Конспект</b> <mark>важно</mark>", plainSnippet = "Конспект важно"))
        first.saveNote(
            note(
                subject = "Математика",
                controlType = "Зачёт",
                controlCategory = CurriculumControlType.TEST,
                rawText = "<i>Формулы</i>",
                plainSnippet = "Формулы"
            )
        )
        first.persistSync()
        assertTrue("Файл curriculum_notes.json должен быть создан", storageFile().isFile)

        val reloaded = newRepository()
        val physics = reloaded.getNote(physicsKey)
        val math = reloaded.getNote(mathKey)
        assertNotNull(physics)
        assertNotNull(math)
        assertEquals("<b>Конспект</b> <mark>важно</mark>", physics!!.rawText)
        assertEquals("Физика", physics.subject)
        assertEquals(CurriculumControlType.EXAM, physics.controlCategory)
        assertEquals("<i>Формулы</i>", math!!.rawText)
        assertEquals(CurriculumControlType.TEST, math.controlCategory)
        assertEquals(2, reloaded.notesFlow.value.size)
    }

    @Test
    fun saveNote_blankTextDeletesExistingNote() {
        val repository = newRepository()
        val key = CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.EXAM)
        repository.saveNote(note())
        assertNotNull(repository.getNote(key))

        repository.saveNote(note(rawText = "   ", plainSnippet = ""))

        assertNull(repository.getNote(key))
        assertFalse(repository.notesFlow.value.containsKey(key))
    }

    @Test
    fun saveNote_emptyHtmlTagsCountAsEmptyAndDeleteNote() = runBlocking {
        val repository = newRepository()
        val key = CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.EXAM)
        repository.saveNote(note())
        assertNotNull(repository.getNote(key))

        val emptyHtml = note(rawText = "<b></b>  <i> </i>", plainSnippet = "")
        assertFalse(emptyHtml.hasVisibleContent)
        repository.saveNote(emptyHtml)
        assertNull(repository.getNote(key))

        repository.persistSync()
        val reloaded = newRepository()
        assertNull(reloaded.getNote(key))
    }

    @Test
    fun saveNote_onlyTagsWithPlainTextRemainsVisible() {
        val htmlNote = note(rawText = "<b>Задача 1</b>", plainSnippet = "Задача 1")
        assertTrue(htmlNote.hasVisibleContent)
        assertFalse(note(rawText = "<u> </u>").hasVisibleContent)
        assertFalse(note(rawText = "").hasVisibleContent)
    }

    @Test
    fun deleteNote_removesFromMapFlowAndDisk() = runBlocking {
        val repository = newRepository()
        val key = CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.EXAM)
        repository.saveNote(note())
        repository.persistSync()

        repository.deleteNote(key)

        assertNull(repository.getNote(key))
        assertTrue(repository.notesFlow.value.isEmpty())
        repository.persistSync()
        val reloaded = newRepository()
        assertNull(reloaded.getNote(key))
        assertTrue(reloaded.notesFlow.value.isEmpty())
    }

    @Test
    fun saveNote_sameSubjectDifferentCategoryOrTermAreSeparateNotes() {
        val repository = newRepository()
        repository.saveNote(note(termNum = 2, controlCategory = CurriculumControlType.EXAM, rawText = "экзамен"))
        repository.saveNote(
            note(
                termNum = 2,
                controlType = "Зачёт",
                controlCategory = CurriculumControlType.TEST,
                rawText = "зачёт"
            )
        )
        repository.saveNote(note(termNum = 3, controlCategory = CurriculumControlType.EXAM, rawText = "3 семестр"))

        assertEquals(3, repository.notesFlow.value.size)
        assertEquals(
            "экзамен",
            repository.getNote(CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.EXAM))?.rawText
        )
        assertEquals(
            "зачёт",
            repository.getNote(CurriculumNoteKey.buildKey(2, "Физика", CurriculumControlType.TEST))?.rawText
        )
        assertEquals(
            "3 семестр",
            repository.getNote(CurriculumNoteKey.buildKey(3, "Физика", CurriculumControlType.EXAM))?.rawText
        )
    }

    @Test
    fun loadFromDisk_toleratesNullFieldsFromGson() {
        val termNum = 2
        val subject = "Физика"
        val canonicalKey = CurriculumNoteKey.buildKey(termNum, subject, CurriculumControlType.OTHER)
        storageFile().writeText(
            """
            [
              {
                "termNum": $termNum,
                "subject": "$subject",
                "controlType": null,
                "controlCategory": null,
                "rawText": "<b>Текст</b>",
                "plainSnippet": null
              }
            ]
            """.trimIndent(),
            Charsets.UTF_8
        )

        val repository = newRepository()
        val loaded = repository.getNote(canonicalKey)
        assertNotNull(loaded)
        assertEquals("<b>Текст</b>", loaded!!.rawText)
        assertEquals("", loaded.plainSnippet)
        assertEquals("", loaded.termTitle)
        assertEquals(CurriculumControlType.OTHER, loaded.controlCategory)
    }

    @Test
    fun loadFromDisk_skipsEmptyAndRecomputesNonCanonicalKeys() = runBlocking {
        val subject = "Физика"
        val canonicalKey = CurriculumNoteKey.buildKey(2, subject, CurriculumControlType.EXAM)
        storageFile().writeText(
            """
            [
              {
                "key": "legacy_key",
                "termNum": 2,
                "subject": "$subject",
                "controlType": "Экзамен",
                "controlCategory": "EXAM",
                "rawText": "<b>Живая</b>",
                "plainSnippet": "Живая"
              },
              {
                "key": "empty",
                "termNum": 2,
                "subject": "$subject",
                "controlCategory": "EXAM",
                "rawText": "<b></b>",
                "plainSnippet": ""
              }
            ]
            """.trimIndent(),
            Charsets.UTF_8
        )

        val repository = newRepository()
        assertNull(repository.getNote("legacy_key"))
        val loaded = repository.getNote(canonicalKey)
        assertNotNull(loaded)
        assertEquals(canonicalKey, loaded!!.key)
        assertEquals(1, repository.notesFlow.value.size)
    }

    @Test
    fun loadFromDisk_corruptedFileStartsEmpty() {
        storageFile().writeText("{ not valid json", Charsets.UTF_8)
        val repository = newRepository()
        assertTrue(repository.notesFlow.value.isEmpty())
    }
}

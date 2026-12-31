package io.github.expressivevulcan.ui.journal

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.ui.teachers.TeacherLists
import io.github.expressivevulcan.ui.teachers.TeacherRow
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking

class MailTest {
    @Test
    fun plainTextStaysPlainAndTypedMarkupIsLiteral() {
        val plain = "Zażółć gęślą jaźń\nДякую!"
        assertEquals(plain, StyledBody(plain).encode())
        val typed = "<b> &amp; </b> \n <script>test</script>"
        val encoded = StyledBody(typed).encode()
        assertFalse("<script>" in encoded)
        assertFalse("<b>" in encoded)
        assertEquals(typed, StyledBody.draft(encoded).text)
    }

    @Test
    fun mixedStylesSurviveOverlapReverseSelectionAndReopening() {
        val original = StyledBody("abc def\n  gh")
            .toggle(TextRange(0, 7), Emphasis.Bold)
            .toggle(TextRange(7, 4), Emphasis.Italic)
            .toggle(TextRange(5, 6), Emphasis.Underline)
        val restored = StyledBody.draft(original.encode())
        assertEquals(original.text, restored.text)
        assertEquals(original.encode(), restored.encode())
        assertEquals(1, restored.style(TextRange(0, 7)))
        assertEquals(3, restored.style(TextRange(4, 7)))
        assertEquals(7, restored.style(TextRange(5, 6)))
        val normal = restored.toggle(TextRange(0, 7), Emphasis.Bold)
        assertEquals(0, normal.style(TextRange(0, 4)))
        assertEquals(6, normal.style(TextRange(5, 6)))
    }

    @Test
    fun replacementAndDeletionPreserveFormatsOutsideTheEdit() {
        val initial = StyledBody("aaa").toggle(TextRange(2, 3), Emphasis.Italic)
        val inserted = initial.edit("aaaa", TextRange(1), TextRange(2), Emphasis.Bold.bit)
        assertEquals(1, inserted.style(TextRange(1, 2)))
        assertEquals(0, inserted.style(TextRange(2, 3)))
        assertEquals(2, inserted.style(TextRange(3, 4)))
        val deleted = inserted.edit("aaa", TextRange(3), TextRange(2), 0)
        assertEquals(2, deleted.style(TextRange(2, 3)))
        val updated = deleted.edit("a🙂a", TextRange(2, 1), TextRange(3), Emphasis.Underline.bit)
        assertEquals(4, updated.style(TextRange(1, 3)))
        assertEquals(2, updated.style(TextRange(3, 4)))
    }

    @Test
    fun typingModeAndSelectionChangesDoNotStoreEmptyTags() {
        val editor = MessageEditor("")
        val writes = mutableListOf<String>()
        editor.format(Emphasis.Bold, writes::add)
        assertTrue(writes.isEmpty())
        editor.update(TextFieldValue("Hello", TextRange(5)), writes::add)
        assertEquals(listOf("<div><b>Hello</b></div>"), writes)
        editor.update(TextFieldValue("Hello", TextRange(0, 5)), writes::add)
        editor.format(Emphasis.Bold, writes::add)
        assertEquals(listOf("<div><b>Hello</b></div>", "Hello"), writes)
    }

    @Test
    fun ambiguousTeacherNamesStaySeparateAndCannotBeAutoAddressed() {
        val directory = listOf(MailAddress("1", "ŁUKASZ JAN [JŁ] - P - (ZSŁ)", "P"), MailAddress("2", "ŁUKASZ JAN [ŁJ] - P - (ZSŁ)", "P"))
        assertNull(directory.teacher("Lukasz Jan"))
        assertEquals("1", directory.take(1).teacher("Lukasz Jan")?.key)
        val teachers = TeacherLists(listOf(TeacherRow("Łukasz Jan", listOf("IT"), null)), emptyList())
        val picker = recipientLists(teachers, directory)
        assertEquals(listOf("1", "2"), picker.yours.map { it.addressKey })
        assertEquals(listOf("IT", "ŁJ"), picker.yours.last().subjects)
        assertEquals(listOf("Jan Łukasz", "Jan Łukasz"), picker.yours.map { it.name })
    }

    @Test
    fun pupilsAndParentsAreFoundByNameAndKeepTheirRegisterLabel() {
        val pupil = MailAddress("3", "Nowak Ewa - U - (ZSŁ)", "U")
        assertEquals(pupil, listOf(pupil).teacher("Ewa Nowak"))
        val row = recipientLists(null, listOf(pupil)).others.single()
        assertEquals("Ewa Nowak", row.name)
        assertTrue(row.subjects.isEmpty())
        assertEquals("Ewa Nowak", JournalEntry(Shelf.Inbox, "abc", "Hi", people = listOf(pupil)).names())
    }

    @Test
    fun unreadOverrideOnlyAffectsReadableInboxEntries() {
        val message = JournalEntry(Shelf.Inbox, "abc", "Hi", unread = true)
        val read = setOf("read:abc")
        val unread = read + "unread:abc"
        assertTrue(message.isUnread(emptySet()))
        assertFalse(message.isUnread(read))
        assertTrue(message.isUnread(unread))
        assertFalse(message.copy(shelf = Shelf.Trash).isUnread(unread))
        assertFalse(message.copy(withdrawn = true).isUnread(unread))
    }

    @Test
    fun searchMatchesBodyAndAttachmentAcrossAccentsButExcludesWithdrawnText() = runBlocking {
        val message = JournalEntry(Shelf.Inbox, "1", "Powrót", "Zbiórka o 8:15 pod szkołą",
            attachments = listOf(io.github.expressivevulcan.hebe.Attachment("Bilet", "https://example.org")))
        val search = JournalSearch(listOf(message, message.copy(id = "2", withdrawn = true)))
        assertEquals(listOf(message), search.find("Powrot SZKOLA bilet"))
        assertEquals(listOf(message), search.find("zbiorka"))
        assertTrue(search.find("unknown").isEmpty())
    }
}

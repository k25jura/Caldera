package io.github.expressivevulcan.ui.teachers

import io.github.expressivevulcan.data.db.TeacherEntity
import io.github.expressivevulcan.ui.grade
import io.github.expressivevulcan.ui.lesson
import org.junit.Assert.assertEquals
import org.junit.Test

class TeacherListTest {

    private fun taught(id: Int, teacher: String?, subject: String) =
        lesson(id).copy(teacherName = teacher, subjectName = subject)

    private fun staff(
        id: Int,
        display: String?,
        description: String? = null,
        name: String? = null,
        surname: String? = null,
    ) = TeacherEntity(id, name, surname, display, description)

    @Test
    fun lessonTeachersComeFirstWithTheirSubjects() {
        val lists = teacherLists(
            lessons = listOf(taught(1, "Zieliński Piotr", "Fizyka"), taught(2, "Zieliński Piotr", "Chemia")),
            grades = listOf(
                grade(3, "Fizyka").copy(teacherName = "Zieliński Piotr"),
                grade(4, "Biologia").copy(teacherName = "Adamska Ewa"),
            ),
            staff = emptyList(),
        )
        assertEquals(listOf("Adamska Ewa", "Zieliński Piotr"), lists.yours.map { it.name })
        assertEquals(listOf("Chemia", "Fizyka"), lists.yours[1].subjects)
        assertEquals(listOf("Biologia"), lists.yours[0].subjects)
    }

    @Test
    fun differentSpellingsMatchOnce() {
        val lists = teacherLists(
            lessons = listOf(taught(1, "Nowak Anna", "Historia")),
            grades = listOf(grade(2, "WOS").copy(teacherName = "anna  nowak")),
            staff = listOf(staff(7, "Anna  Nowak", "Wychowawca")),
        )
        assertEquals(listOf(TeacherRow("Anna Nowak", listOf("Historia", "WOS"), "Wychowawca")), lists.yours)
        assertEquals(emptyList<TeacherRow>(), lists.others)
    }

    @Test
    fun unknownStaffNameStillShows() {
        val lists = teacherLists(listOf(taught(1, "Kowalski Jan", "Muzyka")), emptyList(), listOf(staff(1, "Anna Nowak")))
        assertEquals(listOf(TeacherRow("Kowalski Jan", listOf("Muzyka"), null)), lists.yours)
    }

    @Test
    fun staffNotTeachingYouAreOthersWithRoles() {
        val lists = teacherLists(
            lessons = listOf(taught(1, "Anna Nowak", "Historia")),
            grades = emptyList(),
            staff = listOf(
                staff(1, "Nowak Anna", "Nauczyciel"),
                staff(2, "Jan Żak", "Dyrektor"),
                staff(3, null, "Pedagog", name = "Ewa", surname = "Łuk"),
                staff(4, "  ", null),
            ),
        )
        assertEquals(
            listOf(TeacherRow("Ewa Łuk", emptyList(), "Pedagog"), TeacherRow("Jan Żak", emptyList(), "Dyrektor")),
            lists.others,
        )
    }

    @Test
    fun searchFindsASubjectIgnoringDiacritics() {
        val lists = teacherLists(
            listOf(taught(1, "Anna Nowak", "Język polski"), taught(2, "Jan Kos", "Fizyka")),
            emptyList(),
            listOf(staff(1, "Ewa Łuk", "Pedagog")),
        )
        assertEquals(listOf("Anna Nowak"), lists.search("jezyk").yours.map { it.name })
        assertEquals(emptyList<TeacherRow>(), lists.search("jezyk").others)
    }

    @Test
    fun searchFindsAName() {
        val lists = teacherLists(listOf(taught(1, "Anna Nowak", "Historia")), emptyList(), listOf(staff(1, "Ewa Łuk")))
        assertEquals(listOf("Ewa Łuk"), lists.search("LUK").others.map { it.name })
        assertEquals(listOf("Anna Nowak"), lists.search("nowak anna").yours.map { it.name })
    }

    @Test
    fun blankSearchReturnsAll() {
        val lists = teacherLists(listOf(taught(1, "Anna Nowak", "Historia")), emptyList(), listOf(staff(1, "Ewa Łuk")))
        assertEquals(lists, lists.search("  "))
    }
}

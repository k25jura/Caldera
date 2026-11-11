package io.github.expressivevulcan.ui.teachers

import io.github.expressivevulcan.data.db.LessonStatus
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

    @Test
    fun oneStaffMemberReachedByTwoSpellingsIsOneRow() {
        val lists = teacherLists(
            lessons = listOf(taught(1, "Anna Nowak", "Historia"), taught(2, "Nowak Anna Maria", "WOS")),
            grades = emptyList(),
            staff = listOf(staff(1, "Nowak Anna Maria", "Nauczyciel", name = "Anna", surname = "Nowak")),
        )
        assertEquals(listOf(TeacherRow("Nowak Anna Maria", listOf("Historia", "WOS"), "Nauczyciel")), lists.yours)
        assertEquals(emptyList<TeacherRow>(), lists.others)
    }

    @Test
    fun matchedRowsSortBySurnameFieldAndUnmatchedByLastWord() {
        val lists = teacherLists(
            lessons = listOf(taught(1, "Nowak Anna", "Historia"), taught(2, "Jan Kos", "Fizyka"), taught(3, "Ewa Zet", "Chemia")),
            grades = emptyList(),
            staff = listOf(staff(1, "Nowak Anna", name = "Anna", surname = "Nowak")),
        )
        assertEquals(listOf("Jan Kos", "Nowak Anna", "Ewa Zet"), lists.yours.map { it.name })
    }

    @Test
    fun subjectsMergeAndSortIgnoringCaseAndDiacritics() {
        val lists = teacherLists(
            listOf(taught(1, "Anna Nowak", "Żywienie"), taught(2, "Anna Nowak", "Fizyka"), taught(3, "Anna Nowak", "fizyka"), taught(4, "Anna Nowak", "Zoologia")),
            emptyList(),
            emptyList(),
        )
        assertEquals(listOf("Fizyka", "Zoologia", "Żywienie"), lists.yours.single().subjects)
    }

    @Test
    fun threeWordNameMatchesInAnyOrder() {
        val lists = teacherLists(listOf(taught(1, "Anna Maria Nowak", "Historia")), emptyList(), listOf(staff(1, "Nowak Maria Anna", "Dyrektor")))
        assertEquals(listOf(TeacherRow("Nowak Maria Anna", listOf("Historia"), "Dyrektor")), lists.yours)
    }

    @Test
    fun searchCanMatchInBothLists() {
        val lists = teacherLists(listOf(taught(1, "Anna Nowak", "Historia")), emptyList(), listOf(staff(1, "Adam Nowicki")))
        val found = lists.search("now")
        assertEquals(listOf("Anna Nowak"), found.yours.map { it.name })
        assertEquals(listOf("Adam Nowicki"), found.others.map { it.name })
    }

    @Test
    fun searchWordsMayMatchANameAndASubject() {
        val lists = teacherLists(
            listOf(taught(1, "Anna Nowak", "Język polski"), taught(2, "Jan Kos", "Język polski")),
            emptyList(),
            emptyList(),
        )
        assertEquals(listOf("Anna Nowak"), lists.search("nowak jezyk").yours.map { it.name })
    }

    @Test
    fun substituteTeachersAreNotYours() {
        val lists = teacherLists(
            lessons = listOf(
                taught(1, "Anna Nowak", "Historia"),
                taught(2, "Jan Kos", "Historia").copy(status = LessonStatus.Substituted),
            ),
            grades = emptyList(),
            staff = listOf(staff(1, "Anna Nowak", "Nauczyciel"), staff(2, "Kos Jan", "Bibliotekarz")),
        )
        assertEquals(listOf(TeacherRow("Anna Nowak", listOf("Historia"), "Nauczyciel")), lists.yours)
        assertEquals(listOf(TeacherRow("Kos Jan", emptyList(), "Bibliotekarz")), lists.others)
    }

    @Test
    fun substituteNotOnStaffIsLeftOut() {
        val lists = teacherLists(
            lessons = listOf(
                taught(1, "Anna Nowak", "Historia"),
                taught(2, "Jan Kos", "Fizyka").copy(status = LessonStatus.Substituted),
            ),
            grades = emptyList(),
            staff = emptyList(),
        )
        assertEquals(listOf(TeacherRow("Anna Nowak", listOf("Historia"), null)), lists.yours)
        assertEquals(emptyList<TeacherRow>(), lists.others)
    }

    @Test
    fun plannedTeacherOfASubstitutedLessonStaysYours() {
        val lists = teacherLists(
            lessons = listOf(
                taught(1, "Anna Nowak", "Historia"),
                taught(2, "Anna Nowak", "Historia").copy(status = LessonStatus.Substituted, teacherName = "Jan Kos"),
                taught(3, "Anna Nowak", "Plastyka").copy(status = LessonStatus.Substituted),
                taught(4, "Anna Nowak", "Muzyka").copy(status = LessonStatus.Changed),
            ),
            grades = listOf(grade(5, "WOS").copy(teacherName = "Nowak Anna")),
            staff = emptyList(),
        )
        assertEquals(listOf(TeacherRow("Anna Nowak", listOf("Historia", "WOS"), null)), lists.yours)
        assertEquals(emptyList<TeacherRow>(), lists.others)
    }
}

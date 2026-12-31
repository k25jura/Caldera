package io.github.expressivevulcan.ui.teachers

import io.github.expressivevulcan.data.MailRole
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.TeacherEntity
import io.github.expressivevulcan.data.properName
import java.text.Normalizer
import java.util.Locale

/** One teacher as the page shows them. [role] is VULCAN's description, null for a name only lessons give. */
data class TeacherRow(
    val name: String,
    val subjects: List<String>,
    val role: String?,
    val addressKey: String? = null,
    /** Set in the address book for someone who is not a teacher. */
    val mailRole: MailRole? = null,
    val pupil: String? = null,
)

/** [yours] teach this pupil, [others] are the rest of the school's staff. */
data class TeacherLists(val yours: List<TeacherRow>, val others: List<TeacherRow>)

/**
 * Teachers named on planned [lessons] and on [grades] come first with their subjects. Only
 * [LessonStatus.Planned] lessons count, because a changed lesson names its substitute, who doesn't
 * teach this pupil: such a teacher is among [TeacherLists.others] when on staff, else left out.
 * A name is matched to [staff] as text through [nameKey], so "Nowak Anna" and "Anna Nowak" are one
 * teacher, and every spelling of one staff member joins a single row. Staff nobody here names are [TeacherLists.others]. Both lists
 * are sorted by surname, the staff's own field when there is one, else the last word of the name.
 */
fun teacherLists(
    lessons: List<LessonEntity>,
    grades: List<GradeEntity>,
    staff: List<TeacherEntity>,
): TeacherLists {
    val named = LinkedHashMap<String, String>()
    val subjects = HashMap<String, MutableMap<String, String>>()
    fun note(teacher: String?, subject: String?) {
        val name = teacher?.collapsed().orEmpty()
        if (name.isEmpty()) return
        val key = nameKey(name)
        named.getOrPut(key) { name }
        val subjectName = subject?.collapsed().orEmpty()
        if (subjectName.isNotEmpty()) subjects.getOrPut(key) { mutableMapOf() }.putIfAbsent(searchText(subjectName), subjectName)
    }
    lessons.filter { it.status == LessonStatus.Planned }.forEach { note(it.teacherName, it.subjectName) }
    grades.forEach { note(it.teacherName, it.subjectName) }

    val school = LinkedHashMap<String, Listed>()
    val alias = HashMap<String, String>()
    for (member in staff) {
        val parts = listOfNotNull(member.name, member.surname).joinToString(" ").collapsed()
        val display = member.displayName?.collapsed().orEmpty().ifEmpty { parts }
        if (display.isEmpty()) continue
        val key = nameKey(display)
        val role = member.description?.trim()?.ifEmpty { null }
        school.getOrPut(key) { Listed(display, role, member.surname?.collapsed()?.ifEmpty { null }, emptyMap()) }
        // The display name can differ from name and surname, so either one finds the member.
        if (parts.isNotEmpty()) alias.putIfAbsent(nameKey(parts), key)
    }
    fun staffKey(key: String): String? = if (key in school) key else alias[key]

    val yours = LinkedHashMap<String, Listed>()
    for ((key, lessonName) in named) {
        val found = staffKey(key)
        val group = found ?: key
        val base = yours[group] ?: (found?.let { school.getValue(it) } ?: Listed(lessonName, null, null, emptyMap()))
        yours[group] = base.copy(subjects = base.subjects + subjects[key].orEmpty())
    }
    val others = school.filterKeys { it !in yours }.values
    return TeacherLists(yours.values.sortedBySurname(), others.sortedBySurname())
}

/** Keeps the rows whose name or subjects contain every word of [query], ignoring case and diacritics. */
fun TeacherLists.search(query: String): TeacherLists {
    val words = searchText(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return this
    fun TeacherRow.matches(): Boolean {
        val text = searchText((listOfNotNull(name, role) + subjects).joinToString(" "))
        return words.all { it in text }
    }
    return TeacherLists(yours.filter { it.matches() }, others.filter { it.matches() })
}

/**
 * The words of [name] sorted, lowercased and stripped of diacritics, with ł as l, joined by single
 * spaces, so the same person matches whichever order or spacing the name arrives in.
 */
fun nameKey(name: String): String =
    searchText(name).split(' ').filter { it.isNotEmpty() }.sorted().joinToString(" ")

/** A teacher before it becomes a row. [subjects] maps the plain form of each subject to its spelling. */
private data class Listed(val name: String, val role: String?, val surname: String?, val subjects: Map<String, String>) {
    fun row() = TeacherRow(properName(name), subjects.toSortedMap().values.toList(), role)
}

private val MARKS = Regex("\\p{Mn}+")
private val SPACES = Regex("\\s+")

internal fun searchText(text: String): String =
    Normalizer.normalize(text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(MARKS, "")
        .replace("ł", "l")
        .replace(SPACES, " ")

private fun String.collapsed(): String = trim().replace(SPACES, " ")

private fun Collection<Listed>.sortedBySurname(): List<TeacherRow> =
    sortedWith(compareBy({ searchText(it.surname ?: it.name.substringAfterLast(' ')) }, { nameKey(it.name) })).map { it.row() }

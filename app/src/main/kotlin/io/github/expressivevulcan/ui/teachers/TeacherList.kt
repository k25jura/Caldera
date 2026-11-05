package io.github.expressivevulcan.ui.teachers

import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.TeacherEntity
import java.text.Normalizer
import java.util.Locale

/** One teacher as the page shows them. [role] is VULCAN's description, null for a name only lessons give. */
data class TeacherRow(val name: String, val subjects: List<String>, val role: String?)

/** [yours] teach this pupil, [others] are the rest of the school's staff. */
data class TeacherLists(val yours: List<TeacherRow>, val others: List<TeacherRow>)

/**
 * Teachers named on [lessons] and [grades] come first with their subjects. A name is matched to [staff]
 * as text through [nameKey], so "Nowak Anna" and "Anna Nowak" are one teacher. Staff nobody here names
 * are [TeacherLists.others]. Both lists are sorted by surname.
 */
fun teacherLists(
    lessons: List<LessonEntity>,
    grades: List<GradeEntity>,
    staff: List<TeacherEntity>,
): TeacherLists {
    val named = LinkedHashMap<String, String>()
    val subjects = HashMap<String, MutableSet<String>>()
    fun note(teacher: String?, subject: String?) {
        val name = teacher?.collapsed().orEmpty()
        if (name.isEmpty()) return
        val key = nameKey(name)
        named.getOrPut(key) { name }
        val subjectName = subject?.collapsed().orEmpty()
        if (subjectName.isNotEmpty()) subjects.getOrPut(key) { mutableSetOf() }.add(subjectName)
    }
    lessons.forEach { note(it.teacherName, it.subjectName) }
    grades.forEach { note(it.teacherName, it.subjectName) }

    val school = LinkedHashMap<String, TeacherRow>()
    val alias = HashMap<String, String>()
    for (member in staff) {
        val display = member.displayName?.collapsed().orEmpty().ifEmpty {
            listOfNotNull(member.name, member.surname).joinToString(" ").collapsed()
        }
        if (display.isEmpty()) continue
        val key = nameKey(display)
        school.getOrPut(key) { TeacherRow(display, emptyList(), member.description?.trim()?.ifEmpty { null }) }
        // The display name can differ from name and surname, so either one finds the member.
        val parts = listOfNotNull(member.name, member.surname).joinToString(" ").collapsed()
        if (parts.isNotEmpty()) alias.putIfAbsent(nameKey(parts), key)
    }
    fun staffKey(key: String): String? = if (key in school) key else alias[key]

    val yours = named.map { (key, lessonName) ->
        val found = staffKey(key)?.let { school[it] }
        TeacherRow(
            name = found?.name ?: lessonName,
            subjects = subjects[key].orEmpty().sortedWith(String.CASE_INSENSITIVE_ORDER),
            role = found?.role,
        )
    }
    val taken = named.keys.mapNotNull { staffKey(it) }.toSet()
    val others = school.filterKeys { it !in taken }.values.toList()
    return TeacherLists(yours.sortedBySurname(), others.sortedBySurname())
}

/** Keeps the rows whose name or subjects contain every word of [query], ignoring case and diacritics. */
fun TeacherLists.search(query: String): TeacherLists {
    val words = plain(query).split(' ').filter { it.isNotEmpty() }
    if (words.isEmpty()) return this
    fun TeacherRow.matches(): Boolean {
        val text = plain((listOf(name) + subjects).joinToString(" "))
        return words.all { it in text }
    }
    return TeacherLists(yours.filter { it.matches() }, others.filter { it.matches() })
}

/**
 * The words of [name] sorted, lowercased and stripped of diacritics, with ł as l, joined by single
 * spaces, so the same person matches whichever order or spacing the name arrives in.
 */
fun nameKey(name: String): String =
    plain(name).split(' ').filter { it.isNotEmpty() }.sorted().joinToString(" ")

private fun plain(text: String): String =
    Normalizer.normalize(text.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace("ł", "l")
        .replace(Regex("\\s+"), " ")

private fun String.collapsed(): String = trim().replace(Regex("\\s+"), " ")

private fun List<TeacherRow>.sortedBySurname(): List<TeacherRow> =
    sortedWith(compareBy({ plain(it.name.substringAfterLast(' ')) }, { nameKey(it.name) }))

package io.github.expressivevulcan.data

import io.github.expressivevulcan.hebe.MailAddress
import java.util.Locale

enum class MailRole { Staff, Pupil, Parent }

/** Who a mail address belongs to. [pupil] is the child a parent's address names, [code] the school's short code. */
data class MailPerson(val name: String, val role: MailRole?, val pupil: String? = null, val code: String? = null)

private val SPACES = Regex("\\s+")
private val WORD_PART = Regex("[^\\s\\-'’]+")

/** A trailing ` - P - (SCHOOL)`, where the letter is the role and a parent's address names the child after it. */
private val ADDRESS_TAIL = Regex("\\s-\\s([A-Za-z])\\s-\\s(?:(.*?)\\s*-?\\s*)?\\([^()]*\\)\\s*$")
private val TEACHER_CODE = Regex("\\s*\\[([^\\[\\]]*)]\\s*$")
private val SCHOOL = Regex("\\s*\\([^()]*\\)\\s*$")

/**
 * Takes apart the register's label, `KOWALSKA ANNA [AK] - P - (ZSŁ)`. The school puts the surname first there and
 * nowhere else, so a plain two-word name is turned round to match the rest of the app. A longer one stays as it
 * is, since nothing says where its surname ends. Only for showing and matching: a message is still
 * addressed to the label exactly as the register wrote it.
 */
fun MailAddress.person(): MailPerson {
    val tail = ADDRESS_TAIL.find(name)
    val head = if (tail != null) name.substring(0, tail.range.first) else name.replace(SCHOOL, "")
    val label = head.replace(TEACHER_CODE, "")
    if (label.isBlank()) return MailPerson(name.trim(), null)
    val plain = label == name
    return MailPerson(
        name = if (plain) properName(label) else givenNameFirst(label),
        role = when (tail?.groupValues?.get(1)?.uppercase(Locale.ROOT)) {
            "P" -> MailRole.Staff
            "U" -> MailRole.Pupil
            "R" -> MailRole.Parent
            else -> null
        },
        pupil = tail?.groupValues?.get(2)?.takeIf { it.isNotBlank() }?.let(::givenNameFirst),
        code = TEACHER_CODE.find(head)?.groupValues?.get(1)?.takeIf { it.isNotBlank() },
    )
}

private fun givenNameFirst(label: String): String {
    val words = properName(label).split(' ')
    return if (words.size == 2) "${words[1]} ${words[0]}" else words.joinToString(" ")
}

/** `ANNA KOWALSKA-NOWAK` as `Anna Kowalska-Nowak`. A name already in mixed case keeps its own capitals. */
fun properName(name: String): String {
    val tidy = name.trim().replace(SPACES, " ")
    if (tidy.any(Char::isLowerCase) && tidy.any(Char::isUpperCase)) return tidy
    return WORD_PART.replace(tidy) { part ->
        part.value.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
    }
}

package io.github.expressivevulcan.data

import io.github.expressivevulcan.hebe.Login

/** Whether the login belongs to a guardian. A role this app does not know is left unknown and never guessed. */
fun isParent(loginRole: String?): Boolean? = when (loginRole?.trim()?.lowercase()) {
    "opiekun" -> true
    "uczen" -> false
    else -> null
}

/** Older account records and some tenants omit login details. Compare each field both sides know. */
internal fun Login?.matchesLogin(loginId: Int?, parent: Boolean?): Boolean {
    val id = this?.id
    val role = isParent(this?.loginRole)
    return (loginId == null || id == null || loginId == id) &&
        (parent == null || role == null || parent == role)
}

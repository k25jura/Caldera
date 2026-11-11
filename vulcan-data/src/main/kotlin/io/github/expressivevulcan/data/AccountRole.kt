package io.github.expressivevulcan.data

/** Whether the login belongs to a guardian. A role this app does not know is left unknown and never guessed. */
fun isParent(loginRole: String?): Boolean? = when (loginRole?.trim()?.lowercase()) {
    "opiekun" -> true
    "uczen" -> false
    else -> null
}

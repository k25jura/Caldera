package io.github.expressivevulcan.ui.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

enum class AppLanguage(val tag: String?) {
    System(null),
    English("en"),
    Polish("pl"),
    Ukrainian("uk"),
}

/** Stored by AppCompat, which recreates the Activity. Tabs and the back stack survive that. */
fun AppLanguage.apply() = AppCompatDelegate.setApplicationLocales(
    tag?.let(LocaleListCompat::forLanguageTags) ?: LocaleListCompat.getEmptyLocaleList(),
)

fun currentAppLanguage(): AppLanguage {
    val tag = AppCompatDelegate.getApplicationLocales().toLanguageTags().substringBefore('-')
    return AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.System
}

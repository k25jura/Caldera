package io.github.expressivevulcan.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime

enum class ThemeMode { System, Light, Dark }

enum class AccentColor { VulcanBlue, Violet, Red, Orange, Gold, Green, Teal, Pink }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val wallpaperColors: Boolean = true,
    val accentColor: AccentColor = AccentColor.VulcanBlue,
    val frostedGlass: Boolean = true,
    val glassTransparency: Int = 65,
    val syncOnOpen: Boolean = true,
    val notifications: NotificationSettings = NotificationSettings(),
    val accountNotifications: Map<String, Set<String>> = emptyMap(),
    val markAllReadInToolbar: Boolean = false,
) {
    fun notificationsFor(accountId: String?): NotificationSettings {
        val flags = accountNotifications[accountId] ?: return notifications
        return notifications.copy(
            enabled = "enabled" in flags,
            grades = "grades" in flags,
            tests = "tests" in flags,
            absences = "absences" in flags,
            timetable = "timetable" in flags,
            behaviour = "behaviour" in flags,
            luckyNumber = "lucky_number" in flags,
            schoolInfo = "school_info" in flags,
            // Flags saved before these existed say nothing about them.
            mail = "mail" in flags || JOURNAL_KNOWN !in flags,
            homework = "homework" in flags || JOURNAL_KNOWN !in flags,
            meetings = "meetings" in flags || JOURNAL_KNOWN !in flags,
            announcements = "announcements" in flags || JOURNAL_KNOWN !in flags,
        )
    }
}

/** Marks an account's flags as written by a version that knows the mail and school page categories. */
private const val JOURNAL_KNOWN = "journal_known"

/** The minutes between background checks that Settings offers. */
val NOTIFICATION_INTERVALS = listOf(15, 30, 60)

data class NotificationSettings(
    val enabled: Boolean = false,
    val intervalMinutes: Int = 60,
    val grades: Boolean = true,
    val tests: Boolean = true,
    val absences: Boolean = true,
    val timetable: Boolean = true,
    val behaviour: Boolean = true,
    val luckyNumber: Boolean = true,
    val schoolInfo: Boolean = true,
    val mail: Boolean = true,
    val homework: Boolean = true,
    val meetings: Boolean = true,
    val announcements: Boolean = true,
    val quietHours: Boolean = true,
    val quietStartsAt: LocalTime = LocalTime.of(22, 0),
    val quietEndsAt: LocalTime = LocalTime.of(6, 0),
)

/**
 * App preferences. These live outside Room because they are not pupil data and must survive
 * signing out. The language is stored separately, by AppCompat.
 */
class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    val settings: Flow<AppSettings> = dataStore.data.map { it.toSettings() }

    suspend fun updateAccountNotifications(accountId: String, transform: (NotificationSettings) -> NotificationSettings) {
        dataStore.edit { preferences ->
            val settings = transform(preferences.toSettings().notificationsFor(accountId))
            preferences[stringSetPreferencesKey(ACCOUNT_PREFIX + accountId)] = settings.accountFlags()
        }
    }

    suspend fun inheritAccountNotifications(accountIds: List<String>) {
        if (accountIds.isEmpty()) return
        dataStore.edit { preferences ->
            val defaults = preferences.notificationSettings().accountFlags()
            accountIds.forEach { id ->
                val key = stringSetPreferencesKey(ACCOUNT_PREFIX + id)
                if (preferences[key] == null) preferences[key] = defaults
            }
        }
    }

    private fun NotificationSettings.accountFlags() = buildSet {
        if (enabled) add("enabled")
        if (grades) add("grades")
        if (tests) add("tests")
        if (absences) add("absences")
        if (timetable) add("timetable")
        if (behaviour) add("behaviour")
        if (luckyNumber) add("lucky_number")
        if (schoolInfo) add("school_info")
        add(JOURNAL_KNOWN)
        if (mail) add("mail")
        if (homework) add("homework")
        if (meetings) add("meetings")
        if (announcements) add("announcements")
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { preferences ->
            val updated = transform(preferences.toSettings())
            preferences[THEME_MODE] = updated.themeMode.name
            preferences[WALLPAPER_COLORS] = updated.wallpaperColors
            preferences[ACCENT_COLOR] = updated.accentColor.name
            preferences[FROSTED_GLASS] = updated.frostedGlass
            preferences[GLASS_TRANSPARENCY] = updated.glassTransparency.coerceIn(0, 100)
            preferences[SYNC_ON_OPEN] = updated.syncOnOpen
            preferences[MARK_ALL_READ_IN_TOOLBAR] = updated.markAllReadInToolbar
            val notifications = updated.notifications
            preferences[NOTIFY_ENABLED] = notifications.enabled
            preferences[NOTIFY_INTERVAL] = notifications.intervalMinutes
            preferences[NOTIFY_GRADES] = notifications.grades
            preferences[NOTIFY_TESTS] = notifications.tests
            preferences[NOTIFY_ABSENCES] = notifications.absences
            preferences[NOTIFY_TIMETABLE] = notifications.timetable
            preferences[NOTIFY_BEHAVIOUR] = notifications.behaviour
            preferences[NOTIFY_LUCKY_NUMBER] = notifications.luckyNumber
            preferences[NOTIFY_SCHOOL_INFO] = notifications.schoolInfo
            preferences[NOTIFY_MAIL] = notifications.mail
            preferences[NOTIFY_HOMEWORK] = notifications.homework
            preferences[NOTIFY_MEETINGS] = notifications.meetings
            preferences[NOTIFY_ANNOUNCEMENTS] = notifications.announcements
            preferences[NOTIFY_QUIET_HOURS] = notifications.quietHours
            preferences[NOTIFY_QUIET_START] = notifications.quietStartsAt.toSecondOfDay() / 60
            preferences[NOTIFY_QUIET_END] = notifications.quietEndsAt.toSecondOfDay() / 60
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = ThemeMode.entries.firstOrNull { it.name == this[THEME_MODE] } ?: defaults.themeMode,
            wallpaperColors = this[WALLPAPER_COLORS] ?: defaults.wallpaperColors,
            accentColor = AccentColor.entries.firstOrNull { it.name == this[ACCENT_COLOR] } ?: defaults.accentColor,
            frostedGlass = this[FROSTED_GLASS] ?: defaults.frostedGlass,
            glassTransparency = this[GLASS_TRANSPARENCY]?.coerceIn(0, 100) ?: defaults.glassTransparency,
            syncOnOpen = this[SYNC_ON_OPEN] ?: defaults.syncOnOpen,
            markAllReadInToolbar = this[MARK_ALL_READ_IN_TOOLBAR] ?: defaults.markAllReadInToolbar,
            notifications = notificationSettings(),
            accountNotifications = asMap().keys
                .filter { it.name.startsWith(ACCOUNT_PREFIX) }
                .associate { key -> key.name.removePrefix(ACCOUNT_PREFIX) to this[stringSetPreferencesKey(key.name)].orEmpty() },
        )
    }

    private fun Preferences.notificationSettings(): NotificationSettings {
        val defaults = NotificationSettings()
        return NotificationSettings(
            enabled = this[NOTIFY_ENABLED] ?: defaults.enabled,
            intervalMinutes = this[NOTIFY_INTERVAL]?.takeIf { it in NOTIFICATION_INTERVALS } ?: defaults.intervalMinutes,
            grades = this[NOTIFY_GRADES] ?: defaults.grades,
            tests = this[NOTIFY_TESTS] ?: defaults.tests,
            absences = this[NOTIFY_ABSENCES] ?: defaults.absences,
            timetable = this[NOTIFY_TIMETABLE] ?: defaults.timetable,
            behaviour = this[NOTIFY_BEHAVIOUR] ?: defaults.behaviour,
            luckyNumber = this[NOTIFY_LUCKY_NUMBER] ?: defaults.luckyNumber,
            schoolInfo = this[NOTIFY_SCHOOL_INFO] ?: defaults.schoolInfo,
            mail = this[NOTIFY_MAIL] ?: defaults.mail,
            homework = this[NOTIFY_HOMEWORK] ?: defaults.homework,
            meetings = this[NOTIFY_MEETINGS] ?: defaults.meetings,
            announcements = this[NOTIFY_ANNOUNCEMENTS] ?: defaults.announcements,
            quietHours = this[NOTIFY_QUIET_HOURS] ?: defaults.quietHours,
            quietStartsAt = quietTime(NOTIFY_QUIET_START, defaults.quietStartsAt),
            quietEndsAt = quietTime(NOTIFY_QUIET_END, defaults.quietEndsAt),
        )
    }

    private fun Preferences.quietTime(key: Preferences.Key<Int>, fallback: LocalTime): LocalTime =
        this[key]?.takeIf { it in 0 until 24 * 60 }?.let { LocalTime.ofSecondOfDay(it * 60L) } ?: fallback

    private companion object {
        const val ACCOUNT_PREFIX = "notify_account_"
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WALLPAPER_COLORS = booleanPreferencesKey("wallpaper_colors")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val FROSTED_GLASS = booleanPreferencesKey("frosted_glass")
        val GLASS_TRANSPARENCY = intPreferencesKey("glass_transparency")
        val SYNC_ON_OPEN = booleanPreferencesKey("sync_on_open")
        val MARK_ALL_READ_IN_TOOLBAR = booleanPreferencesKey("mark_all_read_in_toolbar")
        val NOTIFY_ENABLED = booleanPreferencesKey("notify_enabled")
        val NOTIFY_INTERVAL = intPreferencesKey("notify_interval")
        val NOTIFY_GRADES = booleanPreferencesKey("notify_grades")
        val NOTIFY_TESTS = booleanPreferencesKey("notify_tests")
        val NOTIFY_ABSENCES = booleanPreferencesKey("notify_absences")
        val NOTIFY_TIMETABLE = booleanPreferencesKey("notify_timetable")
        val NOTIFY_BEHAVIOUR = booleanPreferencesKey("notify_behaviour")
        val NOTIFY_LUCKY_NUMBER = booleanPreferencesKey("notify_lucky_number")
        val NOTIFY_SCHOOL_INFO = booleanPreferencesKey("notify_school_info")
        val NOTIFY_MAIL = booleanPreferencesKey("notify_mail")
        val NOTIFY_HOMEWORK = booleanPreferencesKey("notify_homework")
        val NOTIFY_MEETINGS = booleanPreferencesKey("notify_meetings")
        val NOTIFY_ANNOUNCEMENTS = booleanPreferencesKey("notify_announcements")
        val NOTIFY_QUIET_HOURS = booleanPreferencesKey("notify_quiet_hours")
        val NOTIFY_QUIET_START = intPreferencesKey("notify_quiet_start_minute")
        val NOTIFY_QUIET_END = intPreferencesKey("notify_quiet_end_minute")
    }
}

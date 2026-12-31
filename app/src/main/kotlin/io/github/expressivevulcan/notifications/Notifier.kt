package io.github.expressivevulcan.notifications

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.expressivevulcan.MainActivity
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ChangeItem
import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.data.ChangeRevision
import io.github.expressivevulcan.data.Changes
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.ui.format.shortWeekdayDayMonth
import io.github.expressivevulcan.ui.grades.BEHAVIOUR_KEY
import io.github.expressivevulcan.ui.home.HomeTab
import io.github.expressivevulcan.ui.settings.needsNotificationPermission

/**
 * What a tapped notification asks for. [tab] is null when it can't be read, and then only the account changes.
 * [subject] is a grade's subject to open on the Grades tab.
 */
data class OpenRequest(
    val accountId: String,
    val tab: HomeTab?,
    val subject: String? = null,
    val schoolInfo: Boolean = false,
    /** Mail or a school page, which open over the tabs. */
    val page: ChangeKind? = null,
)

private const val SCHOOL_INFO_DESTINATION = "school-info"
private const val PAGE_PREFIX = "page:"
private val PAGE_KINDS = setOf(ChangeKind.Mail, ChangeKind.Homework, ChangeKind.Meetings, ChangeKind.Announcements)

/** What the tap intent carries for [openRequest] to read back. */
internal fun ChangeKind.destination(): String =
    homeTab()?.name ?: if (this in PAGE_KINDS) PAGE_PREFIX + name else SCHOOL_INFO_DESTINATION

fun openRequest(accountId: String?, tab: String?, subject: String? = null): OpenRequest? =
    accountId?.let { id ->
        val home = HomeTab.entries.firstOrNull { it.name == tab }
        OpenRequest(id, home, subject?.takeIf { home == HomeTab.Grades && it.isNotBlank() }, tab == SCHOOL_INFO_DESTINATION,
            PAGE_KINDS.firstOrNull { it.name == tab?.removePrefix(PAGE_PREFIX) && tab.startsWith(PAGE_PREFIX) })
    }

internal fun ChangeKind.homeTab(): HomeTab? = when (this) {
    ChangeKind.Grades, ChangeKind.Behaviour -> HomeTab.Grades
    ChangeKind.Tests -> HomeTab.Tests
    ChangeKind.Absences -> HomeTab.Attendance
    ChangeKind.Timetable -> HomeTab.Timetable
    ChangeKind.LuckyNumber -> HomeTab.Today
    ChangeKind.SchoolInfo, ChangeKind.Mail, ChangeKind.Homework, ChangeKind.Meetings, ChangeKind.Announcements -> null
}

/** Titles are per row, so a moved lesson repeats one, and a row with no subject has none. Null when nothing is left. */
internal fun titlesLine(titles: List<String>): String? =
    titles.map { it.trim() }.filter { it.isNotEmpty() }.distinct().takeIf { it.isNotEmpty() }?.joinToString(", ")

/** The most lines an expanded notification lists before it only counts the rest. */
private const val MAX_LINES = 6

/**
 * One line for a new row, as VULCAN's own notifications read: what happened, the day, the lesson, then
 * the subject and who teaches it. Null when the row says nothing worth a line.
 */
internal fun Context.changeLine(kind: ChangeKind, item: ChangeItem): String? {
    val locale = resources.configuration.locales[0]
    val subject = item.subject?.trim()?.ifEmpty { null }
    val day = item.date?.let { shortWeekdayDayMonth(it, locale) }
    return when (kind) {
        ChangeKind.Grades -> subject?.let { name ->
            val detail = item.detail?.let { current ->
                val previous = item.previousDetail
                if (item.revision == ChangeRevision.Edited && previous != null && previous != current) {
                    getString(R.string.notify_grade_before_after, previous, current)
                } else current
            }
            val mark = detail?.let { getString(R.string.notify_line_part, name, it) } ?: name
            val line = item.note?.let { "$mark ($it)" } ?: mark
            if (item.revision == ChangeRevision.Edited) getString(R.string.notify_grade_edited, line) else line
        }
        // Who wrote, then about what.
        ChangeKind.Mail -> {
            val about = item.detail?.notificationExcerpt()
            if (subject != null && about != null) getString(R.string.notify_line_part, subject, about) else subject ?: about
        }
        ChangeKind.Tests, ChangeKind.Behaviour, ChangeKind.SchoolInfo, ChangeKind.Homework, ChangeKind.Meetings, ChangeKind.Announcements ->
            listOfNotNull(subject, item.detail?.notificationExcerpt(), item.note?.notificationExcerpt()).joinToString(", ").ifBlank { null }
                ?.let { what -> day?.let { getString(R.string.notify_line_part, it, what) } ?: what }
        ChangeKind.LuckyNumber -> item.detail?.let { getString(R.string.notify_lucky_number_line, it) }
        ChangeKind.Absences, ChangeKind.Timetable -> {
            val what = if (kind == ChangeKind.Timetable) {
                val status = item.lessonStatus?.label?.let(::getString)
                when (item.revision) {
                    ChangeRevision.Withdrawn -> getString(R.string.notify_timetable_withdrawn)
                    ChangeRevision.Edited -> status?.let { getString(R.string.notify_timetable_edited_status, it) }
                        ?: getString(R.string.notify_timetable_edited)
                    null -> status
                }
            } else item.detail
            val head = listOfNotNull(what, day, item.position?.let { getString(R.string.notify_lesson, it) }).joinToString(", ")
            val who = listOfNotNull(subject, item.teacher).joinToString(", ") + (item.room?.let { " ($it)" } ?: "")
            when {
                head.isEmpty() -> who.ifEmpty { null }
                who.isEmpty() -> head
                else -> getString(R.string.notify_line_part, head, who)
            }
        }
    }
}

private fun String.notificationExcerpt(): String =
    lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.let { line ->
        if (line.length > 120) line.take(119) + "…" else line
    }.orEmpty()

private val LessonStatus.label: Int?
    get() = when (this) {
        LessonStatus.Planned -> null
        LessonStatus.Cancelled -> R.string.lesson_cancelled
        LessonStatus.Substituted -> R.string.lesson_substituted
        LessonStatus.Moved -> R.string.lesson_moved
        LessonStatus.MovedHere -> R.string.lesson_moved_here
        LessonStatus.Changed -> R.string.lesson_changed
    }

/** Children carry an account's tag. The summary has none, so it never counts as its own child. */
internal fun summaryHasChildren(active: List<Pair<String?, Int>>, except: String): Boolean =
    active.any { (tag, _) -> tag != null && tag != except }

/**
 * One notification per account and category, grouped when several are showing. What they say stays
 * off the lock screen unless the user allows it, and out of every log.
 */
class Notifier(
    context: Context,
    private val canPost: () -> Boolean = { !context.needsNotificationPermission() },
) {

    private val context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    // Checked by canPost, which lint can't see through.
    @SuppressLint("MissingPermission")
    fun post(account: StoredAccount, changes: Changes, showPupil: Boolean) {
        if (!canPost()) return
        val kind = changes.kind
        createChannel(kind)
        manager.notify(account.id, kind.ordinal, build(account, changes, showPupil))
        // Posted every time: Android shows a group of one as that one, and the active list lags.
        manager.notify(SUMMARY_ID, summary(kind))
    }

    /** For an account signed out: its notifications would open an account that is gone. */
    fun cancelFor(accountId: String) {
        ChangeKind.entries.forEach { manager.cancel(accountId, it.ordinal) }
        // The active list can still hold what was just cancelled, so those are left out of the count.
        val remaining = manager.activeNotifications.map { it.tag to it.id }
        if (!summaryHasChildren(remaining, except = accountId)) manager.cancel(SUMMARY_ID)
    }

    internal fun build(account: StoredAccount, changes: Changes, showPupil: Boolean): Notification {
        val kind = changes.kind
        val title = if (kind == ChangeKind.Grades && changes.items.any { it.revision != null }) {
            context.getString(R.string.notify_grade_changes)
        } else context.getString(kind.label)
        val lines = changes.items.mapNotNull { context.changeLine(kind, it) }.distinct()
        val preview = lines.firstOrNull() ?: titlesLine(changes.titles) ?: context.getString(R.string.notify_line_generic)
        val text = if (changes.items.size > 1) {
            context.getString(R.string.notify_folded_more, preview, changes.items.size - 1)
        } else preview
        val subject = when (kind) {
            ChangeKind.Grades -> changes.titles.firstOrNull()
            ChangeKind.Behaviour -> BEHAVIOUR_KEY
            else -> null
        }
        val style = if (lines.size > 1) {
            NotificationCompat.InboxStyle().also { inbox ->
                lines.take(MAX_LINES).forEach(inbox::addLine)
                if (lines.size > MAX_LINES) inbox.setSummaryText(context.getString(R.string.notify_more, lines.size - MAX_LINES))
            }
        } else {
            NotificationCompat.BigTextStyle().bigText(text)
        }
        return base(kind, title)
            .setContentText(text)
            .setStyle(style)
            // Beside the app's name at the top, as VULCAN names whose diary it is.
            .apply { if (showPupil && account.pupilName.isNotBlank()) setSubText(account.pupilName) }
            .setContentIntent(tapIntent(account.id, kind, subject))
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(base(kind, title).build())
            .setGroup(GROUP)
            .build()
    }

    private fun base(kind: ChangeKind, title: String) = NotificationCompat.Builder(context, channelId(kind))
        .setSmallIcon(R.drawable.ic_stat_volcano)
        .setContentTitle(title)

    /** Public, because it names nobody and no category. */
    private fun summary(kind: ChangeKind): Notification {
        val title = context.getString(R.string.notify_summary)
        return NotificationCompat.Builder(context, channelId(kind))
            .setSmallIcon(R.drawable.ic_stat_volcano)
            .setContentTitle(title)
            .setContentIntent(activity(Intent(context, MainActivity::class.java)))
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setGroup(GROUP)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build()
    }

    // The action only keeps each account's and category's intent apart, as extras don't count for that.
    private fun tapIntent(accountId: String, kind: ChangeKind, subject: String?) = activity(
        Intent(context, MainActivity::class.java)
            .setAction("$ACTION_OPEN.$accountId.${kind.name}")
            .putExtra(EXTRA_ACCOUNT_ID, accountId)
            .putExtra(EXTRA_TAB, kind.destination())
            .putExtra(EXTRA_SUBJECT, subject),
    )

    private fun activity(intent: Intent) = PendingIntent.getActivity(
        context,
        0,
        // A running app gets this in onNewIntent, not as a second copy of itself on the stack.
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    // Created on each post, which is cheap and keeps the name in the current language.
    private fun createChannel(kind: ChangeKind) {
        manager.createNotificationChannel(
            NotificationChannel(channelId(kind), context.getString(kind.label), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    @get:StringRes
    private val ChangeKind.label: Int
        get() = when (this) {
            ChangeKind.Grades -> R.string.notify_grades
            ChangeKind.Tests -> R.string.notify_tests
            ChangeKind.Absences -> R.string.notify_absences
            ChangeKind.Timetable -> R.string.notify_timetable
            ChangeKind.Behaviour -> R.string.notify_behaviour
            ChangeKind.LuckyNumber -> R.string.notify_lucky_number
            ChangeKind.SchoolInfo -> R.string.notify_school_info
            ChangeKind.Mail -> R.string.notify_mail
            ChangeKind.Homework -> R.string.notify_homework
            ChangeKind.Meetings -> R.string.notify_meetings
            ChangeKind.Announcements -> R.string.notify_announcements
        }

    companion object {
        const val EXTRA_ACCOUNT_ID = "accountId"
        const val EXTRA_TAB = "tab"
        const val EXTRA_SUBJECT = "subject"

        private const val ACTION_OPEN = "io.github.expressivevulcan.OPEN"
        private const val GROUP = "checks"

        // Category notifications use each kind's ordinal under the account's tag, and this has no tag.
        internal const val SUMMARY_ID = 1

        internal fun channelId(kind: ChangeKind) = "changes-${kind.name.lowercase()}"
    }
}

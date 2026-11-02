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
import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.data.Changes
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.ui.home.HomeTab
import io.github.expressivevulcan.ui.settings.needsNotificationPermission

/** What a tapped notification asks for. [tab] is null when it can't be read, and then only the account changes. */
data class OpenRequest(val accountId: String, val tab: HomeTab?)

fun openRequest(accountId: String?, tab: String?): OpenRequest? =
    accountId?.let { id -> OpenRequest(id, HomeTab.entries.firstOrNull { it.name == tab }) }

internal fun ChangeKind.homeTab(): HomeTab = when (this) {
    ChangeKind.Grades -> HomeTab.Grades
    ChangeKind.Tests -> HomeTab.Tests
    ChangeKind.Absences -> HomeTab.Attendance
    ChangeKind.Timetable -> HomeTab.Timetable
}

/** Titles are per row, so a moved lesson repeats one, and a row with no subject has none. Null when nothing is left. */
internal fun titlesLine(titles: List<String>): String? =
    titles.map { it.trim() }.filter { it.isNotEmpty() }.distinct().takeIf { it.isNotEmpty() }?.joinToString(", ")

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
        // Read first: a post isn't in this list straight away, so only the others can be counted on.
        val othersShowing = manager.activeNotifications.any {
            it.notification.group == GROUP && !it.notification.isSummary() && !(it.tag == account.id && it.id == kind.ordinal)
        }
        manager.notify(account.id, kind.ordinal, build(account, changes, showPupil))
        if (othersShowing) manager.notify(SUMMARY_ID, summary(kind))
    }

    internal fun build(account: StoredAccount, changes: Changes, showPupil: Boolean): Notification {
        val kind = changes.kind
        val line = titlesLine(changes.titles) ?: context.getString(R.string.notify_line_generic)
        val text = if (showPupil && account.pupilName.isNotBlank()) {
            context.getString(R.string.notify_line_pupil, account.pupilName, line)
        } else {
            line
        }
        return base(kind)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(tapIntent(account.id, kind))
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(base(kind).build())
            .setGroup(GROUP)
            .build()
    }

    private fun base(kind: ChangeKind) = NotificationCompat.Builder(context, channelId(kind))
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(context.getString(kind.label))

    /** Public, because it names nobody and no category. */
    private fun summary(kind: ChangeKind): Notification {
        val title = context.getString(R.string.notify_summary)
        return NotificationCompat.Builder(context, channelId(kind))
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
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
    private fun tapIntent(accountId: String, kind: ChangeKind) = activity(
        Intent(context, MainActivity::class.java)
            .setAction("$ACTION_OPEN.$accountId.${kind.name}")
            .putExtra(EXTRA_ACCOUNT_ID, accountId)
            .putExtra(EXTRA_TAB, kind.homeTab().name),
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

    private fun Notification.isSummary() = flags and Notification.FLAG_GROUP_SUMMARY != 0

    @get:StringRes
    private val ChangeKind.label: Int
        get() = when (this) {
            ChangeKind.Grades -> R.string.notify_grades
            ChangeKind.Tests -> R.string.notify_tests
            ChangeKind.Absences -> R.string.notify_absences
            ChangeKind.Timetable -> R.string.notify_timetable
        }

    companion object {
        const val EXTRA_ACCOUNT_ID = "accountId"
        const val EXTRA_TAB = "tab"

        private const val ACTION_OPEN = "io.github.expressivevulcan.OPEN"
        private const val GROUP = "checks"

        // Category notifications use each kind's ordinal under the account's tag, and this has no tag.
        private const val SUMMARY_ID = 1

        internal fun channelId(kind: ChangeKind) = "changes-${kind.name.lowercase()}"
    }
}

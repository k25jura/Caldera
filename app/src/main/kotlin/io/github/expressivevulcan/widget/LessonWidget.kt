package io.github.expressivevulcan.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.MainActivity
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.AccountManager
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.VulcanRepository
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.notifications.contained
import io.github.expressivevulcan.ui.today.TodayHero
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val ACTION_REFRESH = "io.github.expressivevulcan.widget.REFRESH"

/** How far ahead it looks for the next lesson, which spans the longest break of the school year but summer. */
private const val DAYS_AHEAD = 30L

/** How late the system may deliver a change. Android makes any shorter window this long. */
private const val WINDOW_MILLIS = 10 * 60 * 1000L

/** A broadcast has ten seconds. */
private const val BROADCAST_MILLIS = 8_000L

/** From this height there is room for the lesson's label and a line under it, and each further line takes [ROW_DP]. */
private const val TALL_DP = 124
private const val ROW_DP = 26
private const val MAX_ROWS = 6

/** From this width the lucky number leaves the lesson its time and room. */
private const val WIDE_DP = 250
private val TIME = DateTimeFormatter.ofPattern("HH:mm")

/** The next lesson on the home screen, with its room and the day's lucky number. */
class LessonWidget : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refresh(context)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) {
        // From Android 12 the launcher picks a size itself.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) refresh(context)
    }

    override fun onDisabled(context: Context) = widgets(context).removed()

    private fun refresh(context: Context) {
        val app = context.applicationContext as ExpressiveVulcanApp
        val pending = goAsync()
        app.container.applicationScope.launch {
            try {
                withTimeoutOrNull(BROADCAST_MILLIS) { app.container.widgets.refresh() }
            } finally {
                pending.finish()
            }
        }
    }

    private fun widgets(context: Context) = (context.applicationContext as ExpressiveVulcanApp).container.widgets
}

/** Keeps every placed [LessonWidget] in step with the diary: as it changes, and as lessons begin and end. */
class LessonWidgets(
    private val context: Context,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val accounts: AccountManager,
    private val accountsReady: StateFlow<Boolean>,
) {
    private val manager = AppWidgetManager.getInstance(context)
    private val provider = ComponentName(context, LessonWidget::class.java)
    private val placed = MutableStateFlow(false)
    /** Counted up when the time or the language may have moved on, which the diary itself says nothing about. */
    private val rounds = MutableStateFlow(0)

    /** With no widget on the home screen, nothing reads the diary for one. */
    fun start() {
        placed.value = ids().isNotEmpty()
        scope.launch {
            accountsReady.first { it }
            combine(placed, rounds, accounts.activeRepository) { on, _, repository -> repository.takeIf { on } }
                .collectLatest { repository -> repository?.let { contents(it).catch { }.collect(::show) } }
        }
    }

    fun removed() {
        placed.value = false
        alarms()?.cancel(refreshIntent())
    }

    /** Returns once the widgets are drawn, so a broadcast can keep the process until then. */
    suspend fun refresh() {
        accountsReady.first { it }
        if (ids().isEmpty()) return
        contained { show(contents(accounts.activeRepository.value).first()) }
        placed.value = true
        rounds.update { it + 1 }
    }

    private fun ids(): IntArray = manager?.getAppWidgetIds(provider) ?: IntArray(0)

    private fun alarms() = context.getSystemService(AlarmManager::class.java)

    private fun refreshIntent() = PendingIntent.getBroadcast(
        context, 0, Intent(context, LessonWidget::class.java).setAction(ACTION_REFRESH),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Null without a pupil, whose lessons there would be to show. */
    private fun contents(repository: VulcanRepository): Flow<WidgetContent?> {
        val today = LocalDate.now(clock)
        return combine(
            repository.account, repository.lessons(today, today.plusDays(DAYS_AHEAD)), repository.daysOff, repository.luckyNumber(today),
        ) { account, lessons, daysOff, lucky ->
            account?.let { widgetContent(lessons, daysOff, lucky, it.pupilNumber, LocalDateTime.now(clock)) }
        }
    }

    private fun show(content: WidgetContent?) {
        ids().forEach { id ->
            val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // One for every number of lines, narrow and wide, and the launcher takes the largest that fits.
                // Android allows sixteen.
                RemoteViews(buildMap {
                    for (rows in 0..MAX_ROWS) for (wide in listOf(false, true)) {
                        val size = SizeF(if (wide) WIDE_DP.toFloat() else 120f, if (rows == 0) 40f else TALL_DP + (rows - 1f) * ROW_DP)
                        put(size, lessonViews(context, content, rows, wide))
                    }
                })
            } else {
                val options = manager.getAppWidgetOptions(id)
                lessonViews(context, content, rowsIn(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)),
                    wide = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= WIDE_DP)
            }
            manager.updateAppWidget(id, views)
        }
        // It doesn't wake the phone: with the screen off there is nobody to see it, and it runs when the phone wakes.
        content?.let {
            val at = it.changesAt.atZone(clock.zone).toInstant().toEpochMilli()
            alarms()?.setWindow(AlarmManager.RTC, at, WINDOW_MILLIS, refreshIntent())
        }
    }
}

internal fun rowsIn(height: Int): Int = if (height < TALL_DP) 0 else ((height - TALL_DP) / ROW_DP + 1).coerceAtMost(MAX_ROWS)

/** The widget with [rows] lines under the lesson. With none it is short, and says only what one glance needs. */
internal fun lessonViews(base: Context, content: WidgetContent?, rows: Int, wide: Boolean): RemoteViews {
    val tall = rows > 0
    val context = ContextCompat.getContextForLanguage(base)
    val locale = context.resources.configuration.locales[0]
    fun text(@StringRes id: Int, vararg args: Any) = context.getString(id, *args)
    fun weekday(date: LocalDate) = date.dayOfWeek.getDisplayName(TextStyle.FULL_STANDALONE, locale)
    val views = RemoteViews(context.packageName, R.layout.widget_lesson)
    fun line(id: Int, text: String?) {
        views.setViewVisibility(id, if (text == null) View.GONE else View.VISIBLE)
        views.setTextViewText(id, text.orEmpty())
    }

    val lesson = content?.lesson
    val day = content?.date?.let { weekday(it).replaceFirstChar { first -> first.titlecase(locale) } }.orEmpty()
    line(R.id.widget_label, when {
        lesson == null -> null
        content.hero is TodayHero.Current -> text(R.string.today_now)
        else -> text(R.string.today_next_class, weekday(lesson.date))
    })
    line(R.id.widget_subject, when {
        content == null -> text(R.string.widget_no_account)
        lesson != null -> lesson.subjectName.orEmpty()
        content.hero is TodayHero.Finished -> text(R.string.today_finished, day)
        else -> text(R.string.today_no_lessons, day)
    })
    views.setInt(R.id.widget_subject, "setMaxLines", if (tall || lesson == null) 2 else 1)
    // One line has to say it all when the widget is short, the day included if it isn't this one.
    val otherDay = lesson?.date?.takeIf { !tall && it != content.date }?.dayOfWeek?.getDisplayName(TextStyle.SHORT_STANDALONE, locale)
    line(R.id.widget_facts, lesson?.let { facts(otherDay, it.time(context), it.room) })
    // Shown bare to fit, but a number alone means nothing when read out.
    views.setContentDescription(R.id.widget_facts, lesson?.let { shown ->
        facts(otherDay, shown.time(context), shown.room?.ifBlank { null }?.let { "${text(R.string.detail_room)} $it" })
    })
    views.setViewVisibility(R.id.widget_top, if (tall && lesson != null) View.VISIBLE else View.GONE)
    line(R.id.widget_change, text(R.string.lesson_substituted).takeIf { lesson?.status == LessonStatus.Substituted && tall })

    // A lesson has a number. Something that isn't one, or no lesson at all, has the app's calendar.
    val number = lesson?.position?.takeIf { it > 0 }
    line(R.id.widget_number, number?.toString())
    views.setViewVisibility(R.id.widget_icon, if (number == null) View.VISIBLE else View.GONE)

    val lucky = content?.luckyNumber?.takeIf { tall && wide }
    line(R.id.widget_lucky, lucky?.toString())
    val luckyLabel = text(if (content?.isLucky == true) R.string.today_lucky_yours else R.string.today_lucky_number)
    views.setContentDescription(R.id.widget_lucky, "$luckyLabel ${lucky ?: ""}")

    val next = content?.rows(rows).orEmpty()
    views.setViewVisibility(R.id.widget_rows, if (next.isEmpty()) View.GONE else View.VISIBLE)
    views.removeAllViews(R.id.widget_rows)
    next.forEach { row ->
        val view = RemoteViews(context.packageName, R.layout.widget_row)
        when (row) {
            is WidgetRow.Day -> {
                view.setTextViewText(R.id.widget_row_day, weekday(row.date).replaceFirstChar { it.titlecase(locale) })
                view.setViewVisibility(R.id.widget_row_day, View.VISIBLE)
                view.setViewVisibility(R.id.widget_row_text, View.GONE)
            }
            is WidgetRow.Lesson -> {
                view.setTextViewText(R.id.widget_row_time, row.lesson.startTime?.format(TIME).orEmpty())
                view.setTextViewText(R.id.widget_row_text, row.lesson.subjectName.orEmpty())
                val room = row.lesson.room?.ifBlank { null }
                view.setTextViewText(R.id.widget_row_room, room.orEmpty())
                room?.let { view.setContentDescription(R.id.widget_row_room, "${text(R.string.detail_room)} $it") }
            }
        }
        views.addView(R.id.widget_rows, view)
    }

    views.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    ))
    return views
}

/** What there is of [parts], in a line. */
private fun facts(vararg parts: String?): String? = parts.filterNot { it.isNullOrBlank() }.joinToString(" · ").ifEmpty { null }

private fun LessonEntity.time(context: Context): String? {
    val from = startTime ?: return null
    val to = endTime ?: return null
    return context.getString(R.string.lesson_time, from.format(TIME), to.format(TIME))
}

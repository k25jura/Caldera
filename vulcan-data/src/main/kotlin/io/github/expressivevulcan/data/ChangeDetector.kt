package io.github.expressivevulcan.data

import androidx.room.withTransaction
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.NotifiedEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.db.isAbsence
import io.github.expressivevulcan.data.db.title
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import org.json.JSONArray

// Append categories to preserve the notification IDs of already posted alerts.
enum class ChangeKind { Grades, Tests, Absences, Timetable, Behaviour, LuckyNumber, SchoolInfo, Mail, Homework, Meetings, Announcements }

enum class ChangeRevision { Edited, Withdrawn }

/** Null for a kind that lives in the journal, see [shelf]. */
internal val ChangeKind.domain: SyncDomain?
    get() = when (this) {
        ChangeKind.Grades -> SyncDomain.Grades
        ChangeKind.Tests -> SyncDomain.Exams
        ChangeKind.Absences -> SyncDomain.Attendance
        ChangeKind.Timetable -> SyncDomain.Timetable
        ChangeKind.Behaviour -> SyncDomain.Behaviour
        ChangeKind.LuckyNumber -> SyncDomain.LuckyNumber
        ChangeKind.SchoolInfo -> SyncDomain.SchoolInfo
        ChangeKind.Mail, ChangeKind.Homework, ChangeKind.Meetings, ChangeKind.Announcements -> null
    }

internal val ChangeKind.shelf: Shelf?
    get() = when (this) {
        ChangeKind.Mail -> Shelf.Inbox
        ChangeKind.Homework -> Shelf.Homework
        ChangeKind.Meetings -> Shelf.Meetings
        ChangeKind.Announcements -> Shelf.Announcements
        else -> null
    }

/**
 * One new row, with what a notification can say about it. It names subjects, grades and teachers, so
 * like the rest of [Changes] it stays out of logs. Fields a kind has no use for are null.
 */
data class ChangeItem(
    val subject: String?,
    val date: LocalDate? = null,
    /** The lesson's number in the day. */
    val position: Int? = null,
    /** The grade, the test's type, or how the pupil was marked. */
    val detail: String? = null,
    /** A grade's column. */
    val note: String? = null,
    val lessonStatus: LessonStatus? = null,
    val teacher: String? = null,
    val room: String? = null,
    val revision: ChangeRevision? = null,
    val previousDetail: String? = null,
)

/**
 * What a sync brought for one [kind], one [items] entry per new row. [titles] are their subject names;
 * a row with no subject has no title, so a change can arrive with fewer titles than rows.
 */
data class Changes(val kind: ChangeKind, val items: List<ChangeItem>) {
    val titles: List<String> get() = items.mapNotNull { it.subject }
}

/**
 * Compares what a sync left in Room with the keys in `notified`. The first run for a kind stores all
 * its rows and reports none, and a kind that is off forgets its keys, so turning it on is a first run
 * again. The caller holds the repository's sync lock.
 */
internal class ChangeDetector(private val database: VulcanDatabase, private val clock: Clock) {

    private val accountDao = database.accountDao()
    private val gradeDao = database.gradeDao()
    private val gradeReadDao = database.gradeReadDao()
    private val examDao = database.examDao()
    private val attendanceDao = database.attendanceDao()
    private val lessonDao = database.lessonDao()
    private val behaviourDao = database.behaviourGradeDao()
    private val luckyNumberDao = database.luckyNumberDao()
    private val schoolInfoDao = database.schoolInfoDao()
    private val syncStatusDao = database.syncStatusDao()
    private val notifiedDao = database.notifiedDao()
    private val journalDao = database.journalDao()

    /** A row that a kind watches. A [quiet] one is stored without being reported. */
    private class Row(
        val key: String,
        val item: ChangeItem,
        val quiet: Boolean = false,
        val snapshot: String? = null,
    )

    suspend fun run(enabled: Set<ChangeKind>): List<Changes> {
        // Every start with notifications off comes here, and nothing has been stored in that state.
        if (enabled.isEmpty() && !notifiedDao.hasAny()) return emptyList()
        return database.withTransaction {
            ChangeKind.entries.mapNotNull { kind ->
                if (kind in enabled) {
                    detect(kind)
                } else {
                    notifiedDao.deleteDomain(kind.name)
                    null
                }
            }
        }
    }

    private suspend fun detect(kind: ChangeKind): Changes? {
        // After a failure the rows are older than the sync, and the next good one will judge them.
        val status = kind.domain?.let { syncStatusDao.get(it) ?: return null }
        if (status != null && (status.lastSuccessAt == null || status.failure != null)) return null
        // A shelf keeps its rows through a failure, so it only has to have been filled once.
        if (kind.shelf?.let { journalDao.flagged(loadedFlag(it)) } == false) return null
        val known = notifiedDao.records(kind.name).associateBy { it.key }
        val today = LocalDate.now(clock)
        val current = rows(kind, today)
        val changed = current.filter { row -> row.key !in known || row.snapshot != known[row.key]?.snapshot }
        val updates = changed.map { NotifiedEntity(kind.name, it.key, it.snapshot) }
        if (known.isEmpty()) {
            notifiedDao.upsert(updates + NotifiedEntity(kind.name, FIRST_RUN_DONE))
            return null
        }
        if (updates.isNotEmpty()) notifiedDao.upsert(updates)
        val reported = changed.mapNotNull { row ->
            val before = known[row.key]
            when {
                before == null -> row.item.takeUnless { row.quiet }
                before.snapshot == null || row.snapshot == null -> null
                kind == ChangeKind.Grades -> row.item.copy(
                    revision = ChangeRevision.Edited,
                    previousDetail = JSONArray(before.snapshot).getString(0),
                )
                else -> row.item.copy(revision = ChangeRevision.Edited)
            }
        }
        val withdrawals = if (kind == ChangeKind.Timetable) {
            val syncedAt = checkNotNull(status?.lastSuccessAt)
            val window = timetableWindow(syncedAt.atZone(clock.zone).toLocalDate())
            timetableWithdrawals(known.values, current, maxOf(today, window.start)..window.endInclusive)
        } else emptyList()
        return (reported + withdrawals).takeIf { it.isNotEmpty() }?.let { Changes(kind, it) }
    }

    private suspend fun rows(kind: ChangeKind, today: LocalDate): List<Row> {
        return when (kind) {
            ChangeKind.Grades -> grades(accountDao.periods().current())
            ChangeKind.Tests -> examDao.all().map {
                Row(it.id.toString(), ChangeItem(it.subjectName, date = it.deadline, detail = it.type.ifBlank { null }, note = it.description.ifBlank { null }))
            }
            ChangeKind.Absences -> absences(accountDao.periods().current(), today)
            ChangeKind.Timetable -> lessonDao.from(today).filter { it.status != LessonStatus.Planned }.map(::timetableRow)
            ChangeKind.Behaviour -> {
                val term = accountDao.periods().current() ?: return emptyList()
                behaviourDao.observeForPeriod(term.id).first().map {
                    val title = it.columnName?.ifBlank { null } ?: it.comment?.ifBlank { null }
                    Row(it.id.toString(), ChangeItem(title, date = it.createdAt, detail = it.content.ifBlank { null }))
                }
            }
            ChangeKind.LuckyNumber -> listOfNotNull(luckyNumberDao.observe(today).first()?.let { number ->
                Row(today.toString(), ChangeItem(subject = null, detail = number.toString()))
            })
            ChangeKind.SchoolInfo -> schoolInfoDao.observeAll().first().map {
                Row(it.id.toString(), ChangeItem(it.topic, date = it.date, detail = it.content.ifBlank { null }))
            }
            ChangeKind.Mail -> mail()
            ChangeKind.Homework -> bulletins(Shelf.Homework).map {
                val subject = it.homework?.subject?.ifBlank { null }
                val task = it.body.ifBlank { it.title }.takeIf { text -> text.isNotBlank() && text != subject }
                Row(it.id, ChangeItem(subject ?: it.title, date = it.date, detail = task), quiet = it.date?.isBefore(today) == true)
            }
            ChangeKind.Meetings -> bulletins(Shelf.Meetings).map {
                Row(it.id, ChangeItem(it.title, date = it.date, detail = it.detail.ifBlank { null }), quiet = it.date?.isBefore(today) == true)
            }
            ChangeKind.Announcements -> bulletins(Shelf.Announcements).map {
                Row(it.id, ChangeItem(it.title, date = it.date, detail = it.body.ifBlank { null }?.takeIf { text -> text != it.title }))
            }
        }
    }

    private suspend fun bulletins(shelf: Shelf) = journalDao.observe(shelf).first()

    // Mail read here or in the school's own app before the check is no news.
    private suspend fun mail(): List<Row> {
        val flags = journalDao.flags().first().toSet()
        return bulletins(Shelf.Inbox).map {
            val read = !it.unread || "read:${it.id}" in flags
            Row(it.id, ChangeItem(it.people.firstOrNull()?.person()?.name, detail = it.title.ifBlank { null }), quiet = read || it.withdrawn)
        }
    }

    // An older term can fail without failing the domain, so its grades may all arrive on a later sync.
    private suspend fun grades(term: PeriodEntity?): List<Row> {
        val read = gradeReadDao.ids().toSet()
        return gradeDao.all().map {
            val item = ChangeItem(it.subjectName, detail = it.content, note = it.columnName.ifBlank { null })
            val currentTerm = it.periodId == term?.id
            val snapshot = if (currentTerm) JSONArray(listOf(it.content, it.percent, it.columnName, it.weight, it.comment)).toString() else null
            Row(it.id.toString(), item, quiet = it.id in read || !currentTerm, snapshot = snapshot)
        }
    }

    private fun timetableRow(lesson: LessonEntity): Row {
        val item = ChangeItem(
            lesson.subjectName,
            date = lesson.date,
            position = lesson.position.takeIf { it > 0 },
            lessonStatus = lesson.status,
            teacher = lesson.teacherName,
            room = lesson.room,
        )
        val snapshot = JSONArray(listOf(
            item.subject, item.teacher, item.room, item.lessonStatus?.name,
            lesson.startTime?.toString(), lesson.endTime?.toString(), lesson.changeGroup, lesson.movedTo?.toString(), lesson.movedFrom?.toString(),
        )).toString()
        return Row("${lesson.id}|${lesson.date}|${lesson.position}|${lesson.changeId}", item, snapshot = snapshot)
    }

    private suspend fun timetableWithdrawals(
        known: Collection<NotifiedEntity>,
        current: List<Row>,
        covered: ClosedRange<LocalDate>,
    ): List<ChangeItem> {
        val keys = current.mapTo(mutableSetOf()) { it.key }
        val activeSlots = current.mapTo(mutableSetOf()) { it.key.substringBeforeLast('|') }
        val withdrawn = mutableListOf<ChangeItem>()
        val missing = known.filter { it.key != FIRST_RUN_DONE && it.key !in keys }
        val resetKeys = missing.mapNotNull { row ->
            val parts = row.key.split('|', limit = 4)
            val date = parts.getOrNull(1)?.let(LocalDate::parse) ?: return@mapNotNull null
            // A lesson can disappear from the fetch window without the school withdrawing its change.
            if (date !in covered) return@mapNotNull null
            if (row.snapshot != null && row.key.substringBeforeLast('|') !in activeSlots) {
                val snapshot = JSONArray(row.snapshot)
                withdrawn += ChangeItem(
                    subject = snapshot.stringOrNull(0),
                    date = date,
                    position = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it > 0 },
                    teacher = snapshot.stringOrNull(1),
                    room = snapshot.stringOrNull(2),
                    revision = ChangeRevision.Withdrawn,
                )
            }
            row.key
        }
        resetKeys.chunked(400).forEach { notifiedDao.deleteKeys(ChangeKind.Timetable.name, it) }
        return withdrawn
    }

    private fun JSONArray.stringOrNull(index: Int): String? = if (isNull(index)) null else getString(index)

    // Keyed without the status, so excusing an absence does not announce it again. The calendar loads
    // months from before the term outside a sync, and those rows are old news.
    private suspend fun absences(term: PeriodEntity?, today: LocalDate): List<Row> {
        val start = attendanceStart(term, today)
        return attendanceDao.all().filter { it.status.isAbsence }.map {
            val item = ChangeItem(it.title, date = it.date, position = it.position, detail = it.presenceName)
            Row("${it.id}|${it.date}", item, quiet = it.date < start)
        }
    }

    private companion object {
        /** Stored by every run, so an account with no rows yet does not have a first run forever. */
        const val FIRST_RUN_DONE = ""
    }
}

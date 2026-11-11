package io.github.expressivevulcan.data

import androidx.room.withTransaction
import io.github.expressivevulcan.data.db.LessonStatus
import io.github.expressivevulcan.data.db.NotifiedEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.db.isAbsence
import java.time.Clock
import java.time.LocalDate

enum class ChangeKind { Grades, Tests, Absences, Timetable }

internal val ChangeKind.domain: SyncDomain
    get() = when (this) {
        ChangeKind.Grades -> SyncDomain.Grades
        ChangeKind.Tests -> SyncDomain.Exams
        ChangeKind.Absences -> SyncDomain.Attendance
        ChangeKind.Timetable -> SyncDomain.Timetable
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
    private val syncStatusDao = database.syncStatusDao()
    private val notifiedDao = database.notifiedDao()

    /** A row that a kind watches. A [quiet] one is stored without being reported. */
    private class Row(val key: String, val item: ChangeItem, val quiet: Boolean = false)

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
        val status = syncStatusDao.get(kind.domain)
        if (status?.lastSuccessAt == null || status.failure != null) return null
        val known = notifiedDao.keys(kind.name).toSet()
        val new = rows(kind).filter { it.key !in known }
        notifiedDao.insert((new.map { it.key } + FIRST_RUN_DONE).map { NotifiedEntity(kind.name, it) })
        val reported = new.filterNot { it.quiet }
        return if (known.isEmpty() || reported.isEmpty()) null else Changes(kind, reported.map { it.item })
    }

    private suspend fun rows(kind: ChangeKind): List<Row> {
        val today = LocalDate.now(clock)
        val term = accountDao.periods().current()
        return when (kind) {
            ChangeKind.Grades -> grades(term)
            ChangeKind.Tests -> examDao.all().map {
                Row(it.id.toString(), ChangeItem(it.subjectName, date = it.deadline, detail = it.type.ifBlank { null }))
            }
            ChangeKind.Absences -> absences(term, today)
            ChangeKind.Timetable -> lessonDao.from(today).filter { it.status != LessonStatus.Planned }.map {
                val item = ChangeItem(
                    it.subjectName,
                    date = it.date,
                    position = it.position.takeIf { position -> position > 0 },
                    lessonStatus = it.status,
                    teacher = it.teacherName,
                    room = it.room,
                )
                Row("${it.id}|${it.date}|${it.position}|${it.changeId}", item)
            }
        }
    }

    // An older term can fail without failing the domain, so its grades may all arrive on a later sync.
    private suspend fun grades(term: PeriodEntity?): List<Row> {
        val read = gradeReadDao.ids().toSet()
        return gradeDao.all().map {
            val item = ChangeItem(it.subjectName, detail = it.content, note = it.columnName.ifBlank { null })
            Row(it.id.toString(), item, quiet = it.id in read || it.periodId != term?.id)
        }
    }

    // Keyed without the status, so excusing an absence does not announce it again. The calendar loads
    // months from before the term outside a sync, and those rows are old news.
    private suspend fun absences(term: PeriodEntity?, today: LocalDate): List<Row> {
        val start = attendanceStart(term, today)
        return attendanceDao.all().filter { it.status.isAbsence }.map {
            val item = ChangeItem(it.subjectName, date = it.date, position = it.position, detail = it.presenceName)
            Row("${it.id}|${it.date}", item, quiet = it.date < start)
        }
    }

    private companion object {
        /** Stored by every run, so an account with no rows yet does not have a first run forever. */
        const val FIRST_RUN_DONE = ""
    }
}

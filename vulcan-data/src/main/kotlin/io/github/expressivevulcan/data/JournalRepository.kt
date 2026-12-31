package io.github.expressivevulcan.data

import androidx.room.withTransaction
import io.github.expressivevulcan.data.db.*
import io.github.expressivevulcan.hebe.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

/** Optional school services are fetched independently of the register, on demand. */
class JournalRepository internal constructor(
    private val db: VulcanDatabase,
    private val remote: VulcanRemote,
    private val clock: Clock,
    private val local: Mutex,
    private val closed: () -> Boolean,
) {
    internal val network = Mutex()
    private val dao = db.journalDao()
    fun entries(shelf: Shelf) = dao.observe(shelf)
    val mailboxCounts = dao.mailboxCounts().map { counts -> counts.associate { it.shelf to it.total } }
    fun entry(shelf: Shelf, id: String) = dao.entry(shelf, id)
    val flags = dao.flags().map { it.toSet() }
    val account = db.accountDao().observeAccount()

    suspend fun refresh(shelf: Shelf): Unit = network.withLock {
        if (closed() || shelf == Shelf.Drafts) return
        val cached = db.accountDao().account() ?: return
        if (cached.isSample) return
        val account = cached.toRemote(emptyList())
        val today = LocalDate.now(clock)
        val rows = when (shelf) {
            Shelf.Inbox, Shelf.Sent, Shelf.Trash ->
                remote.messages(account, MailFolder.valueOf(shelf.name)).map { it.entry(shelf) }
            Shelf.Contacts -> remote.contacts(account).map { it.entry() }
            else -> {
                val september = LocalDate.of(if (today.monthValue < 9) today.year - 1 else today.year, 9, 1)
                val from = cached.journalStart ?: september
                val to = cached.journalEnd ?: september.plusYears(1).minusDays(1)
                remote.bulletins(account, Bulletin.valueOf(shelf.name), from, to).map { it.entry(shelf) }
            }
        }
        dao.replace(shelf, rows)
        val loaded = loadedFlag(shelf)
        if (!dao.flagged(loaded)) dao.set(JournalFlag(loaded))
    }

    suspend fun flag(name: String, enabled: Boolean) = local.withLock {
        if (!closed()) {
            if (enabled) dao.set(JournalFlag(name)) else dao.unset(name)
        }
    }

    // Stay below the SQLite parameter limit even when Select all spans several pages.
    private suspend fun setFlags(names: List<String>, enabled: Boolean) {
        if (enabled) dao.setFlags(names.map(::JournalFlag))
        else names.chunked(500).forEach { dao.unsetFlags(it) }
    }

    suspend fun star(ids: Collection<String>, enabled: Boolean) = local.withLock {
        if (!closed()) db.withTransaction { setFlags(ids.map { "star:$it" }, enabled) }
    }

    /** Apply the selection locally before waiting for any network acknowledgement. */
    suspend fun markRead(messages: List<JournalEntry>, read: Boolean) {
        require(messages.all { it.shelf == Shelf.Inbox && !it.withdrawn })
        val notify = local.withLock {
            if (closed()) return
            db.withTransaction {
                setFlags(messages.map { "unread:${it.id}" }, enabled = !read)
                if (!read) return@withTransaction emptyList()
                val readFlags = messages.map { "read:${it.id}" }
                val previous = readFlags.chunked(500).flatMap { dao.existingFlags(it) }.toHashSet()
                val unread = messages.filter { it.unread && "read:${it.id}" !in previous }
                setFlags(readFlags, true)
                unread
            }
        }
        // Release the network gate between messages so a large selection cannot block a send.
        for (row in notify) network.withLock {
            if (closed()) return
            val cached = db.accountDao().account() ?: return
            if (cached.isSample) return
            remote.read(cached.toRemote(emptyList()), row.id)
        }
    }

    /** Only move a message after the server accepts it. */
    suspend fun trash(shelf: Shelf, id: String) = network.withLock {
        require(shelf == Shelf.Inbox || shelf == Shelf.Sent)
        check(!closed())
        val row = checkNotNull(dao.entry(shelf, id).first())
        val cached = checkNotNull(db.accountDao().account())
        if (!cached.isSample) {
            check(!row.id.startsWith("local-sent:"))
            remote.trash(cached.toRemote(emptyList()), row.id)
        }
        db.withTransaction {
            dao.remove(row)
            dao.save(listOf(row.copy(shelf = Shelf.Trash, unread = false)))
            dao.unset("unread:$id")
        }
    }

    suspend fun saveDraft(draft: JournalEntry) = local.withLock {
        require(draft.shelf == Shelf.Drafts)
        if (!closed()) {
            if (draft.title.isBlank() && draft.body.isBlank() && draft.people.isEmpty()) dao.deleteDraft(draft.id)
            else dao.save(listOf(draft.stamped()))
        }
    }

    suspend fun discard(id: String) = local.withLock {
        if (!closed()) dao.deleteDraft(id)
    }

    suspend fun send(draft: JournalEntry) = network.withLock {
        check(!closed())
        require(draft.shelf == Shelf.Drafts && draft.people.isNotEmpty())
        require(draft.title.isNotBlank() && draft.body.isNotBlank())
        val cached = checkNotNull(db.accountDao().account())
        if (!cached.isSample) {
            remote.send(cached.toRemote(emptyList()), draft.people, draft.title.trim(), draft.body, draft.thread)
        }
        db.withTransaction {
            dao.deleteDraft(draft.id)
            // The server assigns the message key. Never send a draft UUID to messages/status.
            val id = if (cached.isSample) draft.id else "local-sent:${draft.id}"
            dao.save(listOf(draft.stamped().copy(shelf = Shelf.Sent, id = id)))
        }
    }

    suspend fun justify(row: AttendanceEntity, reason: String) = network.withLock {
        check(!closed())
        val cached = checkNotNull(db.accountDao().account())
        require(isParent(cached.loginRole) == true && reason.isNotBlank() && !cached.isSample)
        val lesson = requireNotNull(row.lessonClassId)
        val current = db.attendanceDao().between(row.date, row.date).single { it.id == row.id }
        check(current.lessonClassId == lesson && current.status == AttendanceStatus.Absent)
        check(current.justificationStatus == null && !dao.flagged("requested:$lesson"))
        remote.justify(cached.toRemote(emptyList()), lesson, reason.trim())
        dao.set(JournalFlag("requested:$lesson"))
    }

    private fun JournalEntry.stamped(): JournalEntry {
        val now = LocalDateTime.now(clock)
        return copy(date = now.toLocalDate(), time = now.toLocalTime().toString())
    }
}

/** Set by a shelf's first good answer, which is what tells an empty shelf from one that was never fetched. */
internal fun loadedFlag(shelf: Shelf) = "loaded:${shelf.name}"

internal fun MailAddress.entry() = JournalEntry(Shelf.Contacts, key, name, detail = group.orEmpty(), people = listOf(this))

internal fun RemoteMail.entry(shelf: Shelf) = JournalEntry(
    shelf, key, subject.trim(), if (withdrawn) "" else content, sent?.toLocalDate(), sent?.toLocalTime()?.toString().orEmpty(),
    people = if (shelf == Shelf.Sent) receivers else listOf(sender),
    thread = thread, attachments = if (withdrawn) emptyList() else attachments,
    unread = shelf == Shelf.Inbox && read.isNullOrBlank() && !withdrawn, withdrawn = withdrawn,
)

internal fun RemoteBulletin.entry(shelf: Shelf): JournalEntry {
    val assigned = date?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val whenDue = deadline ?: from ?: day ?: assigned
    val time = if (shelf == Shelf.Homework) "" else slot?.let { "${it.start}–${it.end}" } ?: date?.drop(11)?.take(5).orEmpty()
    val author = change?.teacherPrimary ?: teacherPrimary ?: teacher ?: creator ?: sender
    return JournalEntry(
        shelf, "$id:$whenDue", title?.takeIf(String::isNotBlank) ?: why ?: subject?.name ?: extra ?: description.orEmpty(),
        listOfNotNull(content, topic, note, agenda, info, online, pupilDescription, description,
            change?.effect, change?.pupilNote, change?.reason).filter { it.isNotBlank() }.distinct().joinToString("\n"),
        whenDue, time, listOfNotNull(author?.displayName, where, change?.room?.code ?: room?.code, to?.let { "→ $it" })
            .filter { it.isNotBlank() }.joinToString(" · "),
        attachments = attachments, answerRequired = answerRequired,
        homework = if (shelf == Shelf.Homework) io.github.expressivevulcan.data.db.HomeworkInfo(
            subject?.name, assigned, createdAt, answerAt, deadline,
        ) else null,
    )
}

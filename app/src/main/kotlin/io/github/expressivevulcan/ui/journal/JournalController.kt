package io.github.expressivevulcan.ui.journal

import androidx.compose.runtime.*
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.JournalRepository
import io.github.expressivevulcan.data.db.*
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.ui.teachers.nameKey
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.util.UUID

internal enum class SchoolPage(val title: Int, val icon: Int, val shelf: Shelf? = null) {
    Meetings(R.string.journal_meetings, R.drawable.ic_person, Shelf.Meetings),
    Announcements(R.string.journal_announcements, R.drawable.ic_notifications, Shelf.Announcements),
    Extra(R.string.journal_extra, R.drawable.ic_more_time, Shelf.Extra),
    Planned(R.string.journal_planned, R.drawable.ic_calendar_month, Shelf.Planned),
    Praise(R.string.journal_praise, R.drawable.ic_star),
    Surveys(R.string.journal_surveys, R.drawable.ic_assignment),
    Homework(R.string.journal_homework, R.drawable.ic_task_alt, Shelf.Homework),
}

internal fun JournalEntry.isUnread(flags: Set<String>) = shelf == Shelf.Inbox && !withdrawn &&
    ("unread:$id" in flags || (unread && "read:$id" !in flags))
internal fun JournalEntry.names() = people.joinToString { it.name }

internal fun List<MailAddress>.teacher(name: String): MailAddress? =
    filter { nameKey(it.name.substringBefore(" (").substringBefore(" [")) == nameKey(name) }
        .distinctBy { it.key }.singleOrNull()

/** Owned by the account's HomeViewModel so a navigation animation cannot cancel an accepted send. */
internal class JournalController(val store: JournalRepository, private val scope: CoroutineScope) {
    val flags = store.flags.stateIn(scope, SharingStarted.WhileSubscribed(0), emptySet())
    val unread = combine(store.entries(Shelf.Inbox), store.flags) { rows, flags -> rows.count { it.isUnread(flags) } }
    val loading = mutableStateMapOf<Shelf, Boolean>()
    val failed = mutableStateMapOf<Shelf, Boolean>()
    var notice by mutableIntStateOf(0)
    var sending by mutableStateOf(false)
        private set
    var completed by mutableStateOf<String?>(null)
    var draft by mutableStateOf<JournalEntry?>(null)
        private set
    var draftError by mutableIntStateOf(0)
        private set
    private val saves = mutableMapOf<String, Job>()

    private suspend fun attempt(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    fun refresh(shelf: Shelf) {
        if (loading[shelf] == true || shelf == Shelf.Drafts) return
        loading[shelf] = true
        failed[shelf] = false
        scope.launch {
            failed[shelf] = !attempt { store.refresh(shelf) }
            loading[shelf] = false
        }
    }

    fun flag(name: String, enabled: Boolean) {
        scope.launch { store.flag(name, enabled) }
    }

    fun read(message: JournalEntry) {
        scope.launch {
            if ("unread:${message.id}" in flags.value) store.flag("unread:${message.id}", false)
            else if (!attempt { store.read(message) }) notice = R.string.journal_local_read
        }
    }

    fun begin(source: JournalEntry? = null, forward: Boolean = false): String {
        val next = when {
            source == null -> JournalEntry(Shelf.Drafts, UUID.randomUUID().toString(), "")
            source.shelf == Shelf.Drafts -> source
            forward -> JournalEntry(Shelf.Drafts, UUID.randomUUID().toString(), "Fwd: ${source.title}",
                "\n\n${source.names()}\n${source.body}")
            else -> JournalEntry(Shelf.Drafts, UUID.randomUUID().toString(),
                if (source.title.startsWith("Re:", true)) source.title else "Re: ${source.title}",
                people = source.people, thread = source.thread)
        }
        draftError = 0
        completed = null
        edit(next)
        return next.id
    }

    fun edit(value: JournalEntry) {
        draft = value
        draftError = 0
        saves[value.id]?.cancel()
        saves[value.id] = scope.launch {
            delay(180)
            persist(value)
        }
    }

    private suspend fun persist(value: JournalEntry) {
        if (!attempt { store.saveDraft(value) }) draftError = R.string.journal_save_error
        saves.remove(value.id, currentCoroutineContext().job)
    }

    fun flush(id: String) {
        val current = draft?.takeIf { it.id == id && !sending } ?: return
        saves.remove(id)?.cancel()
        saves[id] = scope.launch { persist(current) }
    }

    fun finish(discard: Boolean, sample: Boolean) {
        val current = draft ?: return
        if (sending) return
        sending = true
        scope.launch {
            saves.remove(current.id)?.cancelAndJoin()
            val success = attempt {
                if (discard) store.discard(current.id) else {
                    store.saveDraft(current)
                    store.send(current)
                }
            }
            if (success) {
                draft = null
                completed = current.id
                if (!discard) notice = if (sample) R.string.journal_preview_send else R.string.journal_sent_ok
            } else {
                draftError = if (discard) R.string.journal_save_error else R.string.journal_send_error
            }
            sending = false
        }
    }

    var request by mutableStateOf<AttendanceEntity?>(null)
    var submitting by mutableStateOf(false)
    var requestFailed by mutableStateOf(false)
    fun justify(reason: String) {
        val row = request ?: return
        if (submitting) return
        submitting = true
        scope.launch {
            requestFailed = !attempt { store.justify(row, reason) }
            if (!requestFailed) request = null
            submitting = false
        }
    }
}

package io.github.expressivevulcan.ui.journal

import androidx.compose.runtime.*
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.JournalRepository
import io.github.expressivevulcan.data.db.*
import io.github.expressivevulcan.data.person
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.ui.teachers.nameKey
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal enum class SchoolPage(val title: Int, val icon: Int, val shelf: Shelf? = null) {
    Meetings(R.string.journal_meetings, R.drawable.ic_groups, Shelf.Meetings),
    Announcements(R.string.journal_announcements, R.drawable.ic_campaign, Shelf.Announcements),
    Extra(R.string.journal_extra, R.drawable.ic_more_time, Shelf.Extra),
    Planned(R.string.journal_planned, R.drawable.ic_event_note, Shelf.Planned),
    Praise(R.string.journal_praise, R.drawable.ic_workspace_premium),
    Surveys(R.string.journal_surveys, R.drawable.ic_quiz),
    Homework(R.string.journal_homework, R.drawable.ic_menu_book, Shelf.Homework),
}

internal fun JournalEntry.isUnread(flags: Set<String>) = shelf == Shelf.Inbox && !withdrawn &&
    ("unread:$id" in flags || (unread && "read:$id" !in flags))
internal fun JournalEntry.names() = people.joinToString { it.person().name }

internal fun List<MailAddress>.teacher(name: String): MailAddress? =
    filter { nameKey(it.person().name) == nameKey(name) }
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
        scope.launch {
            if (!attempt { store.flag(name, enabled) }) notice = R.string.journal_action_error
        }
    }

    fun markRead(messages: List<JournalEntry>, read: Boolean) {
        scope.launch {
            if (!attempt { store.markRead(messages, read) }) notice = R.string.journal_local_read
        }
    }

    fun star(ids: Collection<String>, enabled: Boolean) {
        scope.launch {
            if (!attempt { store.star(ids, enabled) }) notice = R.string.journal_action_error
        }
    }

    var removing by mutableStateOf(false)
        private set

    fun remove(shelf: Shelf, ids: List<String>) {
        if (removing || ids.isEmpty()) return
        removing = true
        scope.launch {
            try {
                for (id in ids) {
                    if (shelf == Shelf.Drafts) {
                        saves.remove(id)?.cancelAndJoin()
                        if (draft?.id == id) draft = null
                        if (!attempt { store.discard(id) }) notice = R.string.journal_save_error
                    } else if (!attempt { store.trash(shelf, id) }) {
                        notice = R.string.journal_trash_error
                    }
                }
            } finally {
                removing = false
            }
        }
    }

    suspend fun restore(id: String) {
        if (draft?.id == id || completed == id) return
        val saved = store.entry(Shelf.Drafts, id).first()
        if (draft == null && completed != id) draft = saved ?: JournalEntry(Shelf.Drafts, id, "")
    }

    fun begin(source: JournalEntry? = null, forward: Boolean = false): String {
        val next = when {
            source == null -> JournalEntry(Shelf.Drafts, UUID.randomUUID().toString(), "")
            source.shelf == Shelf.Drafts -> draft?.takeIf { it.id == source.id } ?: source
            forward -> JournalEntry(Shelf.Drafts, UUID.randomUUID().toString(), "Fwd: ${source.title}",
                forwardBody(source.names(), source.body))
            else -> JournalEntry(Shelf.Drafts, UUID.randomUUID().toString(),
                if (source.title.startsWith("Re:", true)) source.title else "Re: ${source.title}",
                people = source.people, thread = source.thread)
        }
        draftError = 0
        completed = null
        edit(next)
        return next.id
    }

    /** Apply edits to the latest version, including callbacks arriving in the same frame. */
    fun update(id: String, change: (JournalEntry) -> JournalEntry) {
        if (!sending) draft?.takeIf { it.id == id }?.let { edit(change(it)) }
    }

    private fun edit(value: JournalEntry) {
        draft = value
        draftError = 0
        saves[value.id]?.cancel()
        saves[value.id] = scope.launch {
            delay(180)
            persist(value)
        }
    }

    private suspend fun persist(value: JournalEntry) {
        if (!attempt { store.saveDraft(value) }) {
            if (draft?.id == value.id) draftError = R.string.journal_save_error
            notice = R.string.journal_save_error
        }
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
            if (!discard && !attempt { store.saveDraft(current) }) {
                draftError = R.string.journal_save_error
                sending = false
                return@launch
            }
            val success = attempt {
                if (discard) store.discard(current.id) else store.send(current)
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

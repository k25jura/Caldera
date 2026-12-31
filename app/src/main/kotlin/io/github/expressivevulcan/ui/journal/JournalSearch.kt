package io.github.expressivevulcan.ui.journal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.ui.teachers.searchText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Build only while searching. Each HTML message is parsed at most once per search session. */
internal class JournalSearch(entries: List<JournalEntry>) {
    private val documents = entries.map { row ->
        row to lazy {
            searchText(buildString {
                appendLine(row.title)
                row.homework?.subject?.let { appendLine(it) }
                appendLine(row.names())
                appendLine(row.detail)
                row.attachments.forEach { appendLine(it.name) }
                if (!row.withdrawn) append(plainMessage(row.body))
            })
        }
    }

    suspend fun find(query: String): List<JournalEntry> = withContext(Dispatchers.Default) {
        val words = searchText(query).split(' ').filter(String::isNotEmpty)
        documents.mapNotNull { (row, document) ->
            ensureActive()
            if (words.all { it in document.value }) row else null
        }
    }
}

/** A null result is still loading. Never briefly show the entire mailbox for a pending search. */
@Composable
internal fun matchingEntries(entries: List<JournalEntry>, query: String): List<JournalEntry>? {
    if (query.isBlank()) return entries
    val search = remember(entries) { JournalSearch(entries) }
    // Restart the state as well as the worker. Select all must never act on the previous query.
    return key(search, query) {
        val matches by produceState<List<JournalEntry>?>(null) { value = search.find(query) }
        matches
    }
}

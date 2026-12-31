package io.github.expressivevulcan.data.db

import androidx.room.*
import io.github.expressivevulcan.hebe.Attachment
import io.github.expressivevulcan.hebe.MailAddress
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime

/** Server snapshots are replaced independently. Drafts and user actions have separate lifetimes. */
enum class Shelf { Inbox, Sent, Trash, Drafts, Contacts, Homework, Meetings, Announcements, Extra, Planned }

@Entity(tableName = "journal", primaryKeys = ["shelf", "id"])
data class JournalEntry(
    val shelf: Shelf,
    val id: String,
    val title: String,
    val body: String = "",
    val date: LocalDate? = null,
    val time: String = "",
    val detail: String = "",
    val people: List<MailAddress> = emptyList(),
    val thread: String? = null,
    val attachments: List<Attachment> = emptyList(),
    val unread: Boolean = false,
    val withdrawn: Boolean = false,
    val answerRequired: Boolean = false,
    @Embedded(prefix = "assignment_") val homework: HomeworkInfo? = null,
)

data class HomeworkInfo(
    val subject: String? = null,
    val assignedOn: LocalDate? = null,
    val createdAt: LocalDateTime? = null,
    val answerAt: LocalDateTime? = null,
    val deadline: LocalDate? = null,
)

@Entity(tableName = "journal_flag")
data class JournalFlag(@PrimaryKey val name: String)

internal class JournalConverters {
    @TypeConverter fun timestamp(value: LocalDateTime?): String? = value?.toString()
    @TypeConverter fun timestamp(value: String?): LocalDateTime? = value?.let(LocalDateTime::parse)
    @TypeConverter fun addresses(value: List<MailAddress>) = Json.encodeToString(value)
    @TypeConverter fun addresses(value: String): List<MailAddress> = Json.decodeFromString(value)
    @TypeConverter fun files(value: List<Attachment>) = Json.encodeToString(value)
    @TypeConverter fun files(value: String): List<Attachment> = Json.decodeFromString(value)
}

data class MailboxCount(val shelf: Shelf, val total: Int)

@Dao
interface JournalDao {
    @Query("SELECT shelf, COUNT(*) AS total FROM journal WHERE shelf IN ('Inbox','Sent','Drafts','Trash') GROUP BY shelf")
    fun mailboxCounts(): Flow<List<MailboxCount>>

    @Query("SELECT * FROM journal WHERE shelf = :shelf ORDER BY date DESC, time DESC, title")
    fun observe(shelf: Shelf): Flow<List<JournalEntry>>

    @Query("SELECT name FROM journal_flag")
    fun flags(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM journal_flag WHERE name = :name)")
    suspend fun flagged(name: String): Boolean

    @Upsert suspend fun set(flag: JournalFlag)
    @Upsert suspend fun setFlags(flags: List<JournalFlag>)

    @Query("SELECT name FROM journal_flag WHERE name IN (:names)")
    suspend fun existingFlags(names: List<String>): List<String>

    @Query("DELETE FROM journal_flag WHERE name IN (:names)")
    suspend fun unsetFlags(names: List<String>)

    @Query("DELETE FROM journal_flag WHERE name = :name")
    suspend fun unset(name: String)

    @Upsert suspend fun save(rows: List<JournalEntry>)

    @Query("SELECT * FROM journal WHERE shelf = :shelf AND id = :id LIMIT 1")
    fun entry(shelf: Shelf, id: String): Flow<JournalEntry?>

    @Delete suspend fun remove(row: JournalEntry)

    @Query("DELETE FROM journal WHERE shelf = 'Drafts' AND id = :id")
    suspend fun deleteDraft(id: String)

    @Query("DELETE FROM journal WHERE shelf = :shelf")
    suspend fun clear(shelf: Shelf)

    @Transaction
    suspend fun replace(shelf: Shelf, rows: List<JournalEntry>) {
        require(shelf != Shelf.Drafts && rows.all { it.shelf == shelf })
        clear(shelf)
        save(rows)
    }

    @Query("DELETE FROM journal") suspend fun deleteAll()
    @Query("DELETE FROM journal_flag") suspend fun clearFlags()
}

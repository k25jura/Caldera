package io.github.expressivevulcan.data

import android.content.Context
import androidx.room.withTransaction
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.registry.AccountsDatabase
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.keystore.AndroidKeyStoreDeviceKey
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Owns the list of accounts and one open [VulcanRepository] for each. Each repository has its own
 * database, remote and lock, so a switch leaves a running sync to finish in its own account.
 * [start] must complete before anything reads [activeRepository], which throws until then.
 */
class AccountManager(
    private val context: Context,
    private val registry: AccountsDatabase,
    private val remoteFor: (keyAlias: String) -> VulcanRemote,
    private val clock: Clock,
) {

    private class OpenAccount(val database: VulcanDatabase, val repository: VulcanRepository)

    private val dao = registry.registryDao()
    private val lock = Mutex()
    private val opened = ConcurrentHashMap<String, OpenAccount>()

    // Written only under lock. Kept apart from opened because it exists before any row names it.
    private var primary: OpenAccount? = null

    // Written under lock, but read from anywhere through activeRepository.
    @Volatile
    private lateinit var active: MutableStateFlow<VulcanRepository>
    private val activeId = MutableStateFlow<String?>(null)

    val accounts: Flow<List<StoredAccount>> = dao.observeAll()
    val activeAccountId: StateFlow<String?> = activeId.asStateFlow()
    val activeRepository: StateFlow<VulcanRepository> get() = active

    /** Seeds and opens. Safe to call again: it adds no second row and reopens nothing. */
    suspend fun start() = lock.withLock {
        dropAccountsWithoutFiles()
        if (dao.all().isEmpty()) seedFromPrimary()

        val rows = dao.all()
        rows.forEach(::open)
        deleteOrphanFiles(rows)

        val stored = dao.activeId()
        val current = rows.firstOrNull { it.id == stored } ?: rows.firstOrNull()
        when {
            current == null -> dao.clearActive()
            current.id != stored -> dao.setActive(current.id)
        }
        publish(if (current != null) open(current).repository else primary().repository, current?.id)
    }

    suspend fun switchTo(id: String) = lock.withLock {
        val repository = repository(id)
        // Cancelled between the two, the stored id and the published one would name different accounts.
        withContext(NonCancellable) {
            dao.setActive(id)
            publish(repository, id)
        }
    }

    fun repository(id: String): VulcanRepository = requireNotNull(opened[id]) { "Account $id is not open" }.repository

    /** Only for tests, which reopen the same files. The app keeps these open for its whole life. */
    internal fun closeAll() {
        (opened.values + listOfNotNull(primary)).distinct().forEach { it.database.close() }
        opened.clear()
        primary = null
    }

    /**
     * A new file is created inside the pairing transaction, so a row without one is an interrupted
     * add or sign-out. Opening it would make an empty database that passes for a paired account.
     */
    private suspend fun dropAccountsWithoutFiles() {
        dao.all()
            .filterNot { context.getDatabasePath(it.databaseName).exists() }
            .forEach { dao.delete(it.id) }
    }

    /** Reads vulcan.db and writes only to the registry. The key and every other row stay as they are. */
    private suspend fun seedFromPrimary() {
        val stored = primary().database.accountDao().account()?.takeUnless { it.isSample } ?: return
        val row = StoredAccount(
            id = UUID.randomUUID().toString(),
            pupilId = stored.pupilId,
            unitId = stored.unitId,
            tenantUrl = stored.tenantUrl,
            loginId = stored.loginId,
            pupilName = stored.pupilName,
            classDisplay = stored.classDisplay,
            databaseName = PRIMARY_DATABASE,
            keyAlias = AndroidKeyStoreDeviceKey.DEFAULT_ALIAS,
            isParent = null,
            picturePath = null,
            position = 0,
        )
        registry.withTransaction {
            dao.upsert(row)
            dao.setActive(row.id)
        }
    }

    /** A crash between creating a file and writing its row must not leave a pupil's data behind. */
    private fun deleteOrphanFiles(rows: List<StoredAccount>) {
        val listed = rows.map { it.databaseName }.toSet()
        context.databaseList()
            .mapNotNull { ACCOUNT_FILE.matchEntire(it)?.groupValues?.get(1) }
            .distinct()
            .filterNot { it in listed }
            .forEach(context::deleteDatabase)
    }

    private fun open(row: StoredAccount): OpenAccount = opened.getOrPut(row.id) {
        // A second Room instance on one file would miss the first one's writes.
        if (row.databaseName == PRIMARY_DATABASE) primary() else connect(row.databaseName, row.keyAlias)
    }

    /** vulcan.db with the original key: sample data and the first pairing live here. */
    private fun primary(): OpenAccount =
        primary ?: connect(PRIMARY_DATABASE, AndroidKeyStoreDeviceKey.DEFAULT_ALIAS).also { primary = it }

    private fun connect(databaseName: String, keyAlias: String): OpenAccount {
        val database = VulcanDatabase.create(context, databaseName)
        return OpenAccount(database, VulcanRepository(database, remoteFor(keyAlias), clock))
    }

    // The repository goes first: whoever sees the new id then reads the matching repository.
    private fun publish(repository: VulcanRepository, id: String?) {
        if (::active.isInitialized) active.value = repository else active = MutableStateFlow(repository)
        activeId.value = id
    }

    private companion object {
        const val PRIMARY_DATABASE = "vulcan.db"

        // Never matches vulcan.db. The side files count, as a crash can outlive the database itself.
        val ACCOUNT_FILE = Regex("""(vulcan-.+\.db)(-wal|-shm|-journal)?""")
    }
}

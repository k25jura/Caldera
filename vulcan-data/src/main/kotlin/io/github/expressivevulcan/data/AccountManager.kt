package io.github.expressivevulcan.data

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.registry.AccountsDatabase
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.HebeException
import io.github.expressivevulcan.keystore.AndroidKeyStoreDeviceKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.Clock
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The active id and its repository as one value. Sample data and the pairing state have no [id]. */
class ActiveAccount(val id: String?, val repository: VulcanRepository)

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

    private class OpenAccount(val database: VulcanDatabase, val repository: VulcanRepository, val remote: VulcanRemote)

    private val dao = registry.registryDao()
    private val lock = Mutex()
    private val opened = ConcurrentHashMap<String, OpenAccount>()

    // Written only under lock. Kept apart from opened because it exists before any row names it.
    private var primary: OpenAccount? = null

    // Written under lock, but read from anywhere through activeRepository.
    @Volatile
    private lateinit var active: MutableStateFlow<VulcanRepository>
    private val activeId = MutableStateFlow<String?>(null)

    @Volatile
    private lateinit var snapshot: ActiveAccount

    val accounts: Flow<List<StoredAccount>> = dao.observeAll()
    val activeAccountId: StateFlow<String?> = activeId.asStateFlow()
    val activeRepository: StateFlow<VulcanRepository> get() = active

    /** For a caller that needs both at once: the two flows above change one after the other. */
    val activeAccount: ActiveAccount get() = snapshot

    /** Seeds and opens. Safe to call again: it adds no second row and reopens nothing. */
    suspend fun start() = lock.withLock {
        dropAccountsWithoutFiles()
        if (dao.all().isEmpty()) seedFromPrimary()

        val rows = dao.all()
        rows.forEach { row ->
            val openedAccount = open(row)
            if (row.isParent == null) {
                openedAccount.database.accountDao().account()?.let { cached ->
                    if (isParent(cached.loginRole) != null) keepRegistryCurrent(row, cached)
                }
            }
        }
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

    /** False when [id] has no row any more, so the caller can delete the file it just wrote. */
    suspend fun setPicture(id: String, path: String?): Boolean = withContext(NonCancellable) {
        lock.withLock {
            if (dao.byId(id) == null) {
                false
            } else {
                dao.updatePicture(id, path)
                true
            }
        }
    }

    fun repository(id: String): VulcanRepository = requireNotNull(opened[id]) { "Account $id is not open" }.repository

    /**
     * Registers and fetches before anything is written, so a failure leaves the phone as it was and
     * reaches the caller as it is. The lock is not held over the network: a switch must not wait for it.
     */
    suspend fun pair(token: String, pin: String, symbol: String): PairingResult {
        val (keyAlias, remote) = lock.withLock { keyForNewLogin() }
        return try {
            val tenantUrl = remote.register(token, pin, symbol).tenantUrl
            val fetched = remote.accounts(tenantUrl)
            if (fetched.isEmpty()) throw NoAccountsException()
            val session = PairingSession(keyAlias, tenantUrl, fetched, remote)
            lock.withLock {
                val rows = dao.all()
                val missing = fetched.filterNot { rows.hold(it, tenantUrl) }
                when {
                    missing.isEmpty() -> {
                        releaseKey(keyAlias, remote)
                        PairingResult.AlreadyAdded
                    }
                    fetched.size == 1 -> PairingResult.Added(store(session, missing.single(), rows))
                    else -> PairingResult.ChoosePupil(missing.map { it.toChoice() }, session)
                }
            }
        } catch (e: Exception) {
            releaseKeyAfter(e, keyAlias, remote)
            throw e
        }
    }

    /** A pupil who reached the phone since the session began is not added twice: their row's id comes back. */
    suspend fun addPupil(session: PairingSession, pupilId: Int): String = lock.withLock {
        check(!session.ended) { "The pairing has ended" }
        if (session.keyInRegistry && dao.countUsingAlias(session.keyAlias) == 0) {
            session.ended = true
            error("The key went with its last account")
        }
        val offered = session.accounts.filter { it.pupil.id == pupilId }
        require(offered.isNotEmpty()) { "Pupil $pupilId is not on this login" }
        val rows = dao.all()
        val account = offered.firstOrNull { !rows.hold(it, session.tenantUrl) }
            ?: return@withLock rows.first { row -> offered.any { row.matches(it, session.tenantUrl) } }.id
        try {
            store(session, account, rows)
        } catch (e: Exception) {
            session.ended = true
            releaseKeyAfter(e, session.keyAlias, session.remote)
            throw e
        }
    }

    suspend fun cancelPairing(session: PairingSession) = withContext(NonCancellable) {
        lock.withLock {
            session.ended = true
            releaseKey(session.keyAlias, session.remote)
        }
    }

    /** Empty on any server trouble, so "Add account" falls through to the form. */
    suspend fun otherPupils(): List<PupilChoice> {
        val (row, remote) = activeLogin() ?: return emptyList()
        val fetched = try {
            remote.accounts(row.tenantUrl)
        } catch (_: IOException) {
            return emptyList()
        } catch (_: HebeException) {
            return emptyList()
        }
        val rows = dao.all()
        return fetched.filterNot { rows.hold(it, row.tenantUrl) }.map { it.toChoice() }
    }

    /** Needs no token: the pupil joins the active login, sharing its key and tenant. */
    suspend fun addFromExistingLogin(pupilId: Int): String {
        val (row, remote) = checkNotNull(activeLogin()) { "No active account" }
        val fetched = remote.accounts(row.tenantUrl)
        val session = PairingSession(row.keyAlias, row.tenantUrl, fetched, remote).apply { keyInRegistry = true }
        return addPupil(session, pupilId)
    }

    /**
     * Removes this account and no other. Each step leaves what [start] can recover: the active id
     * moves first, the picture goes before the file, and the file before the row, as a row with no
     * file is dropped while a file with no row would outlive it. [VulcanRepository.close] waits for a
     * running sync, so the file and key outlast it; the caller cancels the sync to skip the wait.
     * The last account in vulcan.db is the exception: the published id waits for the new repository,
     * as a screen keyed on that id would otherwise build itself on the one being closed.
     */
    suspend fun signOut(id: String) = withContext(NonCancellable) {
        lock.withLock {
            val rows = dao.all()
            val row = rows.firstOrNull { it.id == id } ?: return@withLock
            val others = rows - row
            val next = others.firstOrNull { it.position > row.position } ?: others.firstOrNull()
            val target = open(row)
            when {
                next == null -> {
                    dao.clearActive()
                    if (row.databaseName != PRIMARY_DATABASE) publish(primary().repository, null)
                }
                activeId.value == id -> {
                    val repository = open(next).repository
                    dao.setActive(next.id)
                    publish(repository, next.id)
                }
            }
            opened.remove(id)
            target.repository.close()
            target.database.close()
            row.picturePath?.let { File(it).delete() }
            context.deleteDatabase(row.databaseName)
            dao.delete(id)
            if (row.databaseName == PRIMARY_DATABASE) {
                primary = null
                if (others.isEmpty()) publish(primary().repository, null)
            }
            // Last, so a failure here can't leave the fallback closed. The original key goes too:
            // this is the one path that removes it, and addPupil refuses a session that relied on it.
            if (dao.countUsingAlias(row.keyAlias) == 0) target.remote.forgetDevice()
        }
    }

    /** Fills vulcan.db with sample data, but never over a registered account or a real pairing that has no row yet. */
    suspend fun loadSample() = withContext(NonCancellable) {
        lock.withLock {
            if (dao.all().isNotEmpty()) return@withLock
            val fallback = primary()
            val stored = fallback.database.accountDao().account()
            if (stored == null || stored.isSample) fallback.repository.loadSampleData()
        }
    }

    /** Sample rows live in vulcan.db with no row of their own, so a real account there is left alone. */
    suspend fun leaveSample() = withContext(NonCancellable) {
        lock.withLock {
            if (dao.all().isNotEmpty()) return@withLock
            val fallback = primary()
            if (fallback.database.accountDao().account()?.isSample == true) {
                fallback.repository.signOut(forgetKey = false)
            }
        }
    }

    /** Only for tests, which reopen the same files. The app keeps these open for its whole life. */
    internal fun closeAll() {
        (opened.values + listOfNotNull(primary)).distinct().forEach { it.database.close() }
        opened.clear()
        primary = null
    }

    /**
     * A new file is created inside the pairing transaction, so a row without one is an interrupted
     * add or sign-out. Opening it would make an empty database that passes for a paired account.
     * A delete cut short can leave side files, and a new file with that name would replay them.
     */
    private suspend fun dropAccountsWithoutFiles() {
        dao.all()
            .filterNot { context.getDatabasePath(it.databaseName).exists() }
            .forEach {
                context.deleteDatabase(it.databaseName)
                dao.delete(it.id)
            }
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
            isParent = isParent(stored.loginRole),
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
        if (row.databaseName == PRIMARY_DATABASE) primary() else connect(row.databaseName, remoteFor(row.keyAlias))
    }

    /** vulcan.db with the original key: sample data and the first pairing live here. */
    private fun primary(): OpenAccount =
        primary ?: connect(PRIMARY_DATABASE, remoteFor(AndroidKeyStoreDeviceKey.DEFAULT_ALIAS)).also { primary = it }

    private fun connect(databaseName: String, remote: VulcanRemote): OpenAccount {
        val database = VulcanDatabase.create(context, databaseName)
        // The first account's id does not exist when its repository is built, so its file names it.
        val onRefreshed: suspend (AccountEntity) -> Unit = { fresh ->
            // A registry that cannot be written must not stop the sync that found the news.
            try {
                dao.all().firstOrNull { it.databaseName == databaseName }?.let { keepRegistryCurrent(it, fresh) }
            } catch (_: CancellationException) {
                // A closed Room database throws this from its own scope; only our own cancellation may stop the sync.
                currentCoroutineContext().ensureActive()
            } catch (_: SQLiteException) {
            } catch (_: IllegalStateException) {
            }
        }
        return OpenAccount(database, VulcanRepository(database, remote, clock, onAccountRefreshed = onRefreshed), remote)
    }

    /** What the server did not send is kept as it was, so a response without a login never erases a known role. */
    private suspend fun keepRegistryCurrent(row: StoredAccount, fresh: AccountEntity) {
        dao.updateDetails(
            id = row.id,
            loginId = fresh.loginId ?: row.loginId,
            pupilName = fresh.pupilName.ifBlank { row.pupilName },
            classDisplay = fresh.classDisplay ?: row.classDisplay,
            isParent = isParent(fresh.loginRole) ?: row.isParent,
        )
    }

    /** The first account takes the original key, so it lands where the sample data is replaced. */
    private suspend fun keyForNewLogin(): Pair<String, VulcanRemote> {
        if (dao.all().isEmpty()) return AndroidKeyStoreDeviceKey.DEFAULT_ALIAS to primary().remote
        val alias = "${AndroidKeyStoreDeviceKey.DEFAULT_ALIAS}-${UUID.randomUUID()}"
        return alias to remoteFor(alias)
    }

    /**
     * Writes the database, then the row, then the active id. The file is chosen here and not when the
     * session began, so a session left waiting can never overwrite vulcan.db once a row names it.
     */
    private suspend fun store(session: PairingSession, account: Account, rows: List<StoredAccount>): String =
        // Cancelled partway, the row and the published repository would name different accounts.
        withContext(NonCancellable) {
            val isFirst = rows.isEmpty() && session.keyAlias == AndroidKeyStoreDeviceKey.DEFAULT_ALIAS
            val databaseName = if (isFirst) PRIMARY_DATABASE else "vulcan-${UUID.randomUUID()}.db"
            val target = if (isFirst) primary() else connect(databaseName, session.remote)
            val row = StoredAccount(
                id = UUID.randomUUID().toString(),
                pupilId = account.pupil.id,
                unitId = account.unit.id,
                tenantUrl = session.tenantUrl,
                loginId = account.login?.id,
                pupilName = account.fullName(),
                classDisplay = account.classDisplay,
                databaseName = databaseName,
                keyAlias = session.keyAlias,
                isParent = isParent(account.login?.loginRole),
                picturePath = null,
                position = (rows.maxOfOrNull { it.position } ?: -1) + 1,
            )
            try {
                target.repository.pairedWith(account, session.tenantUrl)
                registry.withTransaction {
                    dao.upsert(row)
                    dao.setActive(row.id)
                }
            } catch (e: Exception) {
                if (!isFirst) {
                    target.database.close()
                    context.deleteDatabase(databaseName)
                }
                throw e
            }
            session.keyInRegistry = true
            opened[row.id] = target
            publish(target.repository, row.id)
            row.id
        }

    private fun List<StoredAccount>.hold(account: Account, tenantUrl: String) =
        any { it.matches(account, tenantUrl) }

    private fun StoredAccount.matches(account: Account, tenant: String): Boolean {
        if (tenantUrl != tenant || pupilId != account.pupil.id || unitId != account.unit.id) return false
        return account.login.matchesLogin(loginId, isParent)
    }

    private suspend fun activeLogin(): Pair<StoredAccount, VulcanRemote>? = lock.withLock {
        activeId.value?.let { dao.byId(it) }?.let { it to requireNotNull(opened[it.id]).remote }
    }

    /**
     * After a failed or abandoned pairing the original key stays even when no row uses it, as it
     * always has without an account. [signOut] decides by the count alone and doesn't come here.
     */
    private suspend fun releaseKey(keyAlias: String, remote: VulcanRemote) = withContext(NonCancellable) {
        val unused = dao.countUsingAlias(keyAlias) == 0
        if (unused && keyAlias != AndroidKeyStoreDeviceKey.DEFAULT_ALIAS) remote.forgetDevice()
    }

    // Trouble with the key must not hide the failure the pairing form has to show.
    private suspend fun releaseKeyAfter(failure: Exception, keyAlias: String, remote: VulcanRemote) {
        runCatching { releaseKey(keyAlias, remote) }.exceptionOrNull()?.let(failure::addSuppressed)
    }

    // The repository goes first: whoever sees the new id then reads the matching repository.
    private fun publish(repository: VulcanRepository, id: String?) {
        snapshot = ActiveAccount(id, repository)
        if (::active.isInitialized) active.value = repository else active = MutableStateFlow(repository)
        activeId.value = id
    }

    private companion object {
        const val PRIMARY_DATABASE = "vulcan.db"

        // Never matches vulcan.db. The side files count, as a crash can outlive the database itself.
        val ACCOUNT_FILE = Regex("""(vulcan-.+\.db)(-wal|-shm|-journal)?""")
    }
}

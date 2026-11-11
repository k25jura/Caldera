package io.github.expressivevulcan.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.registry.AccountsDatabase
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.Pupil
import io.github.expressivevulcan.hebe.RemoteGrade
import io.github.expressivevulcan.hebe.RemoteGradeColumn
import io.github.expressivevulcan.hebe.RemoteSubject
import io.github.expressivevulcan.keystore.AndroidKeyStoreDeviceKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class AccountManagerSignOutTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = Clock.fixed(Instant.parse("2026-10-29T06:30:00Z"), ZoneId.of("Europe/Warsaw"))
    private val registryName = "accounts-manager-sign-out-test.db"
    private val remotes = mutableMapOf<String, FakeRemote>()
    private val managers = mutableListOf<AccountManager>()
    private val pictures = File(context.filesDir, "sign-out-test-pictures")

    private lateinit var registry: AccountsDatabase
    private val dao get() = registry.registryDao()

    private val defaultRemote get() = remote(DEFAULT_ALIAS)

    @Before
    fun setUp() {
        // These tests delete vulcan.db, so they must never run inside the real app.
        check(context.packageName != "io.github.expressivevulcan") { "Refusing to run against the real package" }
        deleteFiles()
        pictures.mkdirs()
        registry = AccountsDatabase.create(context, registryName)
    }

    @After
    fun tearDown() {
        managers.forEach { it.closeAll() }
        registry.close()
        deleteFiles()
        pictures.deleteRecursively()
    }

    private fun deleteFiles() {
        context.databaseList().filter { it.startsWith("vulcan") || it.startsWith(registryName) }
            .forEach(context::deleteDatabase)
    }

    private fun manager() = AccountManager(
        context = context,
        registry = registry,
        remoteFor = { alias -> remote(alias) },
        clock = clock,
    ).also { managers += it }

    private fun remote(alias: String) = remotes.getOrPut(alias) { FakeRemote() }

    private fun pupil(id: Int, firstName: String): Account =
        FakeRemote().account.copy(pupil = Pupil(id = id, firstName = firstName, surname = "Testowy"))

    private fun exists(name: String) = context.getDatabasePath(name).exists()

    private fun filesOf(name: String) = context.databaseList().filter { it.startsWith(name) }

    private suspend fun writeDatabase(name: String, account: Account) {
        val database = VulcanDatabase.create(context, name)
        VulcanRepository(database, FakeRemote(), clock).pairedWith(account, TENANT)
        database.close()
    }

    private fun row(id: String, position: Int, keyAlias: String = "key-$id", picturePath: String? = null) = StoredAccount(
        id = id,
        pupilId = position + 1,
        unitId = 12,
        tenantUrl = TENANT,
        loginId = null,
        pupilName = "Pupil $id",
        classDisplay = null,
        databaseName = "vulcan-$id.db",
        keyAlias = keyAlias,
        isParent = null,
        picturePath = picturePath,
        position = position,
    )

    private suspend fun store(vararg rows: StoredAccount) {
        rows.forEach {
            val account = pupil(it.pupilId, it.id)
            remote(it.keyAlias).account = account
            writeDatabase(it.databaseName, account)
            dao.upsert(it)
        }
        dao.setActive(rows.first().id)
    }

    private suspend fun startedWith(vararg rows: StoredAccount): AccountManager {
        store(*rows)
        return manager().also { it.start() }
    }

    /** A phone holding Ala in vulcan.db under the original key, as an upgraded install would. */
    private suspend fun managerWithVulcanDb(): Pair<AccountManager, StoredAccount> {
        writeDatabase(VULCAN_DB, pupil(1, "Ala"))
        val manager = manager()
        manager.start()
        return manager to dao.all().single()
    }

    private fun remoteGrade(id: Int) = RemoteGrade(
        id = id,
        content = "5",
        createdAt = LocalDate.of(2026, 10, 29),
        column = RemoteGradeColumn(id = 3, periodId = 41, name = "K1", weight = 1.0, subject = RemoteSubject(5, "Matematyka")),
    )

    @Test
    fun signOutLeavesOthers() = runBlocking {
        val manager = startedWith(row("a", 0), row("b", 1), row("c", 2))
        val otherRepository = manager.repository("c")

        manager.signOut("a")

        assertEquals(listOf("b", "c"), dao.all().map { it.id })
        assertTrue(filesOf("vulcan-a.db").isEmpty())
        assertTrue(exists("vulcan-b.db"))
        assertTrue(exists("vulcan-c.db"))
        assertSame(otherRepository, manager.repository("c"))
        assertEquals(3, otherRepository.account.first()?.pupilId)
        assertEquals(2, manager.repository("b").account.first()?.pupilId)
        assertEquals(0, remote("key-b").forgetCalls)
        assertEquals(0, remote("key-c").forgetCalls)
    }

    @Test
    fun signingOutAnotherAccountKeepsTheActiveOne() = runBlocking {
        val manager = startedWith(row("a", 0), row("b", 1))
        val repository = manager.activeRepository.value

        manager.signOut("b")

        assertEquals("a", manager.activeAccountId.value)
        assertEquals("a", dao.activeId())
        assertSame(repository, manager.activeRepository.value)
        assertEquals(1, repository.account.first()?.pupilId)
    }

    @Test
    fun activeMovesToNext() = runBlocking {
        val manager = startedWith(row("a", 0), row("b", 1), row("c", 2))
        manager.switchTo("b")

        manager.signOut("b")

        assertEquals("c", manager.activeAccountId.value)
        assertEquals("c", dao.activeId())
        assertSame(manager.repository("c"), manager.activeRepository.value)
        assertEquals(3, manager.activeRepository.value.account.first()?.pupilId)

        manager.signOut("c")

        assertEquals("a", manager.activeAccountId.value)
        assertEquals("a", dao.activeId())
        assertSame(manager.repository("a"), manager.activeRepository.value)
    }

    @Test
    fun lastAccountLeavesPairingState() = runBlocking {
        val manager = startedWith(row("a", 0))
        val repository = manager.activeRepository.value

        manager.signOut("a")

        assertTrue(dao.all().isEmpty())
        assertNull(dao.activeId())
        assertNull(manager.activeAccountId.value)
        assertNotSame(repository, manager.activeRepository.value)
        assertNull(manager.activeRepository.value.account.first())
        assertTrue(filesOf("vulcan-a.db").isEmpty())
    }

    @Test
    fun lastAccountInVulcanDbLeavesAFreshFallback() = runBlocking {
        val (manager, row) = managerWithVulcanDb()
        val repository = manager.activeRepository.value

        manager.signOut(row.id)

        assertTrue(dao.all().isEmpty())
        assertNull(dao.activeId())
        assertNull(manager.activeAccountId.value)
        assertNotSame(repository, manager.activeRepository.value)
        assertNull(manager.activeRepository.value.account.first())

        manager.closeAll()
        val restarted = manager()
        restarted.start()
        assertTrue(dao.all().isEmpty())
        assertNull(restarted.activeRepository.value.account.first())
    }

    /** A screen keyed on the id builds itself on the repository it finds, so that must not be the closing one. */
    @Test
    fun lastAccountInVulcanDbKeepsItsIdUntilTheNewRepositoryExists() = runBlocking {
        val (manager, row) = managerWithVulcanDb()
        val repository = manager.activeRepository.value
        val foundWithNullId = async(Dispatchers.Unconfined) {
            manager.activeAccountId.first { it == null }
            manager.activeRepository.value
        }

        manager.signOut(row.id)

        assertNotSame(repository, foundWithNullId.await())
        assertSame(manager.activeRepository.value, manager.activeAccount.repository)
        assertNull(manager.activeAccount.id)
    }

    @Test
    fun pairingAgainAfterTheLastSignOutUsesVulcanDb() = runBlocking {
        val (manager, row) = managerWithVulcanDb()
        manager.signOut(row.id)
        defaultRemote.account = pupil(7, "Jan")

        val result = manager.pair("3S1ABCD", "123456", "powiat")

        val paired = dao.all().single()
        assertEquals(PairingResult.Added(paired.id), result)
        assertEquals(VULCAN_DB, paired.databaseName)
        assertEquals(DEFAULT_ALIAS, paired.keyAlias)
        assertSame(manager.repository(paired.id), manager.activeRepository.value)
        assertEquals(7, manager.activeRepository.value.account.first()?.pupilId)
    }

    @Test
    fun signingOutVulcanDbLeavesOthersAndNoFile() = runBlocking {
        val (manager, first) = managerWithVulcanDb()
        defaultRemote.accountsAnswer = { listOf(pupil(1, "Ala"), pupil(2, "Ola")) }
        val second = manager.addFromExistingLogin(2)
        manager.switchTo(first.id)

        manager.signOut(first.id)

        assertEquals(listOf(second), dao.all().map { it.id })
        assertEquals(second, manager.activeAccountId.value)
        assertEquals(2, manager.activeRepository.value.account.first()?.pupilId)
        assertTrue(filesOf(VULCAN_DB).isEmpty())

        manager.closeAll()
        val restarted = manager()
        restarted.start()
        assertEquals(listOf(second), dao.all().map { it.id })
        assertEquals(2, restarted.activeRepository.value.account.first()?.pupilId)
        assertFalse(exists(VULCAN_DB))
    }

    @Test
    fun repositoryForASignedOutAccountThrows() = runBlocking {
        val manager = startedWith(row("a", 0), row("b", 1))

        manager.signOut("a")

        val error = runCatching { manager.repository("a") }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun anUnknownIdChangesNothing() = runBlocking {
        val manager = startedWith(row("a", 0))

        manager.signOut("nobody")

        assertEquals(listOf("a"), dao.all().map { it.id })
        assertEquals(0, remote("key-a").forgetCalls)

        manager.signOut("a")
        manager.signOut("a")

        assertEquals(1, remote("key-a").forgetCalls)
    }

    @Test
    fun pictureGoesWithItsAccountOnly() = runBlocking {
        val mine = File(pictures, "a.jpg").apply { writeText("a") }
        val theirs = File(pictures, "b.jpg").apply { writeText("b") }
        val manager = startedWith(row("a", 0, picturePath = mine.path), row("b", 1, picturePath = theirs.path))

        manager.signOut("a")

        assertFalse(mine.exists())
        assertTrue(theirs.exists())
    }

    @Test
    fun sharedKeyStaysWhileUsed() = runBlocking {
        val manager = startedWith(row("a", 0, keyAlias = "key-shared"), row("b", 1, keyAlias = "key-shared"))

        manager.signOut("a")

        assertEquals(0, remote("key-shared").forgetCalls)
        assertEquals(1, dao.countUsingAlias("key-shared"))
    }

    @Test
    fun keyGoesWithLastUser() = runBlocking {
        val manager = startedWith(
            row("a", 0, keyAlias = "key-shared"),
            row("b", 1, keyAlias = "key-shared"),
            row("c", 2),
        )

        manager.signOut("a")
        manager.signOut("b")

        assertEquals(1, remote("key-shared").forgetCalls)
        assertEquals(0, remote("key-c").forgetCalls)
    }

    @Test
    fun defaultKeyGoesWithItsLastUser() = runBlocking {
        val (manager, row) = managerWithVulcanDb()

        manager.signOut(row.id)

        assertEquals(1, defaultRemote.forgetCalls)
    }

    @Test
    fun defaultKeyStaysWhileAnotherRowUsesIt() = runBlocking {
        val (manager, first) = managerWithVulcanDb()
        defaultRemote.accountsAnswer = { listOf(pupil(1, "Ala"), pupil(2, "Ola")) }
        val second = manager.addFromExistingLogin(2)

        manager.signOut(first.id)

        assertEquals(0, defaultRemote.forgetCalls)
        manager.repository(second).sync()
        assertTrue(defaultRemote.gradesCalls > 0)

        manager.signOut(second)

        assertEquals(1, defaultRemote.forgetCalls)
        assertNull(manager.activeAccountId.value)
        assertNull(manager.activeRepository.value.account.first())
    }

    @Test
    fun aSessionWhoseKeyWentWithItsLastRowAddsNothing() = runBlocking {
        val manager = manager()
        manager.start()
        defaultRemote.accountsAnswer = { listOf(pupil(1, "Ala"), pupil(2, "Ola")) }
        val result = manager.pair("3S1ABCD", "123456", "powiat") as PairingResult.ChoosePupil
        val id = manager.addPupil(result.session, 1)
        manager.signOut(id)
        assertEquals(1, defaultRemote.forgetCalls)

        val error = runCatching { manager.addPupil(result.session, 2) }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue(dao.all().isEmpty())
        assertNull(manager.activeAccountId.value)
        assertTrue(context.databaseList().none { it.startsWith("vulcan-") })
        manager.cancelPairing(result.session)
        assertEquals(1, defaultRemote.forgetCalls)
    }

    @Test
    fun aSessionKeepsGoingWhileItsKeyIsUsed() = runBlocking {
        val manager = manager()
        manager.start()
        defaultRemote.accountsAnswer = { listOf(pupil(1, "Ala"), pupil(2, "Ola"), pupil(3, "Iga")) }
        val result = manager.pair("3S1ABCD", "123456", "powiat") as PairingResult.ChoosePupil
        val first = manager.addPupil(result.session, 1)
        val second = manager.addPupil(result.session, 2)

        manager.signOut(first)
        val third = manager.addPupil(result.session, 3)

        assertEquals(listOf(second, third), dao.all().map { it.id })
        assertEquals(0, defaultRemote.forgetCalls)
    }

    @Test
    fun addingFromALoginSignedOutMeanwhileAddsNothing() = runBlocking {
        val (manager, row) = managerWithVulcanDb()
        val fetching = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        defaultRemote.accountsAnswer = {
            fetching.complete(Unit)
            release.await()
            listOf(pupil(1, "Ala"), pupil(2, "Ola"))
        }

        val adding = async(Dispatchers.Default) { runCatching { manager.addFromExistingLogin(2) } }
        withTimeout(TIMEOUT_MILLIS) { fetching.await() }
        manager.signOut(row.id)
        release.complete(Unit)
        val error = withTimeout(TIMEOUT_MILLIS) { adding.await() }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertTrue(dao.all().isEmpty())
        assertTrue(context.databaseList().none { it.startsWith("vulcan-") })
    }

    @Test
    fun interruptedSignOutRecovers() = runBlocking {
        store(row("a", 0), row("b", 1))
        context.deleteDatabase("vulcan-a.db")

        val manager = manager()
        manager.start()

        assertEquals(listOf("b"), dao.all().map { it.id })
        assertEquals("b", manager.activeAccountId.value)
        assertEquals("b", dao.activeId())
        assertEquals(2, manager.activeRepository.value.account.first()?.pupilId)
        assertFalse(exists("vulcan-a.db"))
    }

    @Test
    fun interruptedSignOutOfVulcanDbLeavesPairingState() = runBlocking {
        val (manager, _) = managerWithVulcanDb()
        manager.closeAll()
        context.deleteDatabase(VULCAN_DB)

        val restarted = manager()
        restarted.start()

        assertTrue(dao.all().isEmpty())
        assertNull(dao.activeId())
        assertNull(restarted.activeAccountId.value)
        assertNull(restarted.activeRepository.value.account.first())
    }

    @Test
    fun aDeleteCutShortLeavesNoSideFile() = runBlocking {
        store(row("kept", 0))
        dao.upsert(row("gone", 1).copy(databaseName = VULCAN_DB))
        val stale = File(context.getDatabasePath(VULCAN_DB).path + "-wal").apply { writeText("") }

        manager().start()

        assertEquals(listOf("kept"), dao.all().map { it.id })
        assertFalse(stale.exists())
    }

    @Test
    fun aCrashAfterMovingTheActiveAccountKeepsBothAccounts() = runBlocking {
        store(row("a", 0), row("b", 1))
        dao.setActive("b")

        val manager = manager()
        manager.start()

        assertEquals(listOf("a", "b"), dao.all().map { it.id })
        assertEquals("b", manager.activeAccountId.value)
        assertEquals(1, manager.repository("a").account.first()?.pupilId)
    }

    @Test
    fun signOutWaitsForRunningSync() = runBlocking {
        val fetching = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val manager = startedWith(row("a", 0), row("b", 1))
        val syncedRemote = remote("key-a")
        syncedRemote.gradesAnswer = {
            fetching.complete(Unit)
            release.await()
            listOf(remoteGrade(1))
        }
        val repository = manager.repository("a")

        val sync = async(Dispatchers.Default) { repository.sync() }
        withTimeout(TIMEOUT_MILLIS) { fetching.await() }
        val signingOut = async(Dispatchers.Default) { manager.signOut("a") }
        withTimeout(TIMEOUT_MILLIS) { manager.activeAccountId.first { it == "b" } }

        assertFalse(signingOut.isCompleted)
        assertTrue(exists("vulcan-a.db"))
        assertEquals(0, syncedRemote.forgetCalls)

        release.complete(Unit)
        withTimeout(TIMEOUT_MILLIS) {
            sync.await()
            signingOut.await()
        }

        assertTrue(filesOf("vulcan-a.db").isEmpty())
        assertEquals(1, syncedRemote.forgetCalls)
        val fetches = syncedRemote.gradesCalls
        repository.sync()
        repository.markGradesRead(listOf(1))
        assertEquals(fetches, syncedRemote.gradesCalls)
        assertTrue(filesOf("vulcan-a.db").isEmpty())
        assertEquals(listOf("b"), dao.all().map { it.id })
    }

    @Test
    fun leaveSampleEmptiesTheFallbackAndKeepsTheKey() = runBlocking {
        val manager = manager()
        manager.start()
        val repository = manager.activeRepository.value
        repository.loadSampleData()
        assertTrue(repository.account.first()!!.isSample)

        manager.leaveSample()

        assertSame(repository, manager.activeRepository.value)
        assertNull(repository.account.first())
        assertTrue(repository.allGrades.first().isEmpty())
        assertEquals(0, defaultRemote.forgetCalls)
        assertNull(manager.activeAccountId.value)
    }

    @Test
    fun leaveSampleNeverTouchesARealAccount() = runBlocking {
        val (manager, row) = managerWithVulcanDb()

        manager.leaveSample()

        assertEquals(listOf(row), dao.all())
        assertEquals(row.id, manager.activeAccountId.value)
        assertEquals(1, manager.activeRepository.value.account.first()?.pupilId)
        assertEquals(0, defaultRemote.forgetCalls)
    }

    @Test
    fun leaveSampleKeepsARealPairingThatHasNoRow() = runBlocking {
        val manager = manager()
        manager.start()
        manager.activeRepository.value.pairedWith(pupil(1, "Ala"), TENANT)

        manager.leaveSample()

        assertEquals(1, manager.activeRepository.value.account.first()?.pupilId)
        assertEquals(0, defaultRemote.forgetCalls)
    }

    @Test
    fun leaveSampleWithAccountsDoesNotCreateVulcanDb() = runBlocking {
        val manager = startedWith(row("a", 0))

        manager.leaveSample()

        assertFalse(exists(VULCAN_DB))
        assertEquals(1, manager.activeRepository.value.account.first()?.pupilId)
    }

    @Test
    fun loadSampleFillsAnEmptyFallback() = runBlocking {
        val manager = manager()
        manager.start()

        manager.loadSample()

        assertTrue(manager.activeRepository.value.account.first()!!.isSample)
    }

    @Test
    fun loadSampleNeverReplacesARegisteredAccount() = runBlocking {
        val (manager, row) = managerWithVulcanDb()

        manager.loadSample()

        assertEquals(listOf(row), dao.all())
        assertEquals(false, manager.activeRepository.value.account.first()?.isSample)
        assertEquals(1, manager.activeRepository.value.account.first()?.pupilId)
    }

    @Test
    fun loadSampleKeepsARealPairingThatHasNoRow() = runBlocking {
        val manager = manager()
        manager.start()
        manager.activeRepository.value.pairedWith(pupil(1, "Ala"), TENANT)

        manager.loadSample()

        assertEquals(1, manager.activeRepository.value.account.first()?.pupilId)
    }

    private companion object {
        const val VULCAN_DB = "vulcan.db"
        const val DEFAULT_ALIAS = AndroidKeyStoreDeviceKey.DEFAULT_ALIAS
        const val TENANT = "https://rest.example/powiat"
        const val TIMEOUT_MILLIS = 10_000L
    }
}

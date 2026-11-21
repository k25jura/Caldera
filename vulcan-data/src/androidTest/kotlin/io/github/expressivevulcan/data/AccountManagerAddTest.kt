package io.github.expressivevulcan.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.registry.AccountsDatabase
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.Login
import io.github.expressivevulcan.hebe.Pupil
import io.github.expressivevulcan.keystore.AndroidKeyStoreDeviceKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class AccountManagerAddTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = Clock.fixed(Instant.parse("2026-10-29T06:30:00Z"), ZoneId.of("Europe/Warsaw"))
    private val registryName = "accounts-manager-add-test.db"
    private val remotes = mutableMapOf<String, FakeRemote>()
    private val managers = mutableListOf<AccountManager>()

    // A new alias is random, so what the server will say has to be set before the remote exists.
    private var scriptNewRemote: FakeRemote.() -> Unit = {}

    private lateinit var registry: AccountsDatabase
    private val dao get() = registry.registryDao()

    private val defaultRemote get() = remote(DEFAULT_ALIAS)
    private val newRemote get() = remotes.entries.single { it.key != DEFAULT_ALIAS }.value

    @Before
    fun setUp() {
        // These tests delete vulcan.db, so they must never run inside the real app.
        check(context.packageName != "io.github.expressivevulcan") { "Refusing to run against the real package" }
        deleteFiles()
        registry = AccountsDatabase.create(context, registryName)
    }

    @After
    fun tearDown() {
        managers.forEach { it.closeAll() }
        registry.close()
        deleteFiles()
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

    private fun remote(alias: String) = remotes.getOrPut(alias) { FakeRemote().apply(scriptNewRemote) }

    private fun pupil(id: Int, firstName: String): Account =
        FakeRemote().account.copy(pupil = Pupil(id = id, firstName = firstName, surname = "Testowy"))

    private fun exists(name: String) = context.getDatabasePath(name).exists()

    private fun databaseFiles() = context.databaseList().filter { it.startsWith("vulcan") }.toSet()

    private fun accountFiles() = databaseFiles().filter { it.startsWith("vulcan-") && it.endsWith(".db") }

    /** A phone already holding Ala in vulcan.db, as an upgraded install would. */
    private suspend fun managerWithOneAccount(): Pair<AccountManager, StoredAccount> {
        val database = VulcanDatabase.create(context, VULCAN_DB)
        VulcanRepository(database, FakeRemote(), clock).pairedWith(pupil(1, "Ala"), TENANT)
        database.close()
        val manager = manager()
        manager.start()
        return manager to dao.all().single()
    }

    private suspend fun assertNothingChanged(
        manager: AccountManager,
        rows: List<StoredAccount>,
        files: Set<String>,
        repository: VulcanRepository,
    ) {
        assertEquals(rows, dao.all())
        assertEquals(files, databaseFiles())
        assertEquals(rows.first().id, dao.activeId())
        assertEquals(rows.first().id, manager.activeAccountId.value)
        assertSame(repository, manager.activeRepository.value)
    }

    @Test
    fun firstAccountUsesVulcanDb() = runBlocking {
        scriptNewRemote = {
            account = pupil(7, "Jan").copy(login = Login(id = 55, loginRole = "Uczen"))
        }
        val manager = manager()
        manager.start()
        val repository = manager.activeRepository.value

        val result = manager.pair("3S1ABCD", "123456", "powiat")

        val row = dao.all().single()
        assertEquals(PairingResult.Added(row.id), result)
        assertEquals(VULCAN_DB, row.databaseName)
        assertEquals(DEFAULT_ALIAS, row.keyAlias)
        assertEquals(7, row.pupilId)
        assertEquals(12, row.unitId)
        assertEquals(TENANT, row.tenantUrl)
        assertEquals(55, row.loginId)
        assertEquals("Jan Testowy", row.pupilName)
        assertEquals("3A", row.classDisplay)
        assertEquals(false, row.isParent)
        assertNull(row.picturePath)
        assertEquals(0, row.position)
        assertEquals(row.id, dao.activeId())
        assertEquals(row.id, manager.activeAccountId.value)
        assertSame(repository, manager.activeRepository.value)
        assertSame(repository, manager.repository(row.id))
        assertEquals(7, repository.account.first()?.pupilId)
        assertEquals(2, repository.periods.first().size)
        assertTrue(accountFiles().isEmpty())
        assertEquals(setOf(DEFAULT_ALIAS), remotes.keys)
    }

    @Test
    fun secondAccountKeepsTheFirst() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val firstRepository = manager.activeRepository.value
        scriptNewRemote = { account = pupil(2, "Ola") }

        val result = manager.pair("3S1ABCD", "123456", "powiat")

        val second = dao.all().last()
        assertEquals(PairingResult.Added(second.id), result)
        assertEquals(listOf(first, second), dao.all())
        assertTrue(second.databaseName, Regex("""vulcan-[0-9a-f-]{36}\.db""").matches(second.databaseName))
        assertTrue(second.keyAlias, Regex("""vulcan-device-key-[0-9a-f-]{36}""").matches(second.keyAlias))
        assertEquals(1, second.position)
        assertTrue(exists(second.databaseName))
        assertEquals(second.id, dao.activeId())
        assertEquals(second.id, manager.activeAccountId.value)
        assertEquals(2, manager.activeRepository.value.account.first()?.pupilId)
        assertNotSame(firstRepository, manager.activeRepository.value)
        assertSame(manager.activeRepository.value, manager.repository(second.id))

        assertSame(firstRepository, manager.repository(first.id))
        assertEquals(1, firstRepository.account.first()?.pupilId)
        assertEquals(0, defaultRemote.forgetCalls)
        assertEquals(0, newRemote.forgetCalls)

        manager.activeRepository.value.sync()
        assertTrue(newRemote.gradesCalls > 0)
        assertEquals(0, defaultRemote.gradesCalls)

        manager.closeAll()
        val restarted = manager()
        restarted.start()
        assertEquals(listOf(first, second), dao.all())
        assertEquals(second.id, restarted.activeAccountId.value)
        assertEquals(2, restarted.activeRepository.value.account.first()?.pupilId)
    }

    @Test
    fun severalPupilsAskFirst() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val files = databaseFiles()
        scriptNewRemote = { accountsAnswer = { listOf(pupil(2, "Ola"), pupil(3, "Iga")) } }

        val result = manager.pair("3S1ABCD", "123456", "powiat") as PairingResult.ChoosePupil

        assertEquals(
            listOf(PupilChoice(2, "Ola Testowy", "3A"), PupilChoice(3, "Iga Testowy", "3A")),
            result.choices,
        )
        assertEquals(listOf(first), dao.all())
        assertEquals(files, databaseFiles())
        assertEquals(first.id, manager.activeAccountId.value)

        val id = manager.addPupil(result.session, 3)

        val added = dao.byId(id)!!
        assertEquals(3, added.pupilId)
        assertEquals(id, manager.activeAccountId.value)
        assertEquals(3, manager.activeRepository.value.account.first()?.pupilId)
        assertEquals(0, newRemote.forgetCalls)
    }

    @Test
    fun cancellingAPairingDeletesTheKeyAndEndsTheSession() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val repository = manager.activeRepository.value
        val files = databaseFiles()
        scriptNewRemote = { accountsAnswer = { listOf(pupil(2, "Ola"), pupil(3, "Iga")) } }
        val result = manager.pair("3S1ABCD", "123456", "powiat") as PairingResult.ChoosePupil

        manager.cancelPairing(result.session)

        assertEquals(1, newRemote.forgetCalls)
        assertEquals(0, defaultRemote.forgetCalls)
        assertNothingChanged(manager, listOf(first), files, repository)
        val error = runCatching { manager.addPupil(result.session, 2) }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
        assertNothingChanged(manager, listOf(first), files, repository)
    }

    @Test
    fun cancellingAfterAddingKeepsTheKey() = runBlocking {
        val (manager, _) = managerWithOneAccount()
        scriptNewRemote = { accountsAnswer = { listOf(pupil(2, "Ola"), pupil(3, "Iga")) } }
        val result = manager.pair("3S1ABCD", "123456", "powiat") as PairingResult.ChoosePupil
        manager.addPupil(result.session, 2)

        manager.cancelPairing(result.session)

        assertEquals(0, newRemote.forgetCalls)
    }

    @Test
    fun addingTheSamePupilTwiceAddsOneRow() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        scriptNewRemote = { accountsAnswer = { listOf(pupil(2, "Ola"), pupil(3, "Iga")) } }
        val result = manager.pair("3S1ABCD", "123456", "powiat") as PairingResult.ChoosePupil

        val id = manager.addPupil(result.session, 2)
        val again = manager.addPupil(result.session, 2)

        assertEquals(id, again)
        assertEquals(listOf(first.id, id), dao.all().map { it.id })
        assertEquals(0, newRemote.forgetCalls)
    }

    @Test
    fun alreadyOnPhoneListsOnlyOthers() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        scriptNewRemote = { accountsAnswer = { listOf(pupil(1, "Ala"), pupil(2, "Ola"), pupil(3, "Iga")) } }

        val result = manager.pair("3S1ABCD", "123456", "powiat") as PairingResult.ChoosePupil

        assertEquals(listOf(2, 3), result.choices.map { it.pupilId })
        assertEquals(listOf(first), dao.all())
        assertEquals(0, newRemote.forgetCalls)
    }

    @Test
    fun parentAndStudentCanPairForTheSamePupil() = runBlocking {
        val manager = manager()
        manager.start()
        defaultRemote.account = pupil(1, "Ala").copy(login = Login(55, "Uczen"))
        val student = manager.pair("3S1FIRST", "123456", "powiat") as PairingResult.Added
        scriptNewRemote = { account = pupil(1, "Ala").copy(login = Login(56, "Opiekun")) }
        val parent = manager.pair("3S1SECOND", "654321", "powiat") as PairingResult.Added

        assertEquals(listOf(false, true), dao.all().map { it.isParent })
        assertEquals(2, dao.all().map { it.keyAlias }.distinct().size)
        assertEquals(56, manager.repository(parent.accountId).account.first()?.loginId)
        manager.switchTo(student.accountId)
        assertEquals(55, manager.activeRepository.value.account.first()?.loginId)
        assertEquals(PairingResult.AlreadyAdded, manager.pair("3S1THIRD", "654321", "powiat"))
    }

    @Test
    fun differentRolesWithoutLoginIdsSurviveAnUpgrade() = runBlocking {
        val manager = manager()
        manager.start()
        defaultRemote.account = pupil(1, "Ala").copy(login = Login(loginRole = "Opiekun"))
        val parent = manager.pair("3S1FIRST", "123456", "powiat") as PairingResult.Added
        // Version 1.0 stored the role in the account database before it reached the registry.
        dao.updateDetails(parent.accountId, null, "Ala Testowy", "3A", null)
        manager.start()
        scriptNewRemote = { account = pupil(1, "Ala").copy(login = Login(loginRole = "Uczen")) }

        assertTrue(manager.pair("3S1SECOND", "654321", "powiat") is PairingResult.Added)
        assertEquals(listOf(true, false), dao.all().map { it.isParent })
    }

    @Test
    fun onlyDuplicatePupilsGivesAlreadyAdded() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val repository = manager.activeRepository.value
        val files = databaseFiles()
        scriptNewRemote = { account = pupil(1, "Ala") }

        val result = manager.pair("3S1ABCD", "123456", "powiat")

        assertEquals(PairingResult.AlreadyAdded, result)
        assertEquals(1, newRemote.forgetCalls)
        assertEquals(0, defaultRemote.forgetCalls)
        assertNothingChanged(manager, listOf(first), files, repository)
    }

    @Test
    fun theSamePupilIdInAnotherSchoolIsAnotherAccount() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val other = pupil(1, "Ala").let { it.copy(unit = it.unit.copy(id = 13)) }
        scriptNewRemote = { account = other }

        val result = manager.pair("3S1ABCD", "123456", "powiat")

        assertTrue(result is PairingResult.Added)
        assertEquals(2, dao.all().size)
        assertEquals(first, dao.all().first())
    }

    @Test
    fun failedRegisterLeavesNothing() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val repository = manager.activeRepository.value
        val files = databaseFiles()
        scriptNewRemote = { registerAnswer = { throw IOException("offline") } }

        val error = runCatching { manager.pair("3S1ABCD", "123456", "powiat") }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals(1, newRemote.forgetCalls)
        assertEquals(0, defaultRemote.forgetCalls)
        assertNothingChanged(manager, listOf(first), files, repository)
    }

    @Test
    fun failedFetchLeavesNothing() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val repository = manager.activeRepository.value
        val files = databaseFiles()
        scriptNewRemote = { accountsAnswer = { throw IOException("offline") } }

        val error = runCatching { manager.pair("3S1ABCD", "123456", "powiat") }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals(1, newRemote.forgetCalls)
        assertNothingChanged(manager, listOf(first), files, repository)
    }

    @Test
    fun failedFirstPairingKeepsTheDefaultKeyAndWritesNothing() = runBlocking {
        scriptNewRemote = { registerAnswer = { throw IOException("offline") } }
        val manager = manager()
        manager.start()
        val files = databaseFiles()

        val error = runCatching { manager.pair("3S1ABCD", "123456", "powiat") }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals(0, defaultRemote.forgetCalls)
        assertTrue(dao.all().isEmpty())
        assertNull(dao.activeId())
        assertNull(manager.activeAccountId.value)
        assertEquals(files, databaseFiles())
    }

    @Test
    fun noAccountsLeavesNothing() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val repository = manager.activeRepository.value
        val files = databaseFiles()
        scriptNewRemote = { accountsAnswer = { emptyList() } }

        val error = runCatching { manager.pair("3S1ABCD", "123456", "powiat") }.exceptionOrNull()

        assertTrue(error is NoAccountsException)
        assertEquals(1, newRemote.forgetCalls)
        assertEquals(0, defaultRemote.forgetCalls)
        assertNothingChanged(manager, listOf(first), files, repository)
    }

    @Test
    fun otherPupilsListsThoseNotOnThePhone() = runBlocking {
        val (manager, _) = managerWithOneAccount()
        defaultRemote.accountsAnswer = { listOf(pupil(1, "Ala"), pupil(2, "Ola")) }

        assertEquals(listOf(PupilChoice(2, "Ola Testowy", "3A")), manager.otherPupils())
    }

    @Test
    fun otherPupilsIsEmptyWhenTheServerCannotBeReached() = runBlocking {
        val (manager, _) = managerWithOneAccount()
        defaultRemote.accountsAnswer = { throw IOException("offline") }

        assertTrue(manager.otherPupils().isEmpty())
    }

    @Test
    fun otherPupilsIsEmptyWithNoAccount() = runBlocking {
        val manager = manager()
        manager.start()

        assertTrue(manager.otherPupils().isEmpty())
        assertEquals(0, defaultRemote.accountsCalls)
    }

    @Test
    fun addFromExistingLoginSharesAlias() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        defaultRemote.accountsAnswer = { listOf(pupil(1, "Ala"), pupil(2, "Ola")) }

        val id = manager.addFromExistingLogin(2)

        val added = dao.byId(id)!!
        assertEquals(first.keyAlias, added.keyAlias)
        assertEquals(first.tenantUrl, added.tenantUrl)
        assertNotEquals(first.databaseName, added.databaseName)
        assertTrue(exists(added.databaseName))
        assertEquals(2, added.pupilId)
        assertEquals(1, added.position)
        assertEquals(id, manager.activeAccountId.value)
        assertEquals(2, manager.activeRepository.value.account.first()?.pupilId)
        assertEquals(1, manager.repository(first.id).account.first()?.pupilId)
        assertEquals(0, defaultRemote.registerCalls)
        assertEquals(0, defaultRemote.forgetCalls)
        assertEquals(setOf(DEFAULT_ALIAS), remotes.keys)
        assertTrue(manager.otherPupils().isEmpty())
    }

    @Test
    fun addFromExistingLoginThatFailsKeepsTheSharedKey() = runBlocking {
        val (manager, first) = managerWithOneAccount()
        val repository = manager.activeRepository.value
        val files = databaseFiles()
        defaultRemote.accountsAnswer = { throw IOException("offline") }

        val error = runCatching { manager.addFromExistingLogin(2) }.exceptionOrNull()

        assertTrue(error is IOException)
        assertEquals(0, defaultRemote.forgetCalls)
        assertNothingChanged(manager, listOf(first), files, repository)
    }

    @Test
    fun aSecondPupilFromTheFirstPairingNeverOverwritesVulcanDb() = runBlocking {
        scriptNewRemote = { accountsAnswer = { listOf(pupil(1, "Ala"), pupil(2, "Ola")) } }
        val manager = manager()
        manager.start()
        val result = manager.pair("3S1ABCD", "123456", "powiat") as PairingResult.ChoosePupil

        val firstId = manager.addPupil(result.session, 1)
        val secondId = manager.addPupil(result.session, 2)

        val first = dao.byId(firstId)!!
        val second = dao.byId(secondId)!!
        assertEquals(VULCAN_DB, first.databaseName)
        assertNotEquals(VULCAN_DB, second.databaseName)
        assertEquals(DEFAULT_ALIAS, second.keyAlias)
        assertEquals(1, manager.repository(firstId).account.first()?.pupilId)
        assertEquals(2, manager.repository(secondId).account.first()?.pupilId)
        assertFalse(defaultRemote.forgetCalls > 0)
    }

    @Test
    fun pairingFromSampleReplacesIt() = runBlocking {
        scriptNewRemote = { account = pupil(7, "Jan") }
        val manager = manager()
        manager.start()
        val repository = manager.activeRepository.value
        repository.loadSampleData()
        assertTrue(repository.account.first()!!.isSample)
        assertTrue(repository.allGrades.first().isNotEmpty())

        val result = manager.pair("3S1ABCD", "123456", "powiat")

        val row = dao.all().single()
        assertEquals(PairingResult.Added(row.id), result)
        assertEquals(VULCAN_DB, row.databaseName)
        assertEquals(DEFAULT_ALIAS, row.keyAlias)
        assertSame(repository, manager.activeRepository.value)
        assertEquals(row.id, manager.activeAccountId.value)
        val stored = repository.account.first()!!
        assertFalse(stored.isSample)
        assertEquals(7, stored.pupilId)
        assertTrue(repository.allGrades.first().isEmpty())
    }

    private companion object {
        const val VULCAN_DB = "vulcan.db"
        const val DEFAULT_ALIAS = AndroidKeyStoreDeviceKey.DEFAULT_ALIAS
        const val TENANT = "https://rest.example/powiat"
    }
}

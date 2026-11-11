package io.github.expressivevulcan.data

import android.content.Context
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.registry.AccountsDatabase
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.hebe.Account
import io.github.expressivevulcan.hebe.Login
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class AccountManagerTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), VulcanDatabase::class.java)

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = Clock.fixed(Instant.parse("2026-10-29T06:30:00Z"), ZoneId.of("Europe/Warsaw"))
    private val today = LocalDate.of(2026, 10, 29)
    private val registryName = "accounts-manager-test.db"
    private val remotes = mutableMapOf<String, FakeRemote>()
    private val managers = mutableListOf<AccountManager>()

    private lateinit var registry: AccountsDatabase
    private val dao get() = registry.registryDao()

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

    private fun remote(alias: String) = remotes.getOrPut(alias) { FakeRemote() }

    private fun pupil(id: Int, firstName: String): Account =
        FakeRemote().account.copy(pupil = Pupil(id = id, firstName = firstName, surname = "Testowy"))

    private fun exists(name: String) = context.getDatabasePath(name).exists()

    private fun storedGrade(id: Int) = GradeEntity(
        id = id,
        periodId = 41,
        subjectId = 5,
        subjectName = "Matematyka",
        content = "5",
        value = 5.0,
        weight = 1.0,
        columnName = "K1",
        categoryName = null,
        comment = null,
        teacherName = null,
        createdAt = today,
    )

    private fun remoteGrade(id: Int) = RemoteGrade(
        id = id,
        content = "5",
        createdAt = today,
        column = RemoteGradeColumn(id = 3, periodId = 41, name = "K1", weight = 1.0, subject = RemoteSubject(5, "Matematyka")),
    )

    private suspend fun writeDatabase(name: String, account: Account, grades: List<GradeEntity> = emptyList()) {
        val database = VulcanDatabase.create(context, name)
        VulcanRepository(database, FakeRemote(), clock).pairedWith(account, TENANT)
        database.gradeDao().upsert(grades)
        database.close()
    }

    private fun row(id: String, position: Int, databaseName: String = "vulcan-$id.db") = StoredAccount(
        id = id,
        pupilId = position,
        unitId = 12,
        tenantUrl = TENANT,
        loginId = null,
        pupilName = "Pupil $id",
        classDisplay = null,
        databaseName = databaseName,
        keyAlias = "key-$id",
        isParent = null,
        picturePath = null,
        position = position,
    )

    private suspend fun twoAccounts() {
        val first = pupil(1, "Ala")
        val second = pupil(2, "Ola")
        remote("key-a").account = first
        remote("key-b").account = second
        writeDatabase("vulcan-a.db", first)
        writeDatabase("vulcan-b.db", second)
        dao.upsert(row("a", 0))
        dao.upsert(row("b", 1))
        dao.setActive("a")
    }

    @Test
    fun seedsOnceFromVulcanDb() = runBlocking {
        writeDatabase(VULCAN_DB, pupil(7, "Jan"))

        val manager = manager()
        manager.start()

        val seeded = dao.all().single()
        assertEquals(VULCAN_DB, seeded.databaseName)
        assertEquals(AndroidKeyStoreDeviceKey.DEFAULT_ALIAS, seeded.keyAlias)
        assertNull(seeded.isParent)
        assertNull(seeded.picturePath)
        assertEquals(7, seeded.pupilId)
        assertEquals("Jan Testowy", seeded.pupilName)
        assertEquals(TENANT, seeded.tenantUrl)
        assertEquals(seeded.id, dao.activeId())
        assertEquals(seeded.id, manager.activeAccountId.value)
        assertEquals(seeded, manager.accounts.first().single())
        // One Room instance per file, or the screens would miss each other's writes.
        assertSame(manager.activeRepository.value, manager.repository(seeded.id))

        manager.start()
        assertEquals(listOf(seeded), dao.all())
        assertSame(manager.activeRepository.value, manager.repository(seeded.id))

        manager.closeAll()
        val restarted = manager()
        restarted.start()
        assertEquals(listOf(seeded), dao.all())
        assertEquals(seeded.id, restarted.activeAccountId.value)
    }

    @Test
    fun setPictureStoresAndClearsThePath() = runBlocking {
        twoAccounts()
        val manager = manager()
        manager.start()

        assertTrue(manager.setPicture("a", "avatars/a.jpg"))
        assertEquals("avatars/a.jpg", dao.byId("a")!!.picturePath)
        assertNull(dao.byId("b")!!.picturePath)

        assertTrue(manager.setPicture("a", null))
        assertNull(dao.byId("a")!!.picturePath)
        assertFalse(manager.setPicture("gone", "avatars/gone.jpg"))
    }

    @Test
    fun syncFillsRegistryDetails() = runBlocking {
        twoAccounts()
        dao.updatePicture("a", "pictures/a.jpg")
        remote("key-a").account = pupil(1, "Ala").copy(login = Login(id = 55, loginRole = "Uczen"))
        val manager = manager()
        manager.start()

        manager.repository("a").sync()

        val filled = dao.byId("a")!!
        assertEquals(false, filled.isParent)
        assertEquals(55, filled.loginId)
        assertEquals("Ala Testowy", filled.pupilName)
        assertEquals("pictures/a.jpg", filled.picturePath)
        assertNull(dao.byId("b")!!.isParent)
    }

    @Test
    fun syncWithoutALoginKeepsTheKnownRole() = runBlocking {
        twoAccounts()
        remote("key-a").account = pupil(1, "Ala").copy(login = Login(id = 55, loginRole = "Opiekun"))
        val manager = manager()
        manager.start()
        manager.repository("a").sync()

        remote("key-a").account = pupil(1, "Ala")
        manager.repository("a").sync()

        val kept = dao.byId("a")!!
        assertEquals(true, kept.isParent)
        assertEquals(55, kept.loginId)
    }

    @Test
    fun syncSucceedsWhenTheRegistryIsClosed() = runBlocking {
        twoAccounts()
        remote("key-a").account = pupil(1, "Ala").copy(login = Login(id = 55, loginRole = "Uczen"))
        val manager = manager()
        manager.start()
        registry.close()

        manager.repository("a").sync()

        val status = VulcanDatabase.create(context, "vulcan-a.db").let { it.syncStatusDao().get(SyncDomain.Grades).also { _ -> it.close() } }
        assertTrue(status?.lastSuccessAt != null)
    }

    @Test
    fun seedsFromAnOlderSchema() = runBlocking {
        helper.createDatabase(VULCAN_DB, 3).apply {
            execSQL(
                """INSERT INTO account (pupilId, pupilName, schoolName, classDisplay, unitId, unitSymbol, restUrl, tenantUrl, isSample)
                   VALUES (777, 'Jan Kowalski', 'SP 1', '3A', 12, '000123', 'https://rest.example', '$TENANT', 0)""",
            )
            close()
        }

        val manager = manager()
        manager.start()

        val seeded = dao.all().single()
        assertEquals(777, seeded.pupilId)
        assertEquals("3A", seeded.classDisplay)
        assertNull(seeded.loginId)
        assertEquals("Jan Kowalski", manager.activeRepository.value.account.first()?.pupilName)
    }

    @Test
    fun sampleAccountIsNotSeeded() = runBlocking {
        val database = VulcanDatabase.create(context, VULCAN_DB)
        VulcanRepository(database, FakeRemote(), clock).loadSampleData()
        database.close()

        val manager = manager()
        manager.start()

        assertTrue(dao.all().isEmpty())
        assertNull(dao.activeId())
        assertNull(manager.activeAccountId.value)
        assertTrue(manager.activeRepository.value.account.first()!!.isSample)
    }

    @Test
    fun noAccountUsesVulcanDbWithTheDefaultKey() = runBlocking {
        val manager = manager()
        manager.start()

        assertTrue(dao.all().isEmpty())
        assertNull(manager.activeAccountId.value)
        assertNull(manager.activeRepository.value.account.first())
        assertEquals(setOf(AndroidKeyStoreDeviceKey.DEFAULT_ALIAS), remotes.keys)
        assertTrue(exists(VULCAN_DB))
    }

    @Test
    fun seedingLeavesVulcanDbRowsUnchanged() = runBlocking {
        val grades = listOf(storedGrade(1), storedGrade(2))
        writeDatabase(VULCAN_DB, pupil(7, "Jan"), grades)
        val database = VulcanDatabase.create(context, VULCAN_DB)
        val accountBefore = database.accountDao().account()
        val periodsBefore = database.accountDao().periods()
        val gradesBefore = database.gradeDao().observeAll().first()
        database.close()
        assertEquals(2, gradesBefore.size)

        val manager = manager()
        manager.start()
        manager.closeAll()

        val after = VulcanDatabase.create(context, VULCAN_DB)
        assertEquals(accountBefore, after.accountDao().account())
        assertEquals(periodsBefore, after.accountDao().periods())
        assertEquals(gradesBefore, after.gradeDao().observeAll().first())
        after.close()
    }

    @Test
    fun switchChangesActiveRepository() = runBlocking {
        twoAccounts()
        val manager = manager()
        manager.start()

        assertEquals(1, manager.activeRepository.value.account.first()?.pupilId)
        assertEquals("a", manager.activeAccountId.value)

        manager.switchTo("b")

        assertEquals(2, manager.activeRepository.value.account.first()?.pupilId)
        assertEquals("b", manager.activeAccountId.value)
        assertEquals("b", dao.activeId())
        assertSame(manager.activeRepository.value, manager.repository("b"))

        manager.switchTo("a")

        assertEquals(1, manager.activeRepository.value.account.first()?.pupilId)
    }

    @Test
    fun aSyncKeepsToItsOwnAccount() = runBlocking {
        twoAccounts()
        val fetching = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        remote("key-a").gradesAnswer = {
            fetching.complete(Unit)
            release.await()
            listOf(remoteGrade(1))
        }
        val manager = manager()
        manager.start()

        val sync = async(Dispatchers.Default) { manager.activeRepository.value.sync() }
        withTimeout(TIMEOUT_MILLIS) { fetching.await() }
        manager.switchTo("b")
        release.complete(Unit)
        withTimeout(TIMEOUT_MILLIS) { sync.await() }

        assertEquals(listOf(1), manager.repository("a").allGrades.first().map { it.id })
        assertTrue(manager.repository("b").allGrades.first().isEmpty())
        assertSame(manager.repository("b"), manager.activeRepository.value)
    }

    @Test
    fun missingDatabaseFileIsDropped() = runBlocking {
        writeDatabase("vulcan-kept.db", pupil(2, "Ola"))
        dao.upsert(row("gone", 0))
        dao.upsert(row("kept", 1))
        dao.setActive("gone")

        val manager = manager()
        manager.start()

        assertEquals(listOf("kept"), dao.all().map { it.id })
        assertEquals("kept", dao.activeId())
        assertEquals("kept", manager.activeAccountId.value)
        assertEquals(2, manager.activeRepository.value.account.first()?.pupilId)
        assertFalse(exists("vulcan-gone.db"))
        // With accounts listed nothing needs the fallback, so it must not create the file.
        assertFalse(exists(VULCAN_DB))
    }

    @Test
    fun droppingTheOnlyRowStillSeedsVulcanDb() = runBlocking {
        writeDatabase(VULCAN_DB, pupil(7, "Jan"))
        dao.upsert(row("gone", 0))
        dao.setActive("gone")

        val manager = manager()
        manager.start()

        val seeded = dao.all().single()
        assertEquals(VULCAN_DB, seeded.databaseName)
        assertEquals(seeded.id, manager.activeAccountId.value)
    }

    @Test
    fun aVulcanDbRowWithNoFileIsDroppedWithoutCreatingTheFile() = runBlocking {
        writeDatabase("vulcan-kept.db", pupil(2, "Ola"))
        dao.upsert(row("gone", 0, databaseName = VULCAN_DB))
        dao.upsert(row("kept", 1))
        dao.setActive("gone")

        val manager = manager()
        manager.start()

        assertEquals(listOf("kept"), dao.all().map { it.id })
        assertEquals("kept", manager.activeAccountId.value)
        assertEquals(2, manager.activeRepository.value.account.first()?.pupilId)
        assertFalse(exists(VULCAN_DB))
    }

    @Test
    fun droppingTheOnlyRowClearsTheActiveId() = runBlocking {
        dao.upsert(row("gone", 0))
        dao.setActive("gone")

        val manager = manager()
        manager.start()

        assertTrue(dao.all().isEmpty())
        assertNull(dao.activeId())
        assertNull(manager.activeAccountId.value)
        assertNull(manager.activeRepository.value.account.first())
    }

    @Test
    fun activeIdWithoutARowFallsToTheFirstByPosition() = runBlocking {
        twoAccounts()
        dao.setActive("deleted")

        val manager = manager()
        manager.start()

        assertEquals("a", manager.activeAccountId.value)
        assertEquals("a", dao.activeId())
        assertEquals(1, manager.activeRepository.value.account.first()?.pupilId)
    }

    @Test
    fun orphanDatabaseFileIsDeleted() = runBlocking {
        writeDatabase(VULCAN_DB, pupil(7, "Jan"), listOf(storedGrade(1)))
        writeDatabase("vulcan-kept.db", pupil(2, "Ola"))
        writeDatabase("vulcan-orphan.db", pupil(3, "Iga"))
        val orphan = context.getDatabasePath("vulcan-orphan.db").path
        File("$orphan-wal").writeText("")
        File("$orphan-shm").writeText("")
        // A crash partway through a delete can leave a side file with no database beside it.
        File(context.getDatabasePath("vulcan-stray.db").path + "-wal").writeText("")
        val kept = context.getDatabasePath("vulcan-kept.db").path
        File("$kept-wal").writeText("")
        File("$kept-shm").writeText("")
        dao.upsert(row("kept", 0))
        dao.setActive("kept")

        manager().start()

        val files = context.databaseList().toList()
        assertTrue(files.none { it.startsWith("vulcan-orphan.db") || it.startsWith("vulcan-stray.db") })
        assertTrue(exists("vulcan-kept.db"))
        assertTrue(exists("vulcan-kept.db-wal"))
        assertTrue(exists("vulcan-kept.db-shm"))
        assertTrue(exists(VULCAN_DB))
        val untouched = VulcanDatabase.create(context, VULCAN_DB)
        assertEquals(7, untouched.accountDao().account()?.pupilId)
        assertEquals(listOf(1), untouched.gradeDao().observeAll().first().map { it.id })
        untouched.close()
    }

    private companion object {
        const val VULCAN_DB = "vulcan.db"
        const val TENANT = "https://rest.example/powiat"
        const val TIMEOUT_MILLIS = 10_000L
    }
}

package io.github.expressivevulcan.data.registry

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountsDatabaseTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fileName = "accounts-test.db"
    private lateinit var db: AccountsDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(fileName)
        db = AccountsDatabase.create(context, fileName)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(fileName)
    }

    private fun account(
        id: String,
        position: Int,
        keyAlias: String = "key-$id",
    ) = StoredAccount(
        id = id,
        pupilId = position,
        unitId = 1,
        tenantUrl = "https://example.invalid/$id",
        loginId = null,
        pupilName = "Pupil $id",
        classDisplay = null,
        databaseName = "vulcan-$id.db",
        keyAlias = keyAlias,
        isParent = null,
        picturePath = null,
        position = position,
    )

    @Test
    fun listsByPosition() = runBlocking {
        val dao = db.registryDao()
        dao.upsert(account("b", 2))
        dao.upsert(account("c", 3))
        dao.upsert(account("a", 1))

        assertEquals(listOf("a", "b", "c"), dao.observeAll().first().map { it.id })
        assertEquals(listOf("a", "b", "c"), dao.all().map { it.id })
        assertEquals("b", dao.byId("b")?.id)
        dao.delete("b")
        assertNull(dao.byId("b"))
    }

    @Test
    fun activeSurvivesReopen() = runBlocking {
        val dao = db.registryDao()
        assertNull(dao.activeId())
        dao.upsert(account("a", 1))
        dao.upsert(account("b", 2))
        dao.setActive("a")
        dao.setActive("b")
        assertEquals("b", dao.observeActiveId().first())

        db.close()
        db = AccountsDatabase.create(context, fileName)

        assertEquals("b", db.registryDao().activeId())
    }

    @Test
    fun countsAliasUse() = runBlocking {
        val dao = db.registryDao()
        dao.upsert(account("a", 1, keyAlias = "shared"))
        dao.upsert(account("b", 2, keyAlias = "shared"))
        dao.upsert(account("c", 3, keyAlias = "own"))

        assertEquals(2, dao.countUsingAlias("shared"))
        assertEquals(1, dao.countUsingAlias("own"))
        assertEquals(0, dao.countUsingAlias("missing"))
    }

    @Test
    fun updateDetailsLeavesPicture() = runBlocking {
        val dao = db.registryDao()
        dao.upsert(account("a", 1))
        dao.updatePicture("a", "/pictures/a.jpg")

        dao.updateDetails("a", loginId = 7, pupilName = "New Name", classDisplay = "3B", isParent = true)

        val stored = dao.byId("a")!!
        assertEquals("/pictures/a.jpg", stored.picturePath)
        assertEquals(7, stored.loginId)
        assertEquals("New Name", stored.pupilName)
        assertEquals("3B", stored.classDisplay)
        assertTrue(stored.isParent == true)
        assertFalse(stored.isParent == false)
    }
}

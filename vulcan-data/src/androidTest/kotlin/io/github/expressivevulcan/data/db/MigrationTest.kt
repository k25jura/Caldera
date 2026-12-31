package io.github.expressivevulcan.data.db

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), VulcanDatabase::class.java)

    @Test
    fun homeworkMetadataMigrationPreservesDraftsAndCompletion() {
        helper.createDatabase(NAME, 9).use { db ->
            db.execSQL("""INSERT INTO journal (shelf,id,title,body,time,detail,people,attachments,unread,withdrawn,answerRequired)
                VALUES ('Drafts','saved','Trip','<b>Friday</b>','','','[]','[]',0,0,0)""")
            db.execSQL("INSERT INTO journal_flag (name) VALUES ('done:assignment')")
        }
        helper.runMigrationsAndValidate(NAME, 10, true, MIGRATION_9_10).use { db ->
            db.query("SELECT body, assignment_deadline FROM journal WHERE id='saved'").use {
                assertTrue(it.moveToFirst())
                assertEquals("<b>Friday</b>", it.getString(0))
                assertTrue(it.isNull(1))
            }
            db.query("SELECT name FROM journal_flag").use {
                assertTrue(it.moveToFirst())
                assertEquals("done:assignment", it.getString(0))
            }
        }
    }

    private fun SupportSQLiteDatabase.seedVersion1(isSample: Int = 0) {
        execSQL(
            """INSERT INTO account (pupilId, pupilName, schoolName, classDisplay, unitId, unitSymbol, restUrl, tenantUrl, isSample)
               VALUES (777, 'Jan Kowalski', 'SP 1', '3A', 12, '000123', 'https://rest.example', 'https://tenant.example', $isSample)""",
        )
        execSQL("INSERT INTO period (id, number, isCurrent, start, end) VALUES (40, 1, 0, '2026-02-01', '2026-06-26')")
        execSQL("INSERT INTO period (id, number, isCurrent, start, end) VALUES (41, 2, 1, '2026-09-01', '2027-01-31')")
        execSQL(
            """INSERT INTO grade (id, periodId, subjectId, subjectName, content, value, weight, columnName)
               VALUES (1, 41, 5, 'Matematyka', '5', 5.0, 2.0, 'K')""",
        )
        execSQL("INSERT INTO lesson (id, date, position, status) VALUES (1, '2026-10-30', 1, 'Changed')")
        execSQL("INSERT INTO attendance (id, date, lessonNumber, status) VALUES (1, '2026-10-30', 412, 'Present')")
        execSQL("INSERT INTO sync_status (domain, lastSuccessAt) VALUES ('Grades', 1)")
    }

    private fun migrate(isSample: Int = 0): SupportSQLiteDatabase {
        helper.createDatabase(NAME, 1).apply {
            seedVersion1(isSample)
            close()
        }
        return helper.runMigrationsAndValidate(NAME, 2, true, MIGRATION_1_2)
    }

    private fun SupportSQLiteDatabase.count(table: String): Int =
        query("SELECT COUNT(*) FROM $table").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    @Test
    fun aPairedAccountSurvivesWithBothTerms() {
        migrate().close()

        val database = Room.databaseBuilder(ApplicationProvider.getApplicationContext<Context>(), VulcanDatabase::class.java, NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10)
            .build()
        helper.closeWhenFinished(database)

        val (account, periods) = runBlocking { database.accountDao().account()!! to database.accountDao().periods() }
        assertEquals(777, account.pupilId)
        assertEquals("https://rest.example", account.restUrl)
        assertEquals("https://tenant.example", account.tenantUrl)
        assertFalse(account.isSample)
        assertNull(account.constituentId)
        assertEquals(emptyList<String>(), account.educators)
        assertEquals(listOf(40, 41), periods.map { it.id })
        assertNull(periods.first().level)
    }

    @Test
    fun cachesAreEmptiedSoTheNextOpenSyncs() {
        val database = migrate()

        listOf("grade", "lesson", "attendance", "sync_status").forEach { assertEquals(it, 0, database.count(it)) }
    }

    @Test
    fun aSampleAccountIsRemoved() {
        val database = migrate(isSample = 1)

        assertEquals(0, database.count("account"))
        assertEquals(0, database.count("period"))
    }

    @Test
    fun migrates2To3KeepsLessonsAndAddsGradeRead() {
        helper.createDatabase(NAME, 2).apply {
            execSQL("INSERT INTO lesson (id, date, position, status, changeId) VALUES (1, '2026-10-30', 1, 'Changed', 0)")
            close()
        }

        val database = helper.runMigrationsAndValidate(NAME, 3, true, MIGRATION_2_3)

        assertEquals(1, database.count("lesson"))
        database.query("SELECT plannedSubject, tripName FROM lesson").use { cursor ->
            cursor.moveToFirst()
            assertNull(cursor.getString(0))
            assertNull(cursor.getString(1))
        }
        assertEquals(0, database.count("grade_read"))
    }

    @Test
    fun upgradesFrom3To4() {
        helper.createDatabase(NAME, 3).apply {
            execSQL(
                """INSERT INTO account (pupilId, pupilName, schoolName, classDisplay, unitId, unitSymbol, restUrl, tenantUrl, isSample, constituentId, schoolShort, schoolAddress, schoolPatron, pupilNumber, journalStart, journalEnd, educators)
                   VALUES (7, 'Jan Kowalski', 'SP 1', '3A', 12, '000123', 'https://rest.example', 'https://tenant.example', 0, 99, 'SP', 'Dluga 1', 'Jana', 12, '2026-09-01', '2027-08-31', 'Anna Nowak')""",
            )
            close()
        }

        val database = helper.runMigrationsAndValidate(NAME, 4, true, MIGRATION_3_4)

        database.query("SELECT * FROM account").use { cursor ->
            cursor.moveToFirst()
            fun text(name: String) = cursor.getString(cursor.getColumnIndexOrThrow(name))
            fun int(name: String) = cursor.getInt(cursor.getColumnIndexOrThrow(name))
            assertEquals(7, int("pupilId"))
            assertEquals("Jan Kowalski", text("pupilName"))
            assertEquals("SP 1", text("schoolName"))
            assertEquals("3A", text("classDisplay"))
            assertEquals(12, int("unitId"))
            assertEquals("000123", text("unitSymbol"))
            assertEquals("https://rest.example", text("restUrl"))
            assertEquals("https://tenant.example", text("tenantUrl"))
            assertEquals(0, int("isSample"))
            assertEquals(99, int("constituentId"))
            assertEquals("SP", text("schoolShort"))
            assertEquals("Dluga 1", text("schoolAddress"))
            assertEquals("Jana", text("schoolPatron"))
            assertEquals(12, int("pupilNumber"))
            assertEquals("2026-09-01", text("journalStart"))
            assertEquals("2027-08-31", text("journalEnd"))
            assertEquals("Anna Nowak", text("educators"))
            listOf("loginId", "loginRole", "schoolTopic", "constituentName", "constituentAddress", "constituentPatron").forEach {
                assertTrue(it, cursor.isNull(cursor.getColumnIndexOrThrow(it)))
            }
        }
        assertEquals(0, database.count("school_info"))
        assertEquals(0, database.count("notified"))
    }

    @Test
    fun upgradesFrom4To5() {
        helper.createDatabase(NAME, 4).apply {
            execSQL(
                """INSERT INTO account (pupilId, pupilName, schoolName, classDisplay, unitId, unitSymbol, restUrl, tenantUrl, isSample, constituentId, schoolShort, schoolAddress, schoolPatron, pupilNumber, journalStart, journalEnd, educators, loginId, loginRole, schoolTopic, constituentName, constituentAddress, constituentPatron)
                   VALUES (7, 'Jan Kowalski', 'SP 1', '3A', 12, '000123', 'https://rest.example', 'https://tenant.example', 0, 99, 'SP', 'Dluga 1', 'Jana', 12, '2026-09-01', '2027-08-31', 'Anna Nowak', 55, 'Uczen', 'Temat', 'ZS 2', 'Krotka 2', 'Adama')""",
            )
            execSQL("INSERT INTO period (id, number, isCurrent, start, end, level) VALUES (41, 2, 1, '2026-09-01', '2027-01-31', 3)")
            execSQL(
                """INSERT INTO grade (id, periodId, subjectId, subjectName, content, value, weight, columnName)
                   VALUES (1, 41, 5, 'Matematyka', '5', 5.0, 2.0, 'K')""",
            )
            execSQL("INSERT INTO sync_status (domain, lastSuccessAt) VALUES ('Grades', 1)")
            close()
        }

        val database = helper.runMigrationsAndValidate(NAME, 5, true, MIGRATION_4_5)

        database.query("SELECT * FROM account").use { cursor ->
            cursor.moveToFirst()
            fun text(name: String) = cursor.getString(cursor.getColumnIndexOrThrow(name))
            fun int(name: String) = cursor.getInt(cursor.getColumnIndexOrThrow(name))
            assertEquals(7, int("pupilId"))
            assertEquals("Jan Kowalski", text("pupilName"))
            assertEquals("SP 1", text("schoolName"))
            assertEquals("3A", text("classDisplay"))
            assertEquals(12, int("unitId"))
            assertEquals("000123", text("unitSymbol"))
            assertEquals("https://rest.example", text("restUrl"))
            assertEquals("https://tenant.example", text("tenantUrl"))
            assertEquals(0, int("isSample"))
            assertEquals(99, int("constituentId"))
            assertEquals("SP", text("schoolShort"))
            assertEquals("Dluga 1", text("schoolAddress"))
            assertEquals("Jana", text("schoolPatron"))
            assertEquals(12, int("pupilNumber"))
            assertEquals("2026-09-01", text("journalStart"))
            assertEquals("2027-08-31", text("journalEnd"))
            assertEquals("Anna Nowak", text("educators"))
            assertEquals(55, int("loginId"))
            assertEquals("Uczen", text("loginRole"))
            assertEquals("Temat", text("schoolTopic"))
            assertEquals("ZS 2", text("constituentName"))
            assertEquals("Krotka 2", text("constituentAddress"))
            assertEquals("Adama", text("constituentPatron"))
        }
        database.query("SELECT id, periodId, content, value FROM grade").use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
            assertEquals(41, cursor.getInt(1))
            assertEquals("5", cursor.getString(2))
            assertEquals(5.0, cursor.getDouble(3), 0.0)
        }
        database.query("SELECT number, isCurrent, start, end, level FROM period WHERE id = 41").use { cursor ->
            cursor.moveToFirst()
            assertEquals(2, cursor.getInt(0))
            assertEquals(1, cursor.getInt(1))
            assertEquals("2026-09-01", cursor.getString(2))
            assertEquals("2027-01-31", cursor.getString(3))
            assertEquals(3, cursor.getInt(4))
        }
        database.query("SELECT lastSuccessAt FROM sync_status WHERE domain = 'Grades'").use { cursor ->
            cursor.moveToFirst()
            assertEquals(1, cursor.getInt(0))
        }
        listOf("account", "grade", "period", "sync_status").forEach { assertEquals(it, 1, database.count(it)) }
        assertEquals(0, database.count("teacher"))
    }

    @Test
    fun upgradesFrom5To6() {
        helper.createDatabase(NAME, 5).apply {
            execSQL("INSERT INTO account (pupilId, pupilName, unitId, unitSymbol, restUrl, tenantUrl, isSample, educators) VALUES (7, 'Jan Kowalski', 12, '000123', 'https://rest.example', 'https://tenant.example', 0, '')")
            execSQL(
                """INSERT INTO grade (id, periodId, subjectId, subjectName, content, value, weight, columnName, replacedContent)
                   VALUES (1, 41, 5, 'Matematyka', '5', 5.0, 2.0, 'K', '3')""",
            )
            close()
        }

        val database = helper.runMigrationsAndValidate(NAME, 6, true, MIGRATION_5_6)

        database.query("SELECT pupilId, restUrl FROM account").use { cursor ->
            cursor.moveToFirst()
            assertEquals(7, cursor.getInt(0))
            assertEquals("https://rest.example", cursor.getString(1))
        }
        database.query("SELECT content, replacedContent, percent FROM grade WHERE id = 1").use { cursor ->
            cursor.moveToFirst()
            assertEquals("5", cursor.getString(0))
            assertEquals("3", cursor.getString(1))
            assertTrue(cursor.isNull(2))
        }
    }

    @Test
    fun notificationSnapshotPreservesLegacyKeys() {
        helper.createDatabase(NAME, 6).use {
            it.execSQL("INSERT INTO notified (domain, `key`) VALUES ('Grades', '42')")
        }

        helper.runMigrationsAndValidate(NAME, 7, true, MIGRATION_6_7).use { database ->
            database.query("SELECT `key`, snapshot FROM notified WHERE domain = 'Grades'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("42", cursor.getString(0))
                assertTrue(cursor.isNull(1))
            }
        }
    }

    @Test
    fun existingAttendanceSurvivesWithoutALateArrivalDate() {
        helper.createDatabase(NAME, 7).use {
            it.execSQL("INSERT INTO attendance (id, date, status) VALUES (42, '2026-11-25', 'Late')")
        }

        helper.runMigrationsAndValidate(NAME, 8, true, MIGRATION_7_8).use { database ->
            database.query("SELECT status, observedChangeOn FROM attendance WHERE id = 42").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Late", cursor.getString(0))
                assertTrue(cursor.isNull(1))
            }
        }
    }

    private companion object {
        const val NAME = "migration-test.db"
    }
}

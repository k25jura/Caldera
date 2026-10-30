package io.github.expressivevulcan.hebe

import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/**
 * VULCAN's field names have drifted between API generations and no capture of the current one is
 * checked in, so each domain is pinned against both spellings the reference clients document:
 * bbrjpl1310b/iris models (2025) and Pengwius/wulkanowy-sdk models (2024).
 */
class HebeDataEndpointsTest {

    private val server = MockWebServer()
    private lateinit var client: HebeClient
    private lateinit var account: Account

    private val from = LocalDate.of(2026, 10, 26)
    private val to = LocalDate.of(2026, 11, 8)

    @Before
    fun start() {
        server.start()
        client = HebeClient(newSoftwareKey(), "Pixel 8 Pro", OkHttpClient())
        account = Account(
            unit = SchoolUnit(id = 12, symbol = "000123", restUrl = server.url("/powiat/000123/api").toString()),
            pupil = Pupil(id = 777),
            periods = listOf(Period(id = 41, current = true)),
        )
    }

    @After
    fun stop() = server.close()

    private fun enqueueEnvelope(envelope: String) = server.enqueue(
        MockResponse.Builder().body("""{"Envelope":$envelope,"Status":{"Code":0,"Message":"OK"},"RequestId":"r"}""").build(),
    )

    @Test
    fun `grades parse the 2025 field names`() = runTest {
        enqueueEnvelope(
            """[{"Id":9,"Key":"k","PupilId":777,"ContentRaw":"5+","Content":"5+","Comment":"Kartkówka","Value":5.5,
                "Numerator":null,"Denominator":null,"CreatedAt":"2026-10-20 08:15:00","ModifiedAt":"2026-10-21 09:00:00",
                "Creator":{"Id":1,"Surname":"Nowak","Name":"Anna","DisplayName":"Anna Nowak"},
                "Column":{"Id":3,"Key":"c","PeriodId":41,"Name":"Kartkówka 1","Code":"K1","Group":"","Number":1,
                  "Color":16711680,"Weight":2.0,"Subject":{"Id":5,"Key":"s","Name":"Matematyka","Kod":"MAT","Position":1},
                  "Category":{"Id":7,"Name":"Kartkówki","Code":"K"}}}]""",
        )

        val grade = client.grades(account, Period(id = 41)).single()

        assertEquals(9, grade.id)
        assertEquals("5+", grade.content)
        assertEquals(5.5, grade.value!!, 0.0)
        assertEquals("Kartkówka", grade.comment)
        assertEquals(LocalDate.of(2026, 10, 20), grade.createdAt)
        assertEquals("Anna Nowak", grade.creator?.displayName)
        assertEquals(2.0, grade.column.weight, 0.0)
        assertEquals("Matematyka", grade.column.subject.name)
        assertEquals("Kartkówki", grade.column.category?.name)
        assertEquals(41, grade.column.periodId)
    }

    @Test
    fun `grades parse the 2024 field names and date objects`() = runTest {
        enqueueEnvelope(
            """[{"Id":9,"Content":"4","ContentRaw":"4","Comment":null,"Value":4,
                "DateCreated":{"Date":"2026-10-20","DateDisplay":"20.10.2026","Time":"08:15:00","Timestamp":1792483200000},
                "DateModify":{"Date":"2026-10-21","DateDisplay":"21.10.2026","Time":"09:00:00","Timestamp":1792569600000},
                "Creator":{"Id":1,"DisplayName":"Anna Nowak"},
                "Column":{"Id":3,"PeriodId":41,"Name":"Sprawdzian","Code":"S","Weight":3,
                  "Subject":{"Id":5,"Name":"Fizyka"}}}]""",
        )

        val grade = client.grades(account, Period(id = 41)).single()

        assertEquals(LocalDate.of(2026, 10, 20), grade.createdAt)
        assertEquals(4.0, grade.value!!, 0.0)
        assertEquals(3.0, grade.column.weight, 0.0)
        assertNull(grade.comment)
    }

    @Test
    fun `grades request names the unit, pupil and period`() = runTest {
        enqueueEnvelope("[]")

        client.grades(account, Period(id = 41))

        val request = server.takeRequest()
        assertEquals("777", request.headers["vHint"])
        assertEquals(
            "/powiat/000123/api/mobile/grade/byPupil?unitId=12&pupilId=777&periodId=41" +
                "&lastSyncDate=1970-01-01%2001%3A00%3A00&lastId=-2147483648&pageSize=500",
            request.target,
        )
    }

    @Test
    fun `timetable requests the schedule with its changes merged in`() = runTest {
        enqueueEnvelope("[]")

        client.timetable(account, from, to)

        val request = server.takeRequest()
        assertEquals("777", request.headers["vHint"])
        assertEquals(
            "/powiat/000123/api/mobile/schedule/withchanges/byPupil?pupilId=777&dateFrom=2026-10-26&dateTo=2026-11-08" +
                "&lastSyncDate=1970-01-01%2001%3A00%3A00&lastId=-2147483648&pageSize=500",
            request.target,
        )
    }

    @Test
    fun `timetable parses a plain lesson and its substitution`() = runTest {
        enqueueEnvelope(
            """[{"Id":100,"MergeChangeId":null,"Event":null,"DateAt":"2026-10-30",
                "Room":{"Id":1,"Code":"12"},
                "TimeSlot":{"Id":2,"Start":"08:00","End":"08:45","Display":"08:00-08:45","Position":1},
                "Subject":{"Id":5,"Key":"s","Name":"Matematyka","Kod":"MAT","Position":1},
                "TeacherPrimary":{"Id":1,"Surname":"Nowak","Name":"Anna","DisplayName":"Anna Nowak"},
                "TeacherSecondary":null,"TeacherSecondary2":null,
                "Clazz":{"Id":1,"Key":"c","DisplayName":"3A","Symbol":"3A"},
                "Distribution":{"Id":2,"Key":"d","Shortcut":"gr1","Name":"Grupa 1","PartType":"x"},
                "PupilAlias":null,"Parent":null,
                "Substitution":{"Id":55,"UnitId":12,"ScheduleId":100,"DateAt":"2026-10-30","ChangeDateAt":null,
                  "PupilNote":"Zastępstwo","Reason":"Choroba","Event":null,
                  "Room":{"Id":3,"Code":"7"},"TimeSlot":null,"Subject":{"Id":6,"Name":"Fizyka"},
                  "TeacherPrimary":{"Id":2,"DisplayName":"Jan Kowalski"},
                  "Change":{"Id":1,"Type":2,"IsMerge":false,"Separation":false},
                  "ClassAbsence":false,"NoRoom":false,"ModifiedAt":"2026-10-29 10:00:00","Description":null}}]""",
        )

        val lesson = client.timetable(account, from, to).single()

        assertEquals(100, lesson.id)
        assertEquals(LocalDate.of(2026, 10, 30), lesson.date)
        assertEquals(LocalTime.of(8, 0), lesson.timeSlot?.start)
        assertEquals(LocalTime.of(8, 45), lesson.timeSlot?.end)
        assertEquals(1, lesson.timeSlot?.position)
        assertEquals("12", lesson.room?.code)
        assertEquals("Matematyka", lesson.subject?.name)
        assertEquals("Grupa 1", lesson.distribution?.name)
        assertEquals("Fizyka", lesson.substitution?.subject?.name)
        assertEquals("7", lesson.substitution?.room?.code)
        assertEquals("Jan Kowalski", lesson.substitution?.teacherPrimary?.displayName)
        assertEquals("Zastępstwo", lesson.substitution?.pupilNote)
        assertEquals(false, lesson.substitution?.classAbsence)
    }

    @Test
    fun `timetable parses a date object, a time with seconds and an unknown extra field`() = runTest {
        enqueueEnvelope(
            """[{"Id":100,"Date":{"Date":"2026-10-30","DateDisplay":"30.10.2026","Time":"00:00:00","Timestamp":1},
                "TimeSlot":{"Id":2,"Start":"08:00:00","End":"08:45:00","Display":"08:00-08:45","Position":1},
                "Subject":{"Id":5,"Name":"Matematyka"},"Visible":false,"BrandNewField":{"a":1}}]""",
        )

        val lesson = client.timetable(account, from, to).single()

        assertEquals(LocalDate.of(2026, 10, 30), lesson.date)
        assertEquals(LocalTime.of(8, 45), lesson.timeSlot?.end)
        assertEquals(false, lesson.visible)
    }

    @Test
    fun `attendance requests completed lessons in the date range`() = runTest {
        enqueueEnvelope("[]")

        client.attendance(account, from, to)

        assertEquals(
            "/powiat/000123/api/mobile/lesson/byPupil?pupilId=777&dateFrom=2026-10-26&dateTo=2026-11-08" +
                "&lastSyncDate=1970-01-01%2001%3A00%3A00&lastId=-2147483648&pageSize=500",
            server.takeRequest().target,
        )
    }

    @Test
    fun `attendance parses presence, and an unmarked lesson stays unmarked`() = runTest {
        enqueueEnvelope(
            """[{"LessonId":1,"Id":200,"LessonClassId":3,"DayAt":"2026-10-30","Replacement":false,
                "ModifiedAt":"2026-10-30 09:00:00","GlobalKey":"g","Topic":"Ułamki","LessonNumber":2,
                "TimeSlot":{"Id":2,"Start":"08:50","End":"09:35","Display":"08:50-09:35","Position":2},
                "Subject":{"Id":5,"Name":"Matematyka"},"TeacherPrimary":{"Id":1,"DisplayName":"Anna Nowak"},
                "JustificationStatus":null,
                "PresenceType":{"Id":2,"Symbol":"nb","Name":"nieobecność","CategoryId":1,"CategoryName":"Absence",
                  "Position":2,"Presence":false,"Absence":true,"LegalAbsence":false,"Late":false,
                  "AbsenceJustified":false,"Removed":false}},
               {"LessonId":2,"Id":201,"Day":{"Date":"2026-10-30","DateDisplay":"30.10.2026","Time":"00:00:00","Timestamp":1},
                "LessonNumber":3,"Subject":{"Id":6,"Name":"Fizyka"},"PresenceType":null}]""",
        )

        val (marked, unmarked) = client.attendance(account, from, to)

        assertEquals(LocalDate.of(2026, 10, 30), marked.date)
        assertEquals("Ułamki", marked.topic)
        assertEquals(2, marked.lessonNumber)
        assertEquals("nb", marked.presenceType?.symbol)
        assertTrue(marked.presenceType!!.absence)
        assertFalse(marked.presenceType!!.late)
        assertEquals(LocalDate.of(2026, 10, 30), unmarked.date)
        assertNull(unmarked.presenceType)
    }

    private fun gradeRows(ids: IntRange) = ids.joinToString(",", "[", "]") {
        """{"Id":$it,"Content":"5","CreatedAt":"2026-10-20",
            "Column":{"Id":3,"PeriodId":41,"Name":"K","Weight":1,"Subject":{"Id":5,"Name":"Matematyka"}}}"""
    }

    @Test
    fun `a full page fetches the next one from the last id until a short page`() = runTest {
        enqueueEnvelope(gradeRows(1..500))
        enqueueEnvelope(gradeRows(501..502))

        val grades = client.grades(account, Period(id = 41))

        assertEquals(502, grades.size)
        assertTrue("lastId=-2147483648" in server.takeRequest().target)
        assertTrue("lastId=500" in server.takeRequest().target)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `a server that ignores the cursor cannot loop forever or duplicate rows`() = runTest {
        enqueueEnvelope(gradeRows(1..500))
        enqueueEnvelope(gradeRows(1..500))

        val grades = client.grades(account, Period(id = 41))

        assertEquals(500, grades.size)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun `a null envelope on a list is malformed rather than an empty list`() = runTest {
        enqueueEnvelope("null")

        val error = runCatching { client.grades(account, Period(id = 41)) }.exceptionOrNull()

        assertTrue(error is HebeMalformedResponseException)
    }

    @Test
    fun `an unreadable date is malformed rather than a crash`() = runTest {
        enqueueEnvelope(
            """[{"Id":1,"Content":"5","CreatedAt":"wczoraj",
                "Column":{"Id":3,"PeriodId":41,"Name":"K","Weight":1,"Subject":{"Id":5,"Name":"M"}}}]""",
        )

        val error = runCatching { client.grades(account, Period(id = 41)) }.exceptionOrNull()

        assertTrue(error is HebeMalformedResponseException)
    }

    @Test
    fun `a parse failure names the problem without quoting personal data`() = runTest {
        enqueueEnvelope("""[{"Content":"Tajna ocena Jana Kowalskiego"}]""")

        val error = runCatching { client.grades(account, Period(id = 41)) }.exceptionOrNull()

        val detail = (error as HebeMalformedResponseException).detail
        assertTrue(detail, "Id" in detail || "Column" in detail)
        assertFalse(detail, "Kowalskiego" in detail)
        assertFalse(error.message.orEmpty(), "Kowalskiego" in error.message.orEmpty())
    }

    @Test
    fun `accounts keep period dates and the display fields in either spelling`() = runTest {
        enqueueEnvelope(
            """[{"Unit":{"Id":12,"Symbol":"000123","RestURL":"https://r.example/api","Name":"SP 1","DisplayName":"Szkoła 1"},
                "Pupil":{"Id":777,"FirstName":"Jan","Surname":"Kowalski"},"ClassDisplay":"3A",
                "Periods":[{"Id":41,"Number":1,"Level":3,"Current":true,"StartAt":"2026-09-01","EndAt":"2027-01-31"},
                           {"Id":42,"Number":2,"Level":3,"Current":false,
                            "Start":{"Date":"2027-02-01","DateDisplay":"","Time":"","Timestamp":1},
                            "End":{"Date":"2027-06-25","DateDisplay":"","Time":"","Timestamp":1}}]}]""",
        )

        val account = client.accounts(server.url("/powiat").toString()).single()

        assertEquals("Jan", account.pupil.firstName)
        assertEquals("Kowalski", account.pupil.surname)
        assertEquals("Szkoła 1", account.unit.displayName)
        assertEquals("3A", account.classDisplay)
        assertEquals(1, account.periods[0].number)
        assertEquals(LocalDate.of(2026, 9, 1), account.periods[0].start)
        assertEquals(LocalDate.of(2027, 6, 25), account.periods[1].end)
        assertEquals(41, account.currentPeriod?.id)
    }
}

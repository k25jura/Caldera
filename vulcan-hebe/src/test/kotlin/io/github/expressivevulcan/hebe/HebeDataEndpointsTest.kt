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

    private val firstPage = "lastSyncDate=1970-01-01%2001%3A00%3A00&lastId=-2147483648&pageSize=500"
    private val root = "/powiat/000123/api/mobile"
    private val term = Period(id = 41)
    private val school get() = account.copy(constituentUnit = ConstituentUnit(id = 99))

    @Test
    fun `term endpoints send the unit, pupil and period`() = runTest {
        repeat(2) { enqueueEnvelope("[]") }

        client.termSummaries(account, term)
        client.subjectAverages(account, term)

        val query = "unitId=12&pupilId=777&periodId=41&$firstPage"
        assertEquals("$root/grade/summary/byPupil?$query", server.takeRequest().target)
        assertEquals("$root/grade/average/byPupil?$query", server.takeRequest().target)
    }

    @Test
    fun `notes send only the pupil`() = runTest {
        enqueueEnvelope("[]")

        client.notes(account)

        assertEquals("$root/note/byPupil?pupilId=777&$firstPage", server.takeRequest().target)
    }

    @Test
    fun `school information sends only the pupil`() = runTest {
        enqueueEnvelope("[]")

        client.schoolInfo(account)

        assertEquals("$root/school/info?pupilId=777&$firstPage", server.takeRequest().target)
    }

    @Test
    fun `school information reads its topic, content and dates`() = runTest {
        enqueueEnvelope(
            """[{"Id":5,"Topic":"Zebranie","Content":"W piątek","DateAt":"2026-10-20","ModifiedAt":"2026-10-21 08:30:00",
            "Availability":1,"UnitId":12}]""",
        )

        val row = client.schoolInfo(account).single()

        assertEquals(5, row.id)
        assertEquals("Zebranie", row.topic)
        assertEquals("W piątek", row.content)
        assertEquals(LocalDate.of(2026, 10, 20), row.date)
        assertEquals(java.time.LocalDateTime.of(2026, 10, 21, 8, 30), row.modifiedAt)
    }

    @Test
    fun `school information tolerates missing fields`() = runTest {
        enqueueEnvelope("""[{"Id":1}]""")

        val row = client.schoolInfo(account).single()

        assertEquals("", row.topic)
        assertNull(row.date)
        assertNull(row.modifiedAt)
    }

    @Test
    fun `teachers send the pupil and period`() = runTest {
        enqueueEnvelope("[]")

        client.teachers(account, term)

        assertEquals("$root/teacher/byPeriod?pupilId=777&periodId=41&$firstPage", server.takeRequest().target)
    }

    @Test
    fun `teachers read their names and description, and tolerate missing ones`() = runTest {
        enqueueEnvelope(
            """[{"Id":3,"Name":"Anna","Surname":"Nowak","DisplayName":"Nowak Anna [AN]","Description":"matematyka",
            "Position":1,"BoxId":9},{"Id":4}]""",
        )

        val (full, bare) = client.teachers(account, term)

        assertEquals(3, full.id)
        assertEquals("Anna", full.name)
        assertEquals("Nowak", full.surname)
        assertEquals("Nowak Anna [AN]", full.displayName)
        assertEquals("matematyka", full.description)
        assertEquals(4, bare.id)
        assertNull(bare.name)
        assertNull(bare.description)
    }

    @Test
    fun `exams send the pupil and date range`() = runTest {
        enqueueEnvelope("[]")

        client.exams(account, from, to)

        assertEquals(
            "$root/exam/byPupil?pupilId=777&dateFrom=2026-10-26&dateTo=2026-11-08&$firstPage",
            server.takeRequest().target,
        )
    }

    @Test
    fun `holidays send the constituent id they need`() = runTest {
        enqueueEnvelope("[]")

        client.vacations(school, from, to)

        assertEquals(
            "$root/school/vacation?pupilId=777&dateFrom=2026-10-26&dateTo=2026-11-08&constituentId=99&$firstPage",
            server.takeRequest().target,
        )
    }

    @Test
    fun `lucky number sends the constituent id and day`() = runTest {
        enqueueEnvelope("""{"Day":"2026-10-30","Number":8,"ModifiedAt":"2026-10-30 06:00:00"}""")

        val lucky = client.luckyNumber(school, from)

        val target = server.takeRequest().target
        assertTrue(target, target.startsWith("$root/school/lucky?pupilId=777&constituentId=99&day=2026-10-26"))
        assertEquals(8, lucky?.number)
        assertEquals(LocalDate.of(2026, 10, 30), lucky?.day)
    }

    @Test
    fun `no lucky number is not a failure`() = runTest {
        enqueueEnvelope("null")

        assertNull(client.luckyNumber(school, from))
    }

    @Test
    fun `presence months are not paged`() = runTest {
        enqueueEnvelope(
            """[{"PeriodId":41,"Month":10,"PresencePercentage":96.5,"Absences":1,"AbsencesJustified":2,"LateArrivals":3,
                "LateArrivalsJustified":4,"Exemptions":5,"AbsencesDueToSchool":6}]""",
        )

        val month = client.presenceMonths(account, term).single()

        assertTrue(server.takeRequest().target.startsWith("$root/presence/stats/perMonth?pupilId=777&periodId=41"))
        assertEquals(1, server.requestCount)
        assertEquals(10, month.month)
        assertEquals(96.5, month.percentage!!, 0.0)
        assertEquals(1, month.absences)
        assertEquals(2, month.absencesJustified)
        assertEquals(3, month.lateArrivals)
        assertEquals(4, month.lateArrivalsJustified)
        assertEquals(5, month.exemptions)
        assertEquals(6, month.absencesDueToSchool)
    }

    private fun gradeJson(id: Int, content: String, corrected: String) =
        """{"Id":$id,"Content":"$content","Value":null,"CreatedAt":"2026-10-20 08:15:00","ModifiedAt":"2026-10-21 09:00:00",
            "Column":{"Id":3,"PeriodId":41,"Name":"K","Weight":2.0,"Color":15748172,
              "Subject":{"Id":5,"Name":"Matematyka"},"Category":{"Id":7,"Name":"Kartkówka","Code":"K"}},
            "CorrectedGrade":$corrected}"""

    @Test
    fun `a grade keeps its nested correction`() = runTest {
        enqueueEnvelope("[${gradeJson(1, "2", gradeJson(2, "4", "null"))}, ${gradeJson(3, "5", "null")}]")

        val (corrected, plain) = client.grades(account, term)

        assertEquals("4", corrected.correctedGrade?.content)
        assertNull(plain.correctedGrade)
        assertEquals(LocalDate.of(2026, 10, 21), corrected.modifiedAt)
        assertEquals(15748172, corrected.column.color)
        assertEquals("K", corrected.column.category?.code)
    }

    @Test
    fun `a lesson reads its change at both levels`() = runTest {
        enqueueEnvelope(
            """[{"Id":100,"DateAt":"2026-11-02",
                "TimeSlot":{"Id":2,"Start":"09:10","End":"09:55","Display":"09:10-09:55","Position":3},
                "Subject":{"Id":5,"Name":"Matematyka"},
                "Change":{"Id":1,"Type":2,"IsMerge":false,"Separation":true},
                "Substitution":{"Id":55,"DateAt":"2026-11-02","ChangeDateAt":"2026-11-03",
                  "TeacherAbsenceEffectName":"Uczniowie przychodzą później",
                  "TimeSlot":{"Id":3,"Start":"10:05","End":"10:50","Display":"10:05-10:50","Position":4},
                  "Change":{"Id":1,"Type":1,"IsMerge":false,"Separation":true},
                  "Distribution":{"Id":2,"Key":"d","Shortcut":"gr1","Name":"Grupa 1","PartType":"x"},
                  "ClassAbsence":false,"NoRoom":false}}]""",
        )

        val lesson = client.timetable(account, from, to).single()
        val substitution = lesson.substitution!!

        assertEquals(2, lesson.change?.type)
        assertEquals(true, lesson.change?.separation)
        assertEquals(1, substitution.change?.type)
        assertEquals("Grupa 1", substitution.distribution?.name)
        assertEquals(LocalDate.of(2026, 11, 3), substitution.changeDate)
        assertEquals(4, substitution.timeSlot?.position)
        assertEquals("Uczniowie przychodzą później", substitution.effect)
    }

    @Test
    fun `attendance reads its legal absence flag and group`() = runTest {
        enqueueEnvelope(
            """[{"Id":200,"DayAt":"2026-10-30","LessonNumber":412,
                "TimeSlot":{"Id":2,"Start":"08:50","End":"09:35","Display":"08:50-09:35","Position":2},
                "Distribution":{"Id":2,"Key":"d","Shortcut":"gr1","Name":"Grupa 1","PartType":"x"},
                "PresenceType":{"Id":2,"Symbol":"x","Name":"y","Presence":false,"Absence":true,"LegalAbsence":true,
                  "Late":false,"AbsenceJustified":false,"Removed":false}}]""",
        )

        val row = client.attendance(account, from, to).single()

        assertEquals(true, row.presenceType?.legalAbsence)
        assertEquals("Grupa 1", row.distribution?.name)
    }

    @Test
    fun `exams parse the recorded fields`() = runTest {
        enqueueEnvelope(
            """[{"Id":7,"Key":"k","Type":"Sprawdzian","TypeId":1,"Content":"Ułamki","CreatedAt":"2026-10-20 08:15:00",
                "ModifiedAt":"2026-10-21 09:00:00","DeadlineAt":"2026-11-05",
                "Creator":{"Id":1,"Surname":"Nowak","Name":"Anna","DisplayName":"Anna Nowak"},
                "Subject":{"Id":5,"Key":"s","Name":"Matematyka","Kod":"MAT","Position":1},"PupilId":777,"Didactics":null}]""",
        )

        val exam = client.exams(account, from, to).single()

        assertEquals("Sprawdzian", exam.type)
        assertEquals("Ułamki", exam.content)
        assertEquals(LocalDate.of(2026, 11, 5), exam.deadline)
        assertEquals(LocalDate.of(2026, 10, 20), exam.createdAt)
        assertEquals(LocalDate.of(2026, 10, 21), exam.modifiedAt)
        assertEquals("Anna Nowak", exam.creator?.displayName)
        assertEquals("Matematyka", exam.subject.name)
    }

    @Test
    fun `holidays parse their name and dates`() = runTest {
        enqueueEnvelope("""[{"Id":1,"Name":"Boże Narodzenie","From":"2026-12-25","To":"2026-12-26"}]""")

        val holiday = client.vacations(school, from, to).single()

        assertEquals("Boże Narodzenie", holiday.name)
        assertEquals(LocalDate.of(2026, 12, 25), holiday.from)
        assertEquals(LocalDate.of(2026, 12, 26), holiday.to)
    }

    @Test
    fun `term summaries and averages parse with empty entries`() = runTest {
        enqueueEnvelope(
            """[{"Id":1,"PupilId":777,"PeriodId":41,"Subject":{"Id":5,"Name":"Matematyka"},
                "Entry_1":null,"Entry_2":"5","Entry_3":null,"ModifiedAt":null}]""",
        )
        enqueueEnvelope("""[{"Id":2,"PeriodId":41,"PupilId":777,"Subject":{"Id":5,"Name":"Matematyka"},"Average":"4,50","Points":null,"Scope":"legacy"}]""")

        val summary = client.termSummaries(account, term).single()
        val average = client.subjectAverages(account, term).single()

        assertNull(summary.entry1)
        assertEquals("5", summary.entry2)
        assertEquals(5, summary.subject.id)
        assertEquals("4,50", average.average)
    }

    @Test
    fun `notes tolerate missing fields`() = runTest {
        enqueueEnvelope("""[{"Id":1}]""")

        val row = client.notes(account).single()

        assertEquals(1, row.id)
        assertNull(row.points)
    }

    @Test
    fun `a note reads its points, category and date`() = runTest {
        enqueueEnvelope(
            """[{"Id":1,"Key":"k","IdPupil":777,"Positive":false,"ValidAt":"2026-09-18","ModifiedAt":"2026-09-18 10:00:00",
            "Points":10,"Content":"pomoc","Category":{"Id":2,"Name":"Inne","Type":null,"DefaultPoints":10,"Kind":1},
            "Creator":{"Id":3,"DisplayName":"Anna Nowak","Name":"Anna","Surname":"Nowak"}}]""",
        )

        val row = client.notes(account).single()

        assertEquals(10, row.points)
        assertEquals("pomoc", row.content)
        assertEquals("Inne", row.category?.name)
        assertEquals("Anna Nowak", row.creator?.displayName)
        assertEquals(LocalDate.of(2026, 9, 18), row.validAt)
    }

    @Test
    fun `the account reads its school details`() = runTest {
        enqueueEnvelope(
            """[{"Unit":{"Id":12,"Symbol":"000123","RestURL":"https://r.example/api","Name":"SP 1","Short":"SP1",
                  "Address":"Długa 1","Patron":"Jana","DisplayName":"Szkoła 1"},
                "ConstituentUnit":{"Id":99,"Short":"SP1","Name":"SP 1","Address":"Długa 1","Patron":null,"SchoolTopic":"x"},
                "EducatorsList":[{"GlobalKey":"g","Name":"Anna Nowak","Group":null}],
                "Journal":{"Id":1,"StartAt":"2026-09-01","EndAt":"2027-08-31","PupilNumber":12},
                "Pupil":{"Id":777,"FirstName":"Jan","Surname":"Kowalski"},
                "Periods":[{"Id":41,"Number":1,"Level":3,"Current":true,"StartAt":"2026-09-01","EndAt":"2027-01-31"}]}]""",
        )

        val found = client.accounts(server.url("/powiat").toString()).single()

        assertEquals("SP1", found.unit.short)
        assertEquals("Długa 1", found.unit.address)
        assertEquals("Jana", found.unit.patron)
        assertEquals(99, found.constituentUnit?.id)
        assertEquals("Anna Nowak", found.educators.single().name)
        assertEquals(LocalDate.of(2026, 9, 1), found.journal?.start)
        assertEquals(LocalDate.of(2027, 8, 31), found.journal?.end)
        assertEquals(12, found.journal?.pupilNumber)
        assertEquals(3, found.periods.single().level)
    }

    @Test
    fun `an account with a null login still parses`() = runTest {
        enqueueEnvelope(
            """[{"Unit":{"Id":12,"Symbol":"000123","RestURL":"https://r.example/api"},"Login":null,
                "Pupil":{"Id":777}}]""",
        )

        assertNull(client.accounts(server.url("/powiat").toString()).single().login)
    }

    @Test
    fun `an account reads its login`() = runTest {
        enqueueEnvelope(
            """[{"Unit":{"Id":12,"Symbol":"000123","RestURL":"https://r.example/api","SchoolTopic":"t"},
                "Login":{"Id":5,"LoginRole":"Uczen","Value":"x"},
                "ConstituentUnit":{"Id":99,"Name":"SP 1","Address":"Długa 1","Patron":"Jana"},
                "Pupil":{"Id":777}}]""",
        )

        val found = client.accounts(server.url("/powiat").toString()).single()

        assertEquals(5, found.login?.id)
        assertEquals("Uczen", found.login?.loginRole)
        assertEquals("t", found.unit.schoolTopic)
        assertEquals("SP 1", found.constituentUnit?.name)
        assertEquals("Jana", found.constituentUnit?.patron)
    }

    @Test
    fun `two rows of one lesson in a slot both survive`() = runTest {
        fun row(substitution: Int) =
            """{"Id":100,"DateAt":"2026-11-02","TimeSlot":{"Start":"09:10","End":"09:55","Position":3},
                "Substitution":{"Id":$substitution,"ClassAbsence":false}}"""
        enqueueEnvelope("[${row(1)}, ${row(2)}]")

        assertEquals(2, client.timetable(account, from, to).size)
    }

    @Test
    fun `a null in an optional field falls back to its default`() = runTest {
        enqueueEnvelope(
            """[{"Id":1,"Content":"5","CreatedAt":"2026-10-20",
                "Column":{"Id":3,"PeriodId":41,"Name":"K","Weight":1,"Color":null,
                  "Subject":{"Id":5,"Name":"Matematyka","Position":null}}}]""",
        )
        enqueueEnvelope(
            """[{"Id":100,"DateAt":"2026-11-02","Change":{"Type":1,"Separation":null},
                "Substitution":{"Id":1,"ClassAbsence":null}}]""",
        )
        enqueueEnvelope(
            """[{"Id":200,"DayAt":"2026-10-30","PresenceType":{"Name":"x","LegalAbsence":null,"Absence":null}}]""",
        )

        assertEquals(0, client.grades(account, term).single().column.color)
        assertEquals(false, client.timetable(account, from, to).single().change?.separation)
        assertEquals(false, client.attendance(account, from, to).single().presenceType?.legalAbsence)
    }

    @Test
    fun `an unreadable optional date is null rather than a failure`() = runTest {
        enqueueEnvelope(
            """[{"Id":1,"Content":"5","CreatedAt":"2026-10-20","ModifiedAt":"",
                "Column":{"Id":3,"PeriodId":41,"Name":"K","Weight":1,"Subject":{"Id":5,"Name":"M"}}}]""",
        )
        enqueueEnvelope(
            """[{"Id":100,"DateAt":"2026-11-02","Substitution":{"Id":1,"ChangeDateAt":"nie wiadomo"}}]""",
        )
        enqueueEnvelope(
            """[{"Id":7,"DeadlineAt":"2026-11-05","CreatedAt":null,"ModifiedAt":"","Subject":{"Id":5,"Name":"M"}}]""",
        )

        assertNull(client.grades(account, term).single().modifiedAt)
        assertNull(client.timetable(account, from, to).single().substitution?.changeDate)
        assertNull(client.exams(account, from, to).single().modifiedAt)
    }

    @Test
    fun `rows that differ only by their change both survive`() = runTest {
        fun row(change: Int, type: Int) =
            """{"Id":100,"DateAt":"2026-11-02","TimeSlot":{"Start":"09:10","End":"09:55","Position":3},
                "Change":{"Id":$change,"Type":$type,"Separation":true},
                "Substitution":{"Id":7,"Change":{"Id":$change,"Type":1},"ClassAbsence":false}}"""
        enqueueEnvelope("[${row(1, 2)}, ${row(2, 1)}]")

        assertEquals(2, client.timetable(account, from, to).size)
    }

    @Test
    fun `timetable changes send the pupil and range and parse the recorded fields`() = runTest {
        enqueueEnvelope(
            """[{"Id":55,"UnitId":12,"ScheduleId":100,"DateAt":"2026-11-02","ChangeDateAt":null,"PupilNote":"","Reason":null,
                "Event":null,"Room":null,"TimeSlot":null,"Subject":{"Id":6,"Key":"s","Name":"Fizyka","Kod":"F","Position":2},
                "TeacherPrimary":{"Id":2,"Surname":"K","Name":"J","DisplayName":"Jan Kowalski"},
                "TeacherAbsenceEffectName":"Zastępstwo","Change":{"Id":55,"Type":2,"IsMerge":false,"Separation":true},
                "Distribution":{"Id":2,"Key":"d","Shortcut":"gr2","Name":"Grupa 2","PartType":"x"},
                "ClassAbsence":false,"NoRoom":false,"ModifiedAt":"2026-10-29 10:00:00","Description":null}]""",
        )

        val change = client.timetableChanges(account, from, to).single()

        assertEquals(
            "$root/schedule/changes/byPupil?pupilId=777&dateFrom=2026-10-26&dateTo=2026-11-08&$firstPage",
            server.takeRequest().target,
        )
        assertEquals(55, change.id)
        assertEquals("Fizyka", change.subject?.name)
        assertEquals("Jan Kowalski", change.teacherPrimary?.displayName)
        assertEquals("Grupa 2", change.distribution?.name)
        assertEquals("Zastępstwo", change.effect)
    }
}

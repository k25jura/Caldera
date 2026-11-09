package io.github.expressivevulcan.ui.account

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.ui.attendance.attendanceUiState
import io.github.expressivevulcan.ui.grades.gradesUiState
import io.github.expressivevulcan.ui.home.HomeEvent
import io.github.expressivevulcan.ui.home.HomeUiState
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.shell.schoolDetails
import io.github.expressivevulcan.ui.tests.testsUiState
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.ui.timetable.timetableUiState
import io.github.expressivevulcan.ui.today.todayUiState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 1)
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val events = mutableListOf<HomeEvent>()

    private fun entity(
        constituentName: String? = null,
        schoolName: String? = "SP 1",
        patron: String? = null,
    ) = AccountEntity(
        pupilId = 1, pupilName = "Jan Kowalski", schoolName = schoolName, classDisplay = "3A", unitId = 1, unitSymbol = "1",
        restUrl = "", tenantUrl = "", isSample = false, constituentName = constituentName, schoolPatron = patron,
    )

    private fun state(
        account: AccountEntity = entity(),
        hasInfo: Boolean = false,
        isSample: Boolean = false,
        pupilNumber: Int? = null,
        term: PeriodEntity? = null,
    ): HomeUiState {
        val range = today.minusMonths(3)..today.plusMonths(3)
        return HomeUiState(
            shell = ShellUiState(
                "Jan Kowalski", "JK", null, isSample = isSample, isSyncing = false, lastSyncedAt = null, failure = null, failureDetail = null,
                pupilNumber = pupilNumber, isParent = false, classDisplay = "3A", school = schoolDetails(account, hasInfo),
            ),
            term = term,
            today = todayUiState(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, LocalDateTime.of(today, LocalTime.NOON), emptySet()),
            grades = gradesUiState(emptyList()),
            timetable = timetableUiState(emptyList(), emptyList(), emptyList(), range, today, emptySet(), emptySet()),
            attendance = attendanceUiState(emptyList(), emptyList(), emptyList(), range, today, emptySet(), emptySet()),
            tests = testsUiState(emptyList(), emptyMap(), range, today),
        )
    }

    private fun show(state: HomeUiState, modifier: Modifier = Modifier) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                AccountScreen(state, "Pixel", { events += it }, {}, {}, {}, modifier)
            }
        }
    }

    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun sectionsAppearInOrder() {
        // Taller than any screen and top-aligned, so the lazy list composes every section on one scale.
        show(state(), Modifier.wrapContentHeight(Alignment.Top, unbounded = true).height(3000.dp))

        val school = top(context.getString(R.string.account_school))
        val device = top(context.getString(R.string.account_device))
        val app = top(context.getString(R.string.account_app))
        val signOut = top(context.getString(R.string.action_sign_out_account))
        assertTrue(school < device && device < app && app < signOut)
    }

    @Test
    fun sampleHidesDevice() {
        show(state(isSample = true))

        compose.onNodeWithText(context.getString(R.string.account_device)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.action_leave_sample)).assertIsDisplayed()
    }

    @Test
    fun constituentNameIsPreferred() {
        show(state(entity(constituentName = "Zespol Szkol nr 2")))

        compose.onNodeWithText("Zespol Szkol nr 2").assertIsDisplayed()
        compose.onNodeWithText("SP 1").assertDoesNotExist()
    }

    @Test
    fun fallsBackToSchoolName() {
        show(state(entity(constituentName = null)))

        compose.onNodeWithText("SP 1").assertIsDisplayed()
    }

    @Test
    fun journalNumberAndTermAreTiles() {
        show(state(pupilNumber = 7, term = PeriodEntity(1, 1, true, LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 31))))

        compose.onNodeWithTag("journal_tile").assertIsDisplayed()
        compose.onNodeWithTag("term_tile").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.account_journal_number)).assertIsDisplayed()
        compose.onNodeWithText("7").assertIsDisplayed()
        val journal = compose.onNodeWithTag("journal_tile").fetchSemanticsNode().boundsInRoot
        val term = compose.onNodeWithTag("term_tile").fetchSemanticsNode().boundsInRoot
        assertTrue(journal.right <= term.left && journal.top == term.top)
    }

    @Test
    fun tilesAndSchoolFormOneGroup() {
        show(state(pupilNumber = 7, term = PeriodEntity(1, 1, true, LocalDate.of(2026, 9, 1), LocalDate.of(2027, 1, 31))))

        val journal = compose.onNodeWithTag("journal_tile").fetchSemanticsNode().boundsInRoot
        val term = compose.onNodeWithTag("term_tile").fetchSemanticsNode().boundsInRoot
        val school = compose.onNodeWithTag("school_row").fetchSemanticsNode().boundsInRoot
        val gap = with(compose.density) { 3.dp.toPx() }
        // The group's small gap, not the 8dp between sections.
        assertTrue(abs(term.left - journal.right - gap) < 1f)
        assertTrue(abs(school.top - journal.bottom - gap) < 1f)
        assertTrue(journal.bottom == term.bottom)
    }

    @Test
    fun aTermWithNoEndShowsOnlyItsNumber() {
        show(state(term = PeriodEntity(1, 2, true, LocalDate.of(2026, 9, 1), null)))

        compose.onNodeWithTag("term_tile").assertIsDisplayed()
        compose.onNodeWithText("2").assertIsDisplayed()
    }

    @Test
    fun schoolNameAndPatronShareOneRow() {
        show(state(entity(schoolName = "SP nr 5", patron = "Jana Pawła II")))

        compose.onNodeWithText("SP nr 5 im. Jana Pawła II").assertIsDisplayed()
    }

    @Test
    fun educatorsAndInfoLeftTheAccountPage() {
        show(state(entity(), hasInfo = true))

        compose.onNodeWithText(context.getString(R.string.account_school_info)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.tab_teachers)).assertDoesNotExist()
    }


    @Test
    fun signOutNamesThePupil() {
        show(state())

        compose.onNodeWithText(context.getString(R.string.action_sign_out_account)).performClick()

        compose.onNodeWithText(context.getString(R.string.sign_out_body, "Jan Kowalski")).assertIsDisplayed()
        assertTrue(events.isEmpty())
    }
}

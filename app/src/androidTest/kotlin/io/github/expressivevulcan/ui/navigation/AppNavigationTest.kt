package io.github.expressivevulcan.ui.navigation

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.MainActivity
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.VulcanDatabase
import io.github.expressivevulcan.data.registry.StoredAccount
import io.github.expressivevulcan.ui.format.weekdayDayMonth
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the sample pupil in the `qa` build, so the real app is untouched. Needs an unlocked phone. */
@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val container
        get() = ApplicationProvider.getApplicationContext<ExpressiveVulcanApp>().container

    private fun text(id: Int) = compose.activity.getString(id)

    private fun assertTitle(id: Int) {
        compose.waitUntil(WAIT_MILLIS) {
            runCatching { compose.onNodeWithTag("page_title").assertTextEquals(text(id)) }.isSuccess
        }
    }

    /** Today's title is the date, so it is compared with the phone's own rendering of it. */
    private fun assertTodayTitle() {
        val locale = compose.activity.resources.configuration.locales[0]
        compose.waitUntil(WAIT_MILLIS) {
            // Read the date on every try, so a midnight during the wait can't strand the test on yesterday.
            val date = weekdayDayMonth(LocalDate.now(), locale).replaceFirstChar { it.titlecase(locale) }
            runCatching { compose.onNodeWithTag("page_title").assertTextEquals(date) }.isSuccess
        }
    }

    @Before
    fun loadSamplePupil() {
        runBlocking {
            container.accountsReady.first { it }
            container.accounts.activeRepository.value.loadSampleData()
        }
        assertTodayTitle()
    }

    /** The process outlives each test, so a row left here would decide what the next one opens on. */
    @After
    fun removeAddedAccounts() {
        runBlocking {
            container.registry.registryDao().all().forEach { container.accounts.signOut(it.id) }
        }
    }

    @After
    fun restoreTheLanguage() {
        compose.runOnUiThread { AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList()) }
    }

    @Test
    fun tabsChangeThePage() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)
        compose.onNodeWithContentDescription(text(R.string.tab_timetable)).performClick()
        assertTitle(R.string.tab_timetable)
        compose.onNodeWithContentDescription(text(R.string.tab_attendance)).performClick()
        assertTitle(R.string.tab_attendance)
    }

    @Test
    fun swipingTabBarMovesToTheAdjacentTab() {
        compose.onNodeWithTag("tab_bar").performTouchInput { swipeLeft() }
        assertTitle(R.string.tab_grades)
        compose.onNodeWithTag("tab_bar").performTouchInput { swipeLeft() }
        assertTitle(R.string.tab_timetable)
    }

    @Test
    fun subPagesPushAndComeBackToTheSameTab() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        openSettings()

        Espresso.pressBack()
        assertTitle(R.string.account_title)
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        assertTitle(R.string.tab_grades)
    }

    @Test
    fun accountMenuOpensSettingsAndReturnsToTheCurrentTab() {
        compose.onNodeWithContentDescription(text(R.string.tab_timetable)).performClick()
        assertTitle(R.string.tab_timetable)

        compose.onNodeWithTag("avatar_button").performTouchInput { longClick() }
        compose.onNodeWithText(text(R.string.settings_title)).performClick()
        assertTitle(R.string.settings_title)

        Espresso.pressBack()
        assertTitle(R.string.tab_timetable)
    }

    @Test
    fun aSubjectExpandsInPlace() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        compose.onNodeWithText("Matematyka").performClick()
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText("Praca domowa").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithText("Praca domowa").assertIsDisplayed()
        assertTitle(R.string.tab_grades)
    }

    @Test
    fun behaviourExpandsInPlace() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        val prefix = text(R.string.grades_behaviour_total).substringBefore("%")
        val list = compose.onNode(hasScrollToNodeAction())
        list.performScrollToNode(hasText(prefix, substring = true))
        compose.onNodeWithText(prefix, substring = true).performClick()
        compose.waitForIdle()

        list.performScrollToNode(hasText("Punkty na początek semestru", substring = true))
        compose.onNodeWithText("Punkty na początek semestru", substring = true).assertIsDisplayed()
        assertTitle(R.string.tab_grades)
    }

    @Test
    fun switchingTabsKeepsTheChosenView() {
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription(text(R.string.tab_today)).performClick()
        assertTodayTitle()
        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()
        assertTitle(R.string.tab_grades)

        compose.onNodeWithTag("view_switch_1").assertIsSelected()
    }

    @Test
    fun recreatingTheActivityKeepsThePage() {
        openSettings()

        compose.activityRule.scenario.recreate()

        assertTitle(R.string.settings_title)
    }

    @Test
    fun choosingALanguageKeepsTheSettingsPage() {
        openSettings()
        compose.onNodeWithText(text(R.string.settings_language)).performClick()
        assertTitle(R.string.settings_language)
        // The page title shares the row's name and is drawn after the content, so the row is found by excluding the title.
        // The home row can still be in the tree while the page slides in, so wait until only the page's row is left.
        val row = hasText(text(R.string.settings_language)) and !hasTestTag("page_title")
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(row).fetchSemanticsNodes().size == 1 }
        compose.onNode(row).performClick()

        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText(text(R.string.language_pl)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text(R.string.language_pl)).performClick()

        assertTitle(R.string.settings_language)
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText("Język").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun testsOpensFromTheMoreButton() {
        openTests()
    }

    @Test
    fun leavingTestsGivesThePillItsSelectionBack() {
        openTests()

        compose.onNodeWithContentDescription(text(R.string.tab_grades)).performClick()

        assertTitle(R.string.tab_grades)
    }

    @Test
    fun openingUpdatesFromAccountKeepsAccountOnBack() {
        openAccountPage()
        compose.onNodeWithText(text(R.string.update_title)).performClick()
        assertTitle(R.string.update_title)
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        assertTitle(R.string.account_title)
    }

    @Test
    fun switchKeepsTheAccountPage() {
        val (_, second) = twoAccounts()
        openAccountPage()

        runBlocking { container.accounts.switchTo(second) }

        assertPupilShown(SECOND_PUPIL)
        assertTitle(R.string.account_title)
    }

    /** Review Focus 5. The first account lives in vulcan.db, like the one on an upgraded phone. */
    @Test
    fun switchNeverCrashesOnAClosedDatabase() {
        val (first, second) = twoAccounts()
        openAccountPage()
        runBlocking { container.accounts.switchTo(second) }
        assertPupilShown(SECOND_PUPIL)

        compose.runOnUiThread { container.sync.signOut(first) }
        runBlocking {
            withTimeout(WAIT_MILLIS) { container.accounts.accounts.first { rows -> rows.none { it.id == first } } }
        }

        assertPupilShown(SECOND_PUPIL)
        assertTitle(R.string.account_title)
    }

    /** The Home ViewModel must never be rebuilt on the repository being closed: its first reads throw. */
    @Test
    fun signingOutOfTheOnlyAccountInVulcanDbShowsPairing() {
        val only = runBlocking {
            val row = stored(pupilOnScreen(), "only", "vulcan.db", "vulcan-device-key", position = 0)
            container.registry.registryDao().upsert(row)
            container.registry.registryDao().setActive(row.id)
            container.accounts.start()
            row.id
        }
        assertTodayTitle()

        compose.runOnUiThread { container.sync.signOut(only) }

        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText(text(R.string.pairing_connect)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(text(R.string.pairing_connect)).assertIsDisplayed()
    }

    private suspend fun pupilOnScreen() = checkNotNull(container.accounts.activeRepository.value.account.first())

    /**
     * The sample pupil's vulcan.db and a second file, both listed. Both stay marked as samples, so
     * no sync ever leaves the phone. Starting again opens the new row, as it does after an add.
     */
    private fun twoAccounts(): Pair<String, String> = runBlocking {
        val context = ApplicationProvider.getApplicationContext<ExpressiveVulcanApp>()
        val dao = container.registry.registryDao()
        val pupil = pupilOnScreen()
        val other = pupil.copy(pupilId = pupil.pupilId + 1, pupilName = SECOND_PUPIL)
        val database = VulcanDatabase.create(context, SECOND_DATABASE)
        database.accountDao().update(other, emptyList())
        database.close()

        val first = stored(pupil, "first", "vulcan.db", "vulcan-device-key", position = 0)
        val second = stored(other, "second", SECOND_DATABASE, "vulcan-device-key-test", position = 1)
        dao.upsert(first)
        dao.upsert(second)
        dao.setActive(first.id)
        container.accounts.start()
        first.id to second.id
    }

    private fun stored(pupil: AccountEntity, id: String, database: String, keyAlias: String, position: Int) = StoredAccount(
        id = id,
        pupilId = pupil.pupilId,
        unitId = pupil.unitId,
        tenantUrl = pupil.tenantUrl,
        loginId = pupil.loginId,
        pupilName = pupil.pupilName,
        classDisplay = pupil.classDisplay,
        databaseName = database,
        keyAlias = keyAlias,
        isParent = null,
        picturePath = null,
        position = position,
    )

    private fun assertPupilShown(name: String) {
        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun quickMailToTeacherSavesDraftOnBack() {
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.tab_teachers)).performClick()
        assertTitle(R.string.tab_teachers)
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.journal_mail_teacher, "Anna Nowak")).performClick()
        assertTitle(R.string.journal_mail_new)
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Anna Nowak  ×").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text(R.string.journal_subject)).performTextInput("Physics")
        compose.onNodeWithText(text(R.string.journal_body)).performTextInput("Can we meet?")
        Espresso.pressBack()
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Physics").fetchSemanticsNodes().isNotEmpty()) Espresso.pressBack()
        assertTitle(R.string.tab_teachers)
        Espresso.pressBack()
        assertTodayTitle()
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.journal_mail)).performClick()
        assertTitle(R.string.journal_mail)
        compose.onNodeWithText(text(R.string.journal_drafts)).performClick()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Physics").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Physics").performClick()
        assertTitle(R.string.journal_mail_new)
        compose.onNodeWithText("Can we meet?").assertExists()
    }

    @Test
    fun replyingInPreviewRequiresConfirmationAndMovesDraftToSent() {
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.journal_mail)).performClick()
        assertTitle(R.string.journal_mail)
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Wycieczka klasowa").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Wycieczka klasowa").performClick()
        compose.onNodeWithText(text(R.string.journal_reply)).performClick()
        assertTitle(R.string.journal_mail_new)
        compose.onNodeWithText(text(R.string.journal_body)).performTextInput("Thank you!")
        compose.onNodeWithText(text(R.string.journal_send)).performScrollTo().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.journal_send_confirm, "Anna Nowak")).assertExists()
        compose.onNode(hasText(text(R.string.journal_send)) and hasAnyAncestor(isDialog())).performClick()
        assertTitle(R.string.journal_mail)
        compose.onNodeWithText(text(R.string.journal_sent)).performClick()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Re: Wycieczka klasowa").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Re: Wycieczka klasowa").performClick()
        compose.onNodeWithText("Thank you!").assertExists()
    }

    @Test
    fun homeworkAndMeetingsAreReachableFromMore() {
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.journal_homework)).performClick()
        assertTitle(R.string.journal_homework)
        compose.onNodeWithText("Matematyka").assertExists()
        Espresso.pressBack()
        assertTodayTitle()
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.journal_school)).performClick()
        assertTitle(R.string.journal_school)
        compose.onNodeWithText(text(R.string.journal_meetings)).performClick()
        assertTitle(R.string.journal_meetings)
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Zebranie klasy 3A").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openAccountPage() {
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("JP").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("JP").performClick()
        assertTitle(R.string.account_title)
    }

    private fun openTests() {
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.tab_tests)).performClick()
        assertTitle(R.string.tab_tests)
    }

    private fun openSettings() {
        compose.onNodeWithText("JP").performClick()
        assertTitle(R.string.account_title)
        compose.onNodeWithText(text(R.string.settings_title)).performClick()
        assertTitle(R.string.settings_title)
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
        const val SECOND_PUPIL = "Anna Testowa"
        const val SECOND_DATABASE = "vulcan-test-second.db"
    }
}

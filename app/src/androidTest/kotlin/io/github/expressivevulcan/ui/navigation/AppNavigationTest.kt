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
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.test.performClick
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
import org.junit.Assert.assertEquals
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
    private fun assertTodayTitle(timeout: Long = WAIT_MILLIS) {
        val locale = compose.activity.resources.configuration.locales[0]
        compose.waitUntil(timeout) {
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
        // The first Room migration and shader compilation can take longer on a cold emulator.
        assertTodayTitle(timeout = 15_000L)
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
    fun theOpenTabIsDraggedToAnotherAndOpensItOnRelease() {
        val bar = compose.onNodeWithTag("tab_bar")
        bar.performTouchInput {
            down(androidx.compose.ui.geometry.Offset(width * .2f, centerY))
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(width * .055f, 0f), delayMillis = 16) }
        }
        // Still where it was: the page only changes once the finger lifts.
        assertTitleIsNot(R.string.tab_attendance)
        bar.performTouchInput { up() }
        assertTitle(R.string.tab_attendance)
        bar.performTouchInput { swipe(androidx.compose.ui.geometry.Offset(width * .75f, centerY), androidx.compose.ui.geometry.Offset(1f, centerY), 200) }
        compose.onNodeWithTag("next_lesson").assertExists()
    }

    private fun assertTitleIsNot(title: Int) =
        compose.onNode(androidx.compose.ui.test.hasTestTag("page_title") and androidx.compose.ui.test.hasText(text(title))).assertDoesNotExist()

    @Test
    fun swipesChangeGradesAndAttendanceViews() {
        for (page in listOf(R.string.tab_grades, R.string.tab_attendance)) {
            compose.onNodeWithContentDescription(text(page)).performClick()
            compose.onNodeWithTag("view_switch").performTouchInput { swipeLeft() }
            compose.onNodeWithTag("view_switch_1").assertIsSelected()
            compose.onNodeWithTag("view_switch").performTouchInput { swipeRight() }
            compose.onNodeWithTag("view_switch_0").assertIsSelected()
        }
    }

    private fun holdAndRelease(trigger: SemanticsNodeInteraction, label: Int) {
        trigger.performTouchInput {
            down(center)
            advanceEventTime(750)
            moveTo(center)
        }
        compose.mainClock.advanceTimeBy(800)
        val target = compose.onNodeWithText(text(label)).fetchSemanticsNode().boundsInRoot.center
        compose.onRoot().performTouchInput {
            moveTo(target)
            up()
        }
    }

    @Test
    fun holdAndReleaseSelectsTheMenuItemUnderTheFinger() {
        holdAndRelease(compose.onNodeWithTag("avatar_button"), R.string.settings_title)
        assertTitle(R.string.settings_title)
        Espresso.pressBack()
        holdAndRelease(compose.onNodeWithContentDescription(text(R.string.action_more_pages)), R.string.journal_homework)
        assertTitle(R.string.journal_homework)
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

        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText(text(R.string.language_pl)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text(R.string.language_pl)).performClick()

        compose.waitUntil(WAIT_MILLIS) {
            compose.onAllNodes(hasTestTag("page_title") and hasText("Ustawienia")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Język").assertExists()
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
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Anna Nowak").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("message_subject").performTextInput("Physics")
        compose.onNodeWithTag("message_body").performTextInput("Can we meet?")
        Espresso.pressBack()
        compose.waitForIdle()
        if (compose.onAllNodesWithText("Physics").fetchSemanticsNodes().isNotEmpty()) Espresso.pressBack()
        assertTitle(R.string.tab_teachers)
        Espresso.pressBack()
        assertTodayTitle()
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.journal_mail)).performClick()
        assertTitle(R.string.journal_mail)
        compose.onNodeWithTag("mail_folders").performClick()
        compose.onNodeWithTag("folder_Drafts").performClick()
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
        compose.onNodeWithTag("message_body").performTextInput("Thank you!")
        compose.onNodeWithText(text(R.string.journal_send)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.journal_send_confirm, "Anna Nowak")).assertExists()
        compose.onNode(hasText(text(R.string.journal_send)) and hasAnyAncestor(isDialog())).performClick()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText(text(R.string.journal_reply)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        assertTitle(R.string.journal_mail)
        compose.onNodeWithTag("mail_folders").performClick()
        compose.onNodeWithTag("folder_Sent").performClick()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Re: Wycieczka klasowa").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Re: Wycieczka klasowa").performClick()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Thank you!").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openMail() {
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.journal_mail)).performClick()
        assertTitle(R.string.journal_mail)
        waitForText("Wycieczka klasowa")
    }

    private fun waitForText(label: String) {
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun folderMenuShowsEmptyFoldersAndSupportsReleaseToSelect() {
        openMail()
        val folders = compose.onNodeWithTag("mail_folders")
        folders.performClick()
        compose.onNodeWithTag("folder_Inbox").assertTextEquals(text(R.string.journal_inbox), "4")
        compose.onNodeWithTag("folder_Drafts").assertTextEquals(text(R.string.journal_drafts), "0")
        Espresso.pressBack()
        holdAndRelease(folders, R.string.journal_drafts)
        waitForText(text(R.string.journal_empty_drafts))
    }

    @Test
    fun swipingTheMailListStepsThroughUnreadAndStarred() {
        openMail()
        val list = compose.onNodeWithTag("mail_list")
        list.performTouchInput { swipeLeft() }
        compose.onNodeWithText(text(R.string.journal_unread)).assertIsSelected()
        list.performTouchInput { swipeLeft() }
        compose.onNodeWithText(text(R.string.journal_starred)).assertIsSelected()
        list.performTouchInput { swipeRight() }
        compose.onNodeWithText(text(R.string.journal_unread)).assertIsSelected()
    }

    @Test
    fun mailSelectionIsScopedToSearchResultsAndTrashNeedsConfirmation() {
        openMail()
        compose.onNodeWithText("Zbiórka", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("mail_search").performTextInput("pracowni")
        waitForText("Zajęcia w pracowni")
        compose.onNodeWithText("Wycieczka klasowa").assertDoesNotExist()
        compose.onNodeWithTag("mail_search").performTextReplacement("nowak")
        waitForText("Wycieczka klasowa")
        compose.onNodeWithText("Zajęcia w pracowni").assertDoesNotExist()
        compose.onNodeWithText("Wycieczka klasowa").performTouchInput { longClick() }
        compose.onNodeWithContentDescription(text(R.string.journal_select_all)).performClick()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.journal_selected, 2)).assertExists()
        compose.onNodeWithContentDescription(text(R.string.journal_star)).performClick()
        compose.onNodeWithContentDescription(text(R.string.journal_close_search)).performClick()
        compose.onNodeWithText(text(R.string.journal_starred)).performClick()
        waitForText("Koło matematyczne")
        compose.onNodeWithText("Zajęcia w pracowni").assertDoesNotExist()
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.journal_select, "Wycieczka klasowa")).performClick()
        compose.onNodeWithText("Koło matematyczne").performClick()
        compose.onNodeWithContentDescription(text(R.string.journal_move_trash)).performClick()
        compose.onNodeWithText(text(R.string.journal_trash_confirm)).assertExists()
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        compose.onNodeWithContentDescription(text(R.string.journal_move_trash)).performClick()
        compose.onNodeWithTag("prompt_confirm").performClick()
        waitForText(text(R.string.journal_empty_starred))
        compose.onNodeWithTag("mail_folders").performClick()
        compose.onNodeWithTag("folder_Trash").performClick()
        waitForText("Wycieczka klasowa")
        compose.onNodeWithText("Koło matematyczne").assertExists()
        compose.onNodeWithText("Zajęcia w pracowni").assertDoesNotExist()
    }

    @Test
    fun searchingFormattedTextNeverOpensMailOrMarksItRead() {
        openMail()
        compose.onNodeWithTag("mail_list").performTouchInput { swipeDown() }
        compose.onNodeWithContentDescription(text(R.string.action_refresh)).performClick()
        compose.onNodeWithTag("mail_search").performTextInput("zbiorka")
        waitForText("Wycieczka klasowa")
        compose.onNodeWithText("Zbiórka", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Koło matematyczne").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.journal_close_search)).performClick()
        compose.onNodeWithText(text(R.string.journal_unread)).performClick()
        compose.onNodeWithText("Wycieczka klasowa").assertIsDisplayed()
        compose.onNodeWithText("Wycieczka klasowa").performTouchInput { longClick() }
        compose.onNodeWithContentDescription(text(R.string.journal_mark_read)).performClick()
        waitForText(text(R.string.journal_empty_unread))
        compose.onNodeWithContentDescription(text(R.string.action_refresh)).assertIsDisplayed()
    }

    @Test
    fun readerMarksReadAndCanReturnAMessageToUnread() {
        openMail()
        compose.onNodeWithText(text(R.string.journal_unread)).performClick()
        compose.onNodeWithText("Koło matematyczne").assertDoesNotExist()
        compose.onNodeWithText("Wycieczka klasowa").performClick()
        waitForText(text(R.string.journal_reply))
        compose.onNodeWithText("Zbiórka o 8:15", substring = true).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.journal_mark_unread)).performClick()
        waitForText("Wycieczka klasowa")
        compose.onNodeWithText("Wycieczka klasowa").performClick()
        waitForText(text(R.string.journal_reply))
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        waitForText(text(R.string.journal_empty_unread))
        compose.onNodeWithText(text(R.string.journal_unread)).performClick()
        compose.onNodeWithText("Wycieczka klasowa").performClick()
        waitForText(text(R.string.journal_forward))
        compose.onNodeWithText(text(R.string.journal_forward)).performClick()
        assertTitle(R.string.journal_mail_new)
        compose.onNodeWithText("Fwd: Wycieczka klasowa").assertExists()
        compose.onNodeWithText("Zbiórka o 8:15", substring = true).assertExists()
        compose.onNodeWithText(text(R.string.journal_send)).assertIsNotEnabled()
    }

    @Test
    fun suggestionsAndTeacherPickerBuildOneFormattedDraft() {
        openMail()
        compose.onNodeWithContentDescription(text(R.string.journal_mail_new)).performClick()
        assertTitle(R.string.journal_mail_new)
        compose.onNodeWithText("Anna Nowak").assertDoesNotExist()
        compose.onNodeWithTag("recipient_query").performTextInput("anna")
        waitForText("Anna Nowak")
        compose.onNodeWithText("Anna Nowak").performClick()
        compose.onNodeWithTag("recipient_suggestions").assertDoesNotExist()
        compose.onNodeWithTag("message_subject").performTextInput("Plans")
        compose.onNodeWithTag("message_body").performTextInput("Friday")
        compose.onNodeWithTag("message_body").performTextInputSelection(TextRange(0, 6))
        compose.onNodeWithContentDescription(text(R.string.journal_bold)).performClick()
        compose.onNodeWithContentDescription(text(R.string.journal_pick_teachers)).performClick()
        assertTitle(R.string.tab_teachers)
        compose.onNodeWithTag("add_recipients").assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.journal_search)).assertIsDisplayed()
        compose.onNodeWithTag("teachers_search").performTextInput("Lis")
        compose.onNodeWithText("Maria Lis").performClick()
        compose.onNodeWithTag("add_recipients").assertIsEnabled().performClick()
        assertTitle(R.string.journal_mail_new)
        compose.onNodeWithText(text(R.string.journal_send)).assertIsEnabled().performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.journal_send_confirm, "Anna Nowak +1")).assertExists()
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        assertTitle(R.string.journal_mail)
        compose.onNodeWithTag("mail_folders").performClick()
        compose.onNodeWithTag("folder_Drafts").performClick()
        waitForText("Plans")
        compose.onNodeWithText("Plans").performClick()
        assertTitle(R.string.journal_mail_new)
        compose.onNodeWithText("Friday").assertExists()
        val saved = runBlocking {
            container.accounts.activeRepository.value.journal.entries(io.github.expressivevulcan.data.db.Shelf.Drafts).first().single()
        }
        assertEquals("<div><b>Friday</b></div>", saved.body)
        assertEquals(2, saved.people.size)
        compose.onNodeWithContentDescription(text(R.string.journal_discard)).performClick()
        compose.onNodeWithTag("prompt_confirm").performClick()
        waitForText(text(R.string.journal_empty_drafts))
    }

    @Test
    fun homeworkAndMeetingsAreReachableFromMore() {
        compose.onNodeWithContentDescription(text(R.string.action_more_pages)).performClick()
        compose.onNodeWithText(text(R.string.journal_homework)).performClick()
        assertTitle(R.string.journal_homework)
        waitForText("Matematyka")
        compose.onNodeWithText("Rozwiąż zadania", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Matematyka").performClick()
        compose.onNodeWithText(text(R.string.journal_created)).assertExists()
        compose.onNodeWithText(text(R.string.journal_deadline)).assertExists()
        compose.onAllNodesWithText("Matematyka")[0].performClick()
        compose.onNodeWithText("Matematyka").performTouchInput { swipeLeft() }
        compose.onNodeWithText(text(R.string.journal_todo)).assertIsSelected()
        compose.onNodeWithText("Matematyka").performTouchInput { swipeRight() }
        compose.onNodeWithText(text(R.string.journal_all)).assertIsSelected()
        compose.onNodeWithTag("journal_search").performTextInput("wykres")
        waitForText("Fizyka")
        compose.onNodeWithText("Matematyka").assertDoesNotExist()
        compose.onNodeWithContentDescription(text(R.string.journal_done)).performClick()
        compose.onNodeWithText(text(R.string.journal_done)).performClick()
        waitForText("Fizyka")
        compose.onNodeWithContentDescription(text(R.string.journal_clear_search)).performClick()
        compose.onNodeWithContentDescription(text(R.string.action_back)).performClick()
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

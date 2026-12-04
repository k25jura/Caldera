package io.github.expressivevulcan.ui.account

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.filters.SdkSuppress
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.attendance.attendanceUiState
import io.github.expressivevulcan.ui.components.LocalGlassEnabled
import io.github.expressivevulcan.ui.grades.gradesUiState
import io.github.expressivevulcan.ui.home.HomeEvent
import io.github.expressivevulcan.ui.home.HomeShell
import io.github.expressivevulcan.ui.home.HomeUiState
import io.github.expressivevulcan.ui.shell.AccountChip
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.tests.testsUiState
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.ui.timetable.timetableUiState
import io.github.expressivevulcan.ui.today.todayUiState
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountSwitcherTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 1)
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val events = mutableListOf<HomeEvent>()
    private var accountOpened = 0
    private var addOpened = 0

    private val jan = AccountChip("a", "JK", null, "Jan Kowalski")
    private val anna = AccountChip("b", "AN", null, "Anna Nowak")

    private fun state(accounts: List<AccountChip>, active: String? = accounts.firstOrNull()?.id, isSample: Boolean = false): HomeUiState {
        val range = today.minusMonths(3)..today.plusMonths(3)
        return HomeUiState(
            shell = ShellUiState(
                "Jan Kowalski", "JK", null, isSample = isSample, isSyncing = false, lastSyncedAt = null, failure = null, failureDetail = null,
                accounts = accounts, activeAccountId = active, isParent = false, classDisplay = "3A",
            ),
            term = null,
            today = todayUiState(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), null, LocalDateTime.of(today, LocalTime.NOON), emptySet()),
            grades = gradesUiState(emptyList()),
            timetable = timetableUiState(emptyList(), emptyList(), emptyList(), range, today, emptySet(), emptySet()),
            attendance = attendanceUiState(emptyList(), emptyList(), emptyList(), range, today, emptySet(), emptySet()),
            tests = testsUiState(emptyList(), emptyMap(), range, today),
        )
    }

    private fun showHome(state: HomeUiState, glass: () -> Boolean = { true }) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                CompositionLocalProvider(LocalGlassEnabled provides glass()) {
                    HomeShell(state, onEvent = { events += it }, onOpenAccount = { accountOpened++ }, onAddAccount = { addOpened++ })
                }
            }
        }
    }

    private fun showAccount(state: HomeUiState) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                AccountScreen(state, "Pixel", { events += it }, {}, {}, {}, onAddAccount = { addOpened++ })
            }
        }
    }

    private fun longPressAvatar() = compose.onNodeWithTag("avatar_button").performTouchInput { longClick() }

    @Test
    fun swipingAvatarUpAndDownCyclesAccounts() {
        val third = AccountChip("c", "KS", null, "Kasia")
        showHome(state(listOf(jan, anna, third)))

        val avatar = compose.onNodeWithTag("avatar_button")
        avatar.performTouchInput { swipeLeft() }
        avatar.performTouchInput { swipeUp(startY = bottom - 2f, endY = top + 2f) }
        avatar.performTouchInput { swipeDown(startY = top + 2f, endY = bottom - 2f) }

        compose.runOnIdle {
            assertEquals(listOf(HomeEvent.SwitchAccount(anna.id), HomeEvent.SwitchAccount(third.id)), events)
            assertEquals(0, accountOpened)
        }
    }

    @Test
    fun longPressListsAccounts() {
        showHome(state(listOf(jan, anna)))

        longPressAvatar()

        compose.onNodeWithText("Jan Kowalski").assertIsDisplayed()
        compose.onNodeWithText("Anna Nowak").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.action_account_page)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.action_add_account)).assertIsDisplayed()
        assertEquals(0, accountOpened)
    }

    @Test
    @SdkSuppress(minSdkVersion = 31)
    fun openFlyoutFollowsTheGlassSetting() {
        var glass by mutableStateOf(false)
        showHome(state(listOf(jan, anna)), glass = { glass })
        longPressAvatar()
        fun menuBackground() = compose.onNodeWithText(anna.label).captureToImage().toPixelMap().let {
            it[it.width - 4, it.height / 2]
        }

        val solid = menuBackground()
        compose.runOnIdle { glass = true }
        org.junit.Assert.assertNotEquals(solid, menuBackground())
    }

    @Test
    fun flyoutDistinguishesParentAndStudentForTheSamePupil() {
        showHome(state(listOf(jan, jan.copy(id = "parent", isParent = true))))
        longPressAvatar()

        compose.onNodeWithText(jan.label).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.account_role_parent_of, jan.label)).performClick()
        assertEquals(HomeEvent.SwitchAccount("parent"), events.last())
    }

    @Test
    fun tapStillOpensAccount() {
        showHome(state(listOf(jan, anna)))

        compose.onNodeWithTag("avatar_button").performClick()

        assertEquals(1, accountOpened)
    }

    @Test
    fun menuSwitchesAccount() {
        showHome(state(listOf(jan, anna)))

        longPressAvatar()
        compose.onNodeWithText("Anna Nowak").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.SwitchAccount("b")), events)
    }

    @Test
    fun rowSwitchesAccount() {
        showAccount(state(listOf(jan, anna)))

        compose.onNodeWithTag("account_b").performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.SwitchAccount("b")), events)
    }

    @Test
    fun rowPlusAddsAnAccount() {
        showAccount(state(listOf(jan)))

        compose.onNodeWithTag("account_add").performClick()

        assertEquals(1, addOpened)
    }

    @Test
    fun oneAccountShowsOnlyAvatarAndPlus() {
        showAccount(state(listOf(jan)))

        compose.onNodeWithTag("account_active").assertIsDisplayed()
        compose.onNodeWithTag("account_add").assertIsDisplayed()
        compose.onNodeWithTag("account_b").assertDoesNotExist()
    }

    @Test
    fun sampleHidesAdd() {
        showAccount(state(emptyList(), active = null, isSample = true))
        compose.onNodeWithTag("account_add").assertDoesNotExist()
    }

    @Test
    fun sampleMenuHasNoAddAccount() {
        showHome(state(emptyList(), active = null, isSample = true))

        longPressAvatar()

        compose.onNodeWithText(context.getString(R.string.action_account_page)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.action_add_account)).assertDoesNotExist()
    }

    @Test
    fun signOutDialogDoesNotOutliveASwitch() {
        var active by mutableStateOf("a")
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                // The same shape as SignedInStack: everything on the page restarts when the account changes.
                key(active) { AccountScreen(state(listOf(jan, anna), active), "Pixel", { events += it }, {}, {}, {}) }
            }
        }

        compose.onNodeWithText(context.getString(R.string.action_sign_out_account)).performClick()
        compose.onNodeWithText(context.getString(R.string.sign_out_title)).assertIsDisplayed()
        active = "b"
        compose.waitForIdle()

        compose.onNodeWithText(context.getString(R.string.sign_out_title)).assertDoesNotExist()
    }
}

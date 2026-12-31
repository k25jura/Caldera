package io.github.expressivevulcan.ui.settings

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.filters.SdkSuppress
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.MainActivity
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.AppSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the sample pupil in the `qa` build, so the real app is untouched. Needs an unlocked phone. */
@RunWith(AndroidJUnit4::class)
class SettingsHomeTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val container
        get() = ApplicationProvider.getApplicationContext<ExpressiveVulcanApp>().container

    private var original: AppSettings? = null

    private fun text(id: Int) = compose.activity.getString(id)

    private fun assertTitle(id: Int) {
        compose.waitUntil(WAIT_MILLIS) {
            runCatching { compose.onNodeWithTag("page_title").assertTextEquals(text(id)) }.isSuccess
        }
    }

    @Before
    fun loadSamplePupil() {
        runBlocking {
            original = container.settings.settings.first()
            container.accountsReady.first { it }
            container.accounts.activeRepository.value.loadSampleData()
        }
        openSettings()
    }

    /** The process outlives each test, so a changed setting would leak into the next one. */
    @After
    fun restore() {
        runBlocking {
            original?.let { saved -> container.settings.update { saved } }
            container.registry.registryDao().all().forEach { container.accounts.signOut(it.id) }
        }
    }

    private fun openSettings() {
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("JP").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("JP").performClick()
        assertTitle(R.string.account_title)
        compose.onNodeWithText(text(R.string.settings_title)).performClick()
        assertTitle(R.string.settings_title)
    }

    private fun assertRow(title: Int, subtitle: String) {
        compose.onNodeWithText(text(title)).assertExists()
        compose.onNodeWithText(subtitle).assertExists()
    }

    @Test
    fun homeHoldsTheSettingsThatWouldBeAloneOnAPage() {
        assertRow(R.string.settings_appearance, text(R.string.settings_appearance_summary))
        compose.onNodeWithText(text(R.string.settings_notifications)).assertExists()
        compose.onNodeWithText(text(R.string.settings_language)).assertExists()

        val before = runBlocking { container.settings.settings.first().syncOnOpen }
        compose.onNodeWithText(text(R.string.settings_sync_open)).performClick()
        compose.waitUntil(WAIT_MILLIS) { runBlocking { container.settings.settings.first().syncOnOpen != before } }
        assertTitle(R.string.settings_title)
    }

    @Test
    fun notificationsSubtitleFollowsTheSwitch() {
        setNotifications(false)
        waitForNotificationsSubtitle(R.string.settings_off)

        setNotifications(true)
        // Android 13 and later hold a stored "on" back until the permission is granted, as the page does.
        val shown = if (compose.activity.needsNotificationPermission()) R.string.settings_off else R.string.settings_on
        waitForNotificationsSubtitle(shown)
    }

    /** Looked up on the Notifications row alone. */
    private fun waitForNotificationsSubtitle(subtitle: Int) {
        val row: SemanticsMatcher = hasText(text(R.string.settings_notifications)) and hasText(text(subtitle))
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodes(row).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun eachRowOpensItsPage() {
        listOf(
            R.string.settings_appearance,
            R.string.settings_notifications,
        ).forEach { title ->
            compose.onNodeWithText(text(title)).performClick()
            assertTitle(title)
            Espresso.pressBack()
            assertTitle(R.string.settings_title)
        }
    }

    @Test
    fun backFromASubPageReturnsToSettings() {
        compose.onNodeWithText(text(R.string.settings_notifications)).performClick()
        assertTitle(R.string.settings_notifications)

        Espresso.pressBack()
        assertTitle(R.string.settings_title)

        Espresso.pressBack()
        assertTitle(R.string.account_title)
    }

    @Test
    @SdkSuppress(minSdkVersion = 31)
    fun glassTransparencySurvivesRecreation() {
        runBlocking { container.settings.update { it.copy(frostedGlass = true, glassTransparency = 65) } }
        compose.onNodeWithText(text(R.string.settings_appearance)).performClick()
        assertTitle(R.string.settings_appearance)
        compose.onNodeWithTag("glass_transparency").performSemanticsAction(SemanticsActions.SetProgress) { it(38f) }
        compose.waitUntil(WAIT_MILLIS) { runBlocking { container.settings.settings.first().glassTransparency == 38 } }
        compose.activityRule.scenario.recreate()
        assertTitle(R.string.settings_appearance)
        compose.onNodeWithText(text(R.string.glass_transparency) + " · 38%").assertExists()
    }

    @Test
    fun subPageSurvivesRecreation() {
        compose.onNodeWithText(text(R.string.settings_notifications)).performClick()
        assertTitle(R.string.settings_notifications)

        compose.activityRule.scenario.recreate()

        assertTitle(R.string.settings_notifications)
    }

    private fun setNotifications(on: Boolean) {
        runBlocking { container.settings.update { it.copy(notifications = it.notifications.copy(enabled = on)) } }
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}

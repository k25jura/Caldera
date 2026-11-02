package io.github.expressivevulcan.ui.account

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AccountAvatarTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun aMissingFileShowsInitials() {
        compose.setContent { ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") { AccountAvatar("JK", File(context.filesDir, "avatars/gone.jpg").path, 48.dp) } }
        compose.waitForIdle()

        compose.onNodeWithText("JK").assertIsDisplayed()
    }

    @Test
    fun anUndecodableFileShowsInitials() {
        val junk = File(context.cacheDir, "junk-avatar.jpg").apply { writeText("not a picture") }
        compose.setContent { ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") { AccountAvatar("JK", junk.path, 48.dp) } }
        compose.waitForIdle()

        compose.onNodeWithText("JK").assertIsDisplayed()
        junk.delete()
    }
}

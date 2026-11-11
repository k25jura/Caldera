package io.github.expressivevulcan.ui.pairing

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PairingScreenTest {

    @get:Rule
    val compose = createComposeRule()

    // The phone may run in any language, so text is looked up rather than written out.
    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun show(state: PairingUiState, access: CameraAccess = CameraAccess.Granted, onEvent: (PairingEvent) -> Unit = {}) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PairingScreen(state, onEvent, cameraAccess = access)
            }
        }
    }

    @Test
    fun textIsFirst() {
        show(PairingUiState())

        compose.onNodeWithTag("view_switch_0").assertIsSelected()
        compose.onNodeWithText(text(R.string.pairing_token)).assertExists()
        compose.onNodeWithText(text(R.string.pairing_symbol)).assertExists()
    }

    @Test
    fun tokenIsNotShownAfterScan() {
        show(PairingUiState(mode = PairingMode.Qr, token = "SECRETTOKEN", symbol = "powiat_1", qrFilled = true))

        compose.onNodeWithText(text(R.string.pairing_qr_done)).assertExists()
        compose.onNodeWithText("SECRETTOKEN").assertDoesNotExist()
        compose.onNodeWithText("powiat_1").assertDoesNotExist()
        compose.onNodeWithText(text(R.string.pairing_pin)).assertExists()
        compose.onNodeWithTag("view_switch_1").assertIsSelected()
    }

    @Test
    fun refusedCameraOffersText() {
        val events = mutableListOf<PairingEvent>()
        show(PairingUiState(mode = PairingMode.Qr), CameraAccess.Refused) { events += it }

        compose.onNodeWithText(text(R.string.pairing_qr_use_text)).performClick()

        compose.runOnIdle { assert(events == listOf(PairingEvent.SelectMode(PairingMode.Text))) }
    }
}

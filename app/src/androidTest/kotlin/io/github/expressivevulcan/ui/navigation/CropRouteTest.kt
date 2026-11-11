package io.github.expressivevulcan.ui.navigation

import android.net.Uri
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.ui.home.HomeEvent
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CropRouteTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun saveIsForTheAccountThePageWasOpenedFor() {
        val uri = "content://media/picker/0/com.android.providers.media.photopicker/media/1000"
        val frame = CropFrame(10f, 20f, 5f)

        val event = Route.CropPicture(accountId = "account-a", uri = uri).saved(frame)

        assertEquals(HomeEvent.ChoosePicture("account-a", Uri.parse(uri), frame), event)
    }

    @Test
    fun thePageClosesWhenAnotherAccountBecomesCurrent() {
        val active = MutableStateFlow<String?>("account-a")
        var closed = 0
        compose.setContent { CloseWhenAccountChanges("account-a", active, onClose = { closed++ }) }
        compose.waitForIdle()
        assertEquals(0, closed)

        // No account for a moment, as while the registry loads, is not a change.
        active.value = null
        compose.waitForIdle()
        assertEquals(0, closed)

        active.value = "account-b"
        compose.waitForIdle()
        assertEquals(1, closed)

        active.value = "account-a"
        compose.waitForIdle()
        assertEquals(1, closed)
    }
}

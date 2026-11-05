package io.github.expressivevulcan.ui.navigation

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.ui.home.HomeEvent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CropRouteTest {

    @Test
    fun saveIsForTheAccountThePageWasOpenedFor() {
        val uri = "content://media/picker/0/com.android.providers.media.photopicker/media/1000"
        val frame = CropFrame(10f, 20f, 5f)

        val event = Route.CropPicture(accountId = "account-a", uri = uri).saved(frame)

        assertEquals(HomeEvent.ChoosePicture("account-a", Uri.parse(uri), frame), event)
    }
}

package io.github.expressivevulcan.updates

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class UpdateDeliveryTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun manualChecksBypassFreshResultsAndRecoverAfterFailure() = runBlocking {
        var calls = 0
        val source = object : UpdateSource {
            override fun latest(): AppRelease? {
                if (++calls == 3) throw IOException("offline")
                return null
            }
            override suspend fun download(release: AppRelease, destination: File, progress: (Float?) -> Unit) =
                error("No update available")
        }
        val updates = AppUpdates(context, source, "updates-test-${System.nanoTime()}")
        updates.setAlerts(false)
        updates.check()
        updates.check()
        assertEquals(1, calls)
        repeat(5) {
            updates.check(force = true)
            assertEquals(if (calls == 3) UpdatePhase.CheckFailed else UpdatePhase.Idle, updates.state.value.phase)
        }
        assertEquals(6, calls)
    }

    @Test
    fun interruptedDownloadCanBeRetriedAndInvalidApkIsRejected() = runBlocking {
        val source = FixtureSource(AppRelease("1.0.3", "QA", "", 4, null)) { _, file ->
            file.writeText("fake")
            throw IOException("network disconnected")
        }
        val updates = AppUpdates(context, source, "updates-test-${System.nanoTime()}")
        updates.setAlerts(false)
        updates.check(force = true)
        updates.download()
        assertEquals(UpdatePhase.DownloadFailed, updates.state.value.phase)

        source.write = { _, file -> file.writeText("fake") }
        updates.download()
        assertEquals(UpdatePhase.InvalidApk, updates.state.value.phase)
        assertNull(updates.installIntent())
    }

    @Test
    fun verifiedHigherVersionCanOpenAndroidInstaller() = runBlocking {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue(arguments.getString("otaFixture") == "true")
        check(context.packageName.endsWith(".qa"))
        val candidate = File(context.filesDir, "update-fixture.apk")
        check(candidate.isFile)
        val release = AppRelease("1.0.3", "QA upgrade", "", candidate.length(), null)
        val source = FixtureSource(release) { _, file -> candidate.copyTo(file, overwrite = true) }
        val stageForUi = arguments.getString("stageForUi") == "true"
        val updates = AppUpdates(context, source, if (stageForUi) "app_updates" else "update-fixture")
        updates.setAlerts(false)
        updates.check(force = true)
        updates.download()
        assertEquals(UpdatePhase.Ready, updates.state.value.phase)
        val intent = updates.installIntent()
        assertNotNull(intent)
        assertEquals(
            if (context.packageManager.canRequestPackageInstalls()) Intent.ACTION_VIEW else Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            intent!!.action,
        )
        if (intent.action == Intent.ACTION_VIEW) {
            assertNotNull(intent.`package`)
            assertEquals(intent.data, intent.clipData?.getItemAt(0)?.uri)
        }
        if (arguments.getString("openInstaller") == "true") {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private class FixtureSource(
        private val release: AppRelease,
        var write: (AppRelease, File) -> Unit,
    ) : UpdateSource {
        override fun latest() = release
        override suspend fun download(release: AppRelease, destination: File, progress: (Float?) -> Unit) {
            progress(null)
            write(release, destination)
            progress(1f)
        }
    }
}

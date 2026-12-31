package io.github.expressivevulcan.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.ExpressiveVulcanApp
import io.github.expressivevulcan.R
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The whole way from the diary to a placed widget, in a host of the test's own rather than on the home screen. */
@RunWith(AndroidJUnit4::class)
class LessonWidgetHostTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ApplicationProvider.getApplicationContext<ExpressiveVulcanApp>()
    private val manager = AppWidgetManager.getInstance(app)
    private lateinit var host: AppWidgetHost
    private lateinit var view: AppWidgetHostView

    @Before
    fun place() {
        instrumentation.uiAutomation.adoptShellPermissionIdentity("android.permission.BIND_APPWIDGET")
        runBlocking {
            app.container.accountsReady.first { it }
            app.container.accounts.activeRepository.value.loadSampleData()
        }
        instrumentation.runOnMainSync {
            host = AppWidgetHost(app, HOST_ID).apply { startListening() }
            val id = host.allocateAppWidgetId()
            assumeTrue(manager.bindAppWidgetIdIfAllowed(id, ComponentName(app, LessonWidget::class.java)))
            view = host.createView(app, id, manager.getAppWidgetInfo(id))
        }
    }

    @After
    fun remove() {
        instrumentation.runOnMainSync {
            host.stopListening()
            host.deleteHost()
        }
        instrumentation.uiAutomation.dropShellPermissionIdentity()
    }

    private fun subject(): String? {
        var text: String? = null
        instrumentation.runOnMainSync { text = view.findViewById<TextView>(R.id.widget_subject)?.text?.toString() }
        return text
    }

    private fun waitForSubject(expected: String) {
        val end = System.currentTimeMillis() + 10_000
        while (subject() != expected && System.currentTimeMillis() < end) Thread.sleep(100)
        assertEquals(expected, subject())
    }

    @Test
    fun aPlacedWidgetShowsTheDiaryAndFollowsIt() = runBlocking {
        val repository = app.container.accounts.activeRepository.value
        val today = LocalDate.now()
        val lessons = repository.lessons(today, today.plusDays(30)).first()
        val shown = widgetContent(lessons, repository.daysOff.first(), null, null, LocalDateTime.now()).lesson
        waitForSubject(checkNotNull(shown).subjectName.orEmpty())

        app.container.accounts.leaveSample()
        waitForSubject(app.getString(R.string.widget_no_account))
    }

    private companion object {
        const val HOST_ID = 7
    }
}

package io.github.expressivevulcan.widget

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.LessonEntity
import io.github.expressivevulcan.data.db.LessonStatus
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LessonWidgetTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val day = LocalDate.of(2026, 11, 4)

    private fun lesson(position: Int, subject: String, status: LessonStatus = LessonStatus.Planned) = LessonEntity(
        id = position, date = day, startTime = LocalTime.of(7 + position, 0), endTime = LocalTime.of(7 + position, 45), position = position,
        subjectName = subject, teacherName = null, room = "1$position", groupName = null, status = status, note = null,
        plannedSubject = null, tripName = null,
    )

    private val lessons = listOf(lesson(1, "Wychowanie do życia w rodzinie", LessonStatus.Substituted), lesson(2, "Fizyka"))
    private fun content(rows: List<LessonEntity> = lessons, hour: Int = 7) =
        widgetContent(rows, emptyList(), 8, 8, day.atTime(hour, 30))

    /** Inflated and laid out as a launcher does it, at [width] by [height] dp. */
    private fun draw(content: WidgetContent?, width: Int, height: Int): View {
        lateinit var view: View
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val density = context.resources.displayMetrics.density
            view = lessonViews(context, content, rowsIn(height), width >= 250).apply(context, FrameLayout(context))
            view.measure(
                View.MeasureSpec.makeMeasureSpec((width * density).toInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec((height * density).toInt(), View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        }
        return view
    }

    private fun View.text(id: Int) = findViewById<TextView>(id).text.toString()
    private fun View.shown(id: Int) = findViewById<View>(id).visibility == View.VISIBLE

    @Test
    fun theTallWidgetHasTheLessonItsRoomTheNextOneAndTheLuckyNumber() {
        val view = draw(content(), width = 320, height = 150)
        assertEquals("Wychowanie do życia w rodzinie", view.text(R.id.widget_subject))
        assertTrue(view.text(R.id.widget_facts).contains("11"))
        assertTrue(view.findViewById<android.view.ViewGroup>(R.id.widget_rows).getChildAt(0).text(R.id.widget_row_text) == "Fizyka")
        assertEquals("8", view.text(R.id.widget_lucky))
        assertTrue(view.shown(R.id.widget_change))
    }

    @Test
    fun theShortWidgetKeepsToTheLesson() {
        val view = draw(content(), width = 200, height = 64)
        assertTrue(view.shown(R.id.widget_facts))
        assertTrue(!view.shown(R.id.widget_rows) && !view.shown(R.id.widget_top))
    }

    @Test
    fun withoutAPupilItAsksForAnAccount() {
        val view = draw(null, width = 320, height = 130)
        assertEquals(context.getString(R.string.widget_no_account), view.text(R.id.widget_subject))
        assertTrue(!view.shown(R.id.widget_top) && !view.shown(R.id.widget_number) && view.shown(R.id.widget_icon))
    }
}

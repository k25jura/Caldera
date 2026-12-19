package io.github.expressivevulcan.ui.teachers

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TeachersScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val lists = TeacherLists(
        yours = listOf(
            TeacherRow("Anna Nowak", listOf("Język polski"), "Wychowawca"),
            TeacherRow("Piotr Zieliński", listOf("Fizyka", "Chemia"), null),
        ),
        others = listOf(TeacherRow("Ewa Adamska", emptyList(), "Pedagog")),
    )

    private fun show(shown: TeacherLists? = lists) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                TeachersScreen(shown, onBack = {})
            }
        }
    }

    private fun top(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test
    fun teachersShowsYoursFirst() {
        show()

        val yours = top(context.getString(R.string.teachers_yours))
        val everyone = top(context.getString(R.string.teachers_everyone))
        assertTrue(yours < top("Anna Nowak") && top("Piotr Zieliński") < everyone && everyone < top("Ewa Adamska"))
        compose.onNodeWithText("Język polski").assertIsDisplayed()
        compose.onNodeWithText("Pedagog").assertIsDisplayed()
    }

    @Test
    fun teachersSearchFilters() {
        show()

        compose.onNodeWithTag("teachers_search").performTextInput("jezyk")
        // The test activity pans for the keyboard where the app resizes, which would push the rows off screen.
        Espresso.closeSoftKeyboard()

        compose.onNodeWithText("Anna Nowak").assertIsDisplayed()
        compose.onNodeWithText("Piotr Zieliński").assertDoesNotExist()
        compose.onNodeWithText("Ewa Adamska").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.teachers_everyone)).assertDoesNotExist()
    }

    @Test
    fun searchStartsShownAtTheBottom() {
        show()

        compose.onNodeWithTag("teachers_search").assertIsDisplayed()
        val search = compose.onNodeWithTag("teachers_search").fetchSemanticsNode().boundsInRoot
        assertTrue(top("Ewa Adamska") < search.top)
    }

    @Test
    fun searchHidesWhileScrollingDownAndReturnsScrollingUp() {
        val staff = List(60) { TeacherRow("Teacher $it", listOf("Subject $it"), null) }
        show(lists.copy(others = staff))
        val list = compose.onNodeWithTag("teachers_list")

        list.performTouchInput { swipeUp(startY = height * 0.6f, endY = height * 0.2f) }
        compose.onNodeWithTag("teachers_search").assertDoesNotExist()

        list.performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.5f) }
        compose.onNodeWithTag("teachers_search").assertIsDisplayed()
    }

    @Test
    fun anEmptyFocusedSearchStillHidesOnScroll() {
        show(lists.copy(others = List(60) { TeacherRow("Teacher $it", listOf("Subject $it"), null) }))

        compose.onNodeWithTag("teachers_search").performClick()
        compose.onNodeWithTag("teachers_list").performTouchInput { swipeUp(startY = height * 0.6f, endY = height * 0.2f) }

        compose.onNodeWithTag("teachers_search").assertDoesNotExist()
    }

    @Test
    fun aQueryKeepsTheSearchOnScroll() {
        show(lists.copy(others = List(60) { TeacherRow("Teacher $it", listOf("Subject $it"), null) }))

        compose.onNodeWithTag("teachers_search").performTextInput("Teacher")
        compose.onNodeWithTag("teachers_list").performTouchInput { swipeUp(startY = height * 0.6f, endY = height * 0.2f) }

        compose.onNodeWithTag("teachers_search").assertIsDisplayed()
        compose.onNodeWithTag("teachers_search").performTextReplacement("Subject")
        compose.onNodeWithText("Teacher 0").assertIsDisplayed()
    }

    @Test
    fun anEmptySchoolListLeavesTheSectionOut() {
        show(lists.copy(others = emptyList()))

        compose.onNodeWithText(context.getString(R.string.teachers_yours)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.teachers_everyone)).assertDoesNotExist()
    }

    @Test
    fun nothingShowsBeforeTheFirstRead() {
        show(null)

        compose.onNodeWithText(context.getString(R.string.teachers_none)).assertDoesNotExist()
        compose.onNodeWithTag("teachers_search").assertDoesNotExist()
    }

    @Test
    fun anEmptyReadSaysThereAreNoTeachers() {
        show(TeacherLists(emptyList(), emptyList()))

        compose.onNodeWithText(context.getString(R.string.teachers_none)).assertIsDisplayed()
    }
}

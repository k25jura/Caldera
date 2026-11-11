package io.github.expressivevulcan.ui.grades

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GradeRowTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(grade: GradeEntity) {
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                GradeRow(grade, unread = false)
            }
        }
    }

    private fun grade(percent: String?, replaced: String? = null, comment: String? = null) = GradeEntity(
        id = 1,
        periodId = 1,
        subjectId = 1,
        subjectName = "Matematyka",
        content = "5",
        value = 5.0,
        weight = 1.0,
        columnName = "Sprawdzian",
        categoryName = null,
        comment = comment,
        teacherName = null,
        createdAt = null,
        replacedContent = replaced,
        percent = percent,
    )

    @Test
    fun aPercentShowsUnderTheGrade() {
        show(grade("87%"))

        compose.onNodeWithText(context.getString(R.string.grades_percent, "87%")).assertIsDisplayed()
    }

    @Test
    fun aPercentAndACorrectionBothShow() {
        show(grade("87%", replaced = "3"))

        compose.onNodeWithText(context.getString(R.string.grades_percent, "87%")).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.grades_was, "3")).assertIsDisplayed()
    }

    @Test
    fun aCommentHoldingOnlyThePercentIsNotRepeated() {
        show(grade("87%", comment = "87%"))

        compose.onAllNodesWithText("87%", substring = true).assertCountEquals(1)
    }

    @Test
    fun aCommentWithMoreThanThePercentStays() {
        show(grade("87%", comment = "Dobra praca"))

        compose.onNodeWithText("Dobra praca", substring = true).assertIsDisplayed()
    }

    @Test
    fun noPercentShowsNothingExtra() {
        show(grade(null))

        compose.onNodeWithText("%", substring = true).assertDoesNotExist()
    }
}

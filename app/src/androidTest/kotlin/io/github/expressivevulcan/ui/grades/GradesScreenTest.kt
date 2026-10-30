package io.github.expressivevulcan.ui.grades

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GradesScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun grade(id: Int) = GradeEntity(
        id = id,
        periodId = 1,
        subjectId = 1,
        subjectName = "Edukacja dla bezpieczeństwa i wychowanie do życia w rodzinie",
        content = "5+",
        value = 5.5,
        weight = 2.0,
        columnName = "Sprawdzian",
        categoryName = null,
        comment = null,
        teacherName = null,
        createdAt = null,
    )

    @Test
    fun aLongSubjectWithManyGradesStaysInsideItsRowAtLargeText() {
        val state = gradesUiState(List(6) { grade(it) })
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "pl") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
                    Box(Modifier.width(380.dp).testTag("page")) {
                        GradesScreen(state, PaddingValues(14.dp))
                    }
                }
            }
        }

        val hiddenChip = compose.onNodeWithText("+2").assertIsDisplayed().getBoundsInRoot()
        val page = compose.onNodeWithTag("page").getBoundsInRoot()

        assertTrue("Chips ran past the page", hiddenChip.right <= page.right)
    }
}

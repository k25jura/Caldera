package io.github.expressivevulcan.ui.grades

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTextExactly
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.data.db.BehaviourGradeEntity
import io.github.expressivevulcan.data.db.GradeEntity
import io.github.expressivevulcan.data.db.PeriodEntity
import io.github.expressivevulcan.data.db.TermSummaryEntity
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.home.HomeEvent
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        subjectName = LONG_NAME,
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
                        GradesScreen(state, null, {}, PaddingValues(14.dp), {})
                    }
                }
            }
        }

        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        // Unmerged, because the tappable row merges its children and would report its own width.
        val name = compose.onNodeWithText(LONG_NAME, useUnmergedTree = true).assertIsDisplayed().getBoundsInRoot()
        val moreChip = compose.onNode(hasTextExactly("+2").or(hasTextExactly("+3")).or(hasTextExactly("+4")), useUnmergedTree = true)
            .assertIsDisplayed()
            .getBoundsInRoot()

        assertTrue("Chips ran past the page", moreChip.right <= page.right)
        assertTrue("The subject name was crushed to ${name.width}", name.width >= MIN_NAME_WIDTH)
    }

    private val first = PeriodEntity(1, 1, true, null, null)
    private val second = PeriodEntity(2, 2, false, null, null)
    private var events = emptyList<HomeEvent>()
    private var current by mutableStateOf(gradesUiState(emptyList()))
    private var openKey by mutableStateOf<String?>(null)
    private var reveal by mutableIntStateOf(0)

    private fun text(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun show(state: GradesUiState, open: String? = null, autoReviewPreviews: Boolean = false) {
        current = state
        openKey = open
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                PageScaffold(rememberHazeState()) {
                    GradesScreen(
                        state = current,
                        openSubject = openKey,
                        onOpenSubject = { openKey = it },
                        revealRequest = reveal,
                        autoReviewPreviews = autoReviewPreviews,
                        contentPadding = PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp),
                        onEvent = {
                            events = events + it
                            // What the repository does with a mark, so the dots can be seen to hold.
                            if (it is HomeEvent.MarkGradesRead) {
                                markedRead = markedRead + it.ids
                                current = withRead(markedRead)
                            }
                        },
                    )
                }
            }
        }
    }

    private val today = LocalDate.of(2026, 10, 29)
    private var allGrades = emptyList<GradeEntity>()
    private var markedRead = emptySet<Int>()

    private fun withRead(read: Set<Int>) = gradesUiState(allGrades, read = read, today = today)

    private fun dated(id: Int, subject: String) =
        grade(id).copy(subjectName = subject, columnName = "Zadanie $id", createdAt = today)

    private fun behaviourRow(id: Int, content: String, name: String) =
        BehaviourGradeEntity(id, 1, content, name, null, null, today)

    @Test
    fun tappingASubjectExpandsItsGrades() {
        allGrades = listOf(dated(1, "Fizyka"))
        show(withRead(emptySet()))

        compose.onNodeWithText("Zadanie 1").assertDoesNotExist()
        compose.onNodeWithText("Fizyka").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Zadanie 1").assertIsDisplayed()

        compose.onNodeWithText("Fizyka").performClick()
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Zadanie 1").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theAverageShowsOnlyInTheOpenSubject() {
        allGrades = listOf(dated(1, "Fizyka"))
        show(withRead(emptySet()))
        val average = text(R.string.grades_term_average)

        compose.onNodeWithText(average, substring = true).assertDoesNotExist()
        compose.onNodeWithText("Fizyka").performClick()
        compose.waitForIdle()

        compose.onAllNodesWithText(average, substring = true).assertCountEquals(1)
    }

    @Test
    fun openingAnotherSubjectClosesTheFirst() {
        allGrades = listOf(dated(1, "Fizyka"), dated(2, "Historia"))
        show(withRead(emptySet()), open = "Fizyka")
        compose.onNodeWithText("Zadanie 1").assertIsDisplayed()

        compose.onNodeWithText("Historia").performClick()

        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Zadanie 1").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Zadanie 2").assertIsDisplayed()
    }

    @Test
    fun readingThePreviewMarksItsGradesWithoutOpeningTheSubject() {
        allGrades = listOf(dated(1, "Fizyka"), dated(2, "Fizyka"))
        show(withRead(emptySet()), autoReviewPreviews = true)

        compose.waitUntil(5_000) { markedRead == setOf(1, 2) }
        compose.onNodeWithText("Zadanie 1").assertDoesNotExist()
    }

    @Test
    fun expandingMarksItsGradesReadButKeepsTheirMarksForTheVisit() {
        allGrades = listOf(dated(1, "Fizyka"), dated(2, "Fizyka"))
        show(withRead(emptySet()))
        val dots = compose.onAllNodesWithTag(UNREAD_GRADE_TAG, useUnmergedTree = true)

        compose.onNodeWithText("Fizyka").performClick()
        compose.waitForIdle()

        val marked = events.filterIsInstance<HomeEvent.MarkGradesRead>().map { it.ids.toSet() }
        assertEquals(listOf(setOf(1, 2)), marked)
        assertEquals(emptySet<Int>(), current.subjects.single().unread)
        // Read, so no badge, but still showing which ones were new until the page is left.
        assertTrue(dots.fetchSemanticsNodes().size >= 2)
    }

    @Test
    fun gradesArrivingWhileASubjectStaysOpenAreMarkedReadAndShownAsNew() {
        allGrades = listOf(dated(1, "Fizyka"))
        show(withRead(emptySet()), open = "Fizyka")
        compose.waitForIdle()
        val dots = compose.onAllNodesWithTag(UNREAD_GRADE_TAG, useUnmergedTree = true)

        // A term switch back to the same subject name brings other grades.
        compose.runOnIdle {
            allGrades = listOf(dated(3, "Fizyka"), dated(4, "Fizyka"))
            current = withRead(markedRead)
        }
        compose.waitForIdle()

        assertEquals(listOf(setOf(1), setOf(3, 4)), events.filterIsInstance<HomeEvent.MarkGradesRead>().map { it.ids.toSet() })
        assertTrue(dots.fetchSemanticsNodes().size >= 2)
    }

    @Test
    fun behaviourRowShowsTotalAndExpands() {
        show(gradesUiState(emptyList(), behaviour = listOf(behaviourRow(1, "20p", "Pochwała"), behaviourRow(2, "10p", "Konkurs"))))

        val total = text(R.string.grades_behaviour_total).format(30)
        compose.onNodeWithText(total).assertIsDisplayed()
        compose.onNodeWithText("Pochwała").assertDoesNotExist()
        compose.onNodeWithText(total).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Pochwała").assertIsDisplayed()
        compose.onNodeWithText("Konkurs").assertIsDisplayed()
    }

    @Test
    fun openSubjectMissingFromTermShowsNothingOpen() {
        allGrades = listOf(dated(1, "Fizyka"))
        show(withRead(emptySet()), open = "Nieistniejący")

        compose.onNodeWithText("Fizyka").assertIsDisplayed()
        compose.onNodeWithText("Zadanie 1").assertDoesNotExist()
    }

    @Test
    fun expandingALastSubjectRevealsItsGrades() {
        allGrades = List(14) { dated(it + 1, "Przedmiot " + ('A' + it)) } + List(4) { dated(90 + it, "Zoologia") }
        show(withRead(emptySet()))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Zoologia"))
        compose.onNodeWithText("Zoologia").assertIsDisplayed()

        compose.onNodeWithText("Zoologia").performClick()

        // No scrolling from the test, so the list itself has to follow the expansion.
        compose.waitUntil(WAIT_MILLIS) {
            runCatching { compose.onNodeWithText("Zadanie 93").assertIsDisplayed() }.isSuccess
        }
    }

    @Test
    fun openSubjectArrivingLaterOpensAndScrolls() {
        allGrades = List(12) { dated(it + 1, "Przedmiot " + ('A' + it)) } + dated(99, "Zoologia")
        show(gradesUiState(emptyList()), open = "Zoologia")

        compose.onNodeWithText("Zoologia").assertDoesNotExist()
        compose.runOnIdle { current = withRead(emptySet()) }

        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Zadanie 99").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Zadanie 99").assertIsDisplayed()
    }

    @Test
    fun aRevealRequestLeavesTermResultsAndOpensTheSubject() {
        allGrades = listOf(dated(1, "Fizyka"))
        show(withRead(emptySet()))
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.grades_proposed)).assertIsDisplayed()

        // What the shell does when Today's grade is tapped.
        compose.runOnIdle {
            openKey = "Fizyka"
            reveal++
        }

        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Zadanie 1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Zadanie 1").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.grades_proposed)).assertDoesNotExist()
        assertEquals(listOf(setOf(1)), events.filterIsInstance<HomeEvent.MarkGradesRead>().map { it.ids.toSet() })
    }

    @Test
    fun aRevealRequestScrollsToASubjectThatIsAlreadyOpen() {
        allGrades = List(14) { dated(it + 1, "Przedmiot " + ('A' + it)) } + List(4) { dated(90 + it, "Zoologia") }
        show(withRead(emptySet()), open = "Zoologia")
        compose.waitUntil(WAIT_MILLIS) { compose.onAllNodesWithText("Zadanie 93").fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Przedmiot A"))
        compose.waitForIdle()
        compose.onNodeWithText("Zadanie 93").assertDoesNotExist()

        compose.runOnIdle { reveal++ }

        compose.waitUntil(WAIT_MILLIS) {
            runCatching { compose.onNodeWithText("Zoologia").assertIsDisplayed() }.isSuccess
        }
        assertEquals("Zoologia", openKey)
    }

    /**
     * Checked at rest and after a scroll that puts a row
     * part-way under it, because the scroll is when rows used to run right up to the switch.
     */
    @Test
    fun contentStartsBelowTheSwitchWithAGap() {
        allGrades = List(14) { dated(it + 1, "Przedmiot " + ('A' + it)) }
        show(withRead(emptySet()))
        val list = compose.onNode(hasScrollToNodeAction())

        fun gapUnderSwitch(): Float {
            val switch = compose.onNodeWithTag("view_switch").getBoundsInRoot()
            val rows = list.fetchSemanticsNode().children.map { it.boundsInRoot }.filter { it.height > 0f }
            assertTrue("No rows on show", rows.isNotEmpty())
            val firstTop = with(compose.density) { rows.minOf { it.top }.toDp() }
            return (firstTop - switch.bottom).value
        }

        val atRest = gapUnderSwitch()
        assertTrue("At rest the first row is $atRest dp under the switch", atRest >= TITLE_GAP.value - ROUNDING)

        val halfARow = with(compose.density) { HALF_A_ROW.toPx() }
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, halfARow) }
        compose.waitForIdle()
        // Without the scroll the check below would only repeat the one at rest.
        val offset = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        assertTrue("The list did not scroll", offset > 0f)

        // Rows stay laid out under the folded header and are only drawn from its edge down, so look at the pixels.
        val switch = compose.onNodeWithTag("view_switch").getBoundsInRoot()
        val image = compose.onRoot().captureToImage().toPixelMap()
        with(compose.density) {
            val x = image.width / 2
            val strip = (switch.bottom.roundToPx() + 2 until (switch.bottom + TITLE_GAP).roundToPx() - 2).map { image[x, it] }
            assertEquals("Something is drawn right under the switch", 1, strip.toSet().size)
            assertEquals("The gap is not the page's own colour", image[2, switch.bottom.roundToPx() + 4], strip.first())
        }
    }

    @Test
    fun theDropdownChangesTerm() {
        show(gradesUiState(listOf(grade(1)), listOf(first, second), first))

        compose.onNodeWithText(text(R.string.account_term_value).format(1)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.account_term_value).format(2)).performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.SelectTerm(2)), events)
    }

    @Test
    fun anEmptyTermKeepsTheDropdown() {
        show(gradesUiState(emptyList(), listOf(first, second), second))

        compose.onNodeWithText(text(R.string.account_term_value).format(2)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.grades_empty)).assertIsDisplayed()
    }

    @Test
    fun termResultsShowHeaderAndDashes() {
        val summary = TermSummaryEntity(1, 1, "Fizyka", 0, "5", null, null)
        show(gradesUiState(emptyList(), listOf(first), first, listOf(summary)))

        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.grades_subject)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.grades_proposed)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.grades_final)).assertIsDisplayed()
        compose.onNodeWithText("Fizyka").assertIsDisplayed()
        compose.onNodeWithText("5").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.grades_no_value)).assertIsDisplayed()
    }

    @Test
    fun twoSubjectsWithOneNameBothShowInTermResults() {
        val summaries = listOf(TermSummaryEntity(1, 1, "Fizyka", 0, "5", null, null), TermSummaryEntity(1, 2, "Fizyka", 1, "4", null, null))
        show(gradesUiState(emptyList(), listOf(first), first, summaries))

        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("4").assertIsDisplayed()
        compose.onNodeWithText("5").assertIsDisplayed()
    }

    @Test
    fun longSubjectWrapsAndKeepsGradeColumns() {
        val subject = "Wychowanie do życia w rodzinie i zajęcia dodatkowe z fizyki"
        val summary = TermSummaryEntity(1, 1, subject, 0, "5 [3-]", "5", null)
        val state = gradesUiState(emptyList(), listOf(first), first, listOf(summary))
        compose.setContent {
            ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
                    Box(Modifier.width(380.dp).testTag("page")) {
                        GradesScreen(state, null, {}, PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp), {})
                    }
                }
            }
        }
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        val page = compose.onNodeWithTag("page").getBoundsInRoot()
        val proposed = compose.onNodeWithText("5 [3-]", useUnmergedTree = true).assertIsDisplayed().getBoundsInRoot()
        val final = compose.onNodeWithText("5", useUnmergedTree = true).assertIsDisplayed().getBoundsInRoot()
        compose.onNodeWithText(subject, useUnmergedTree = true).assertIsDisplayed()
        assertTrue("Grades ran past the page", final.right <= page.right && proposed.right <= final.left)
        assertFalse("The proposed grade was cut off", overflows("5 [3-]"))
    }

    private fun overflows(text: String): Boolean {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single().hasVisualOverflow
    }

    private fun headersFit(language: String) {
        val base = InstrumentationRegistry.getInstrumentation().targetContext
        val localized = base.createConfigurationContext(
            Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) },
        )
        val summary = TermSummaryEntity(1, 1, "Fizyka", 0, "5", "5", null)
        val state = gradesUiState(emptyList(), listOf(first), first, listOf(summary))
        compose.setContent {
            CompositionLocalProvider(LocalContext provides localized) {
                ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = language) {
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.3f)) {
                        Box(Modifier.width(380.dp)) {
                            GradesScreen(state, null, {}, PaddingValues(top = 48.dp, start = 14.dp, end = 14.dp), {})
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()
        for (header in listOf(R.string.grades_subject, R.string.grades_proposed, R.string.grades_final)) {
            val label = localized.getString(header)
            compose.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
            assertFalse("$label overflows in $language", overflows(label))
            val height = compose.onNodeWithText(label, useUnmergedTree = true).getBoundsInRoot().height
            assertTrue("$label grew to $height in $language", height <= MAX_HEADER_HEIGHT)
        }
    }

    @Test
    fun englishHeadersFitTheirColumns() = headersFit("en")

    @Test
    fun polishHeadersFitTheirColumns() = headersFit("pl")

    @Test
    fun ukrainianHeadersFitTheirColumns() = headersFit("uk")

    @Test
    fun oneTermShowsAsText() {
        show(gradesUiState(listOf(grade(1)), listOf(first), first))

        compose.onNodeWithText(text(R.string.account_term_value).format(1)).performClick()
        compose.waitForIdle()

        compose.onAllNodesWithText(text(R.string.account_term_value).format(1)).assertCountEquals(1)
    }

    private companion object {
        const val LONG_NAME = "Edukacja dla bezpieczeństwa i wychowanie do życia w rodzinie"
        val MIN_NAME_WIDTH = 110.dp
        const val WAIT_MILLIS = 5_000L
        val MAX_HEADER_HEIGHT = 24.dp

        // The gap under the page title, which the switch is to match.
        val TITLE_GAP = 8.dp
        val HALF_A_ROW = 30.dp

        // Bounds land on whole pixels, which can take a fraction of a dp off the gap.
        const val ROUNDING = 0.5f
    }
}

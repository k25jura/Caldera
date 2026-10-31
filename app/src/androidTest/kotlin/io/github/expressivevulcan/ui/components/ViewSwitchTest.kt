package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.expressivevulcan.data.ThemeMode
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ViewSwitchTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(fontScale: Float = 1f, labels: List<String> = listOf("Grades", "Term results")) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                ExpressiveVulcanTheme(ThemeMode.Dark, wallpaperColors = false, languageTag = "en") {
                    var selected by mutableIntStateOf(0)
                    Column {
                        ViewSwitch(labels, selected, { selected = it }, Modifier.width(320.dp))
                        ViewSwitchContent(selected) { view ->
                            var taps by rememberSaveable { mutableStateOf(0) }
                            Text("view $view taps $taps", Modifier.then(Modifier))
                            Text("tap $view", Modifier.then(tapModifier { taps++ }))
                        }
                    }
                }
            }
        }
    }

    private fun tapModifier(onTap: () -> Unit): Modifier = Modifier.then(
        androidx.compose.foundation.layout.Modifier.clickableForTest(onTap),
    )

    @Test
    fun tappingAnOptionSelectsIt() {
        show()

        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("view_switch_1").assertIsSelected()
        compose.onNodeWithText("view 1 taps 0").assertExists()
    }

    @Test
    fun aViewKeepsItsStateAcrossASwitch() {
        show()

        compose.onNodeWithText("tap 0").performClick()
        compose.onNodeWithTag("view_switch_1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("view_switch_0").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("view 0 taps 1").assertExists()
    }

    @Test
    fun longLabelsStayOnOneLineAtLargeText() {
        show(fontScale = 1.3f, labels = listOf("Відвідування календар", "Результати семестру довгі"))
        compose.waitForIdle()

        val height = compose.onNodeWithTag("view_switch_0").fetchSemanticsNode().size.height
        val oneLine = compose.onNodeWithTag("view_switch_0").fetchSemanticsNode().layoutInfo.density.run { 60.dp.toPx() }
        assertEquals(true, height < oneLine)
    }
}

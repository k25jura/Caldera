package io.github.expressivevulcan.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/** The three kinds of test the school register tells apart, found from the type's name. */
enum class TestKind {
    Quiz,
    Test,
    ClassWork;

    companion object {
        fun of(type: String): TestKind? {
            val name = type.lowercase()
            return when {
                "kartk" in name -> Quiz
                "sprawdzian" in name -> Test
                "praca klasowa" in name -> ClassWork
                else -> null
            }
        }
    }
}

@Composable
@ReadOnlyComposable
fun testTypeColor(type: String): Color {
    val tokens = LocalAppTokens.current
    return when (TestKind.of(type)) {
        TestKind.Quiz -> tokens.testQuiz
        TestKind.Test -> tokens.testTest
        TestKind.ClassWork -> tokens.testClassWork
        null -> MaterialTheme.colorScheme.onSurface
    }
}

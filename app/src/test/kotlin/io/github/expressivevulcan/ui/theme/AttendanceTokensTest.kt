package io.github.expressivevulcan.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class AttendanceTokensTest {

    private fun colours(tokens: AppTokens) = listOf(
        tokens.attendancePresent,
        tokens.attendanceExcused,
        tokens.attendanceLate,
        tokens.attendanceExcusedLate,
    )

    @Test
    fun `light colours read on a row`() {
        val row = Color(0xFFE9E7EF)
        colours(appTokens(lightColorScheme(), darkTheme = false)).forEach { assertEquals(it, readableOn(it, row, Color.Black)) }
    }

    @Test
    fun `dark colours read on a row`() {
        val row = Color(0xFF292A2F)
        colours(appTokens(darkColorScheme(), darkTheme = true)).forEach { assertEquals(it, readableOn(it, row, Color.White)) }
    }
}

package io.github.expressivevulcan.ui.grades

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class ExpandedRowGapTest {

    @Test
    fun foldingARowNeverAsksForNegativePadding() {
        val spring = TargetBasedAnimation(
            animationSpec = MotionScheme.expressive().defaultSpatialSpec<Dp>(),
            typeConverter = Dp.VectorConverter,
            initialValue = 5.dp,
            targetValue = 0.dp,
        )
        val frames = 0L..spring.durationNanos step FRAME_NANOS

        val lowest = frames.minOf { rowGap(spring.getValueFromNanos(it)).value }

        assertTrue("The gap reached $lowest dp", lowest >= 0f)
    }

    private companion object {
        const val FRAME_NANOS = 1_000_000L
    }
}

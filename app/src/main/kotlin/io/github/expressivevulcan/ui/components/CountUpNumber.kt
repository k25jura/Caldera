package io.github.expressivevulcan.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle

/** Counts up to [value] on a spring when first shown, and springs to any new value after that. */
@Composable
fun CountUpNumber(
    value: Double,
    formatted: (Double) -> String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val shown = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(value) { shown.animateTo(value.toFloat(), spec) }
    Text(formatted(shown.value.toDouble()), style = style, modifier = modifier)
}

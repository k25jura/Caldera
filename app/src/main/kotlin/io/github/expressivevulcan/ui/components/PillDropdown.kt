package io.github.expressivevulcan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R

data class DropdownOption<T>(val value: T, val label: String)

private const val OPEN_ROTATION = 180f
private val PillMaxWidth = 150.dp

/** A row whose value sits in a small pill on the right and opens a [GlassMenu]. */
@Composable
fun <T> DropdownRow(
    title: String,
    selected: T,
    options: List<DropdownOption<T>>,
    onSelect: (T) -> Unit,
    position: RowPosition,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(Rect.Zero) }

    GroupRow(
        position = position,
        onClick = if (enabled) ({ open = true }) else null,
        indicator = RowIndicator.None,
        title = title,
        leading = icon?.let { { RowIcon(it) } },
        trailing = {
            ValuePill(
                value = options.firstOrNull { it.value == selected }?.label.orEmpty(),
                open = open,
                enabled = enabled,
                onOpenChange = { open = it },
                modifier = Modifier.onGloballyPositioned { anchor = it.boundsInRoot() },
            )
        },
        modifier = modifier,
    )
    GlassMenu(
        expanded = open,
        anchor = anchor,
        onDismiss = { open = false },
        items = options.map { option ->
            GlassMenuItem(option.label, selected = option.value == selected, onClick = { onSelect(option.value) })
        },
    )
}

/** Just the pill, for a value that doesn't sit in a row. */
@Composable
fun <T> PillDropdown(selected: T, options: List<DropdownOption<T>>, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(Rect.Zero) }

    ValuePill(
        value = options.firstOrNull { it.value == selected }?.label.orEmpty(),
        open = open,
        onOpenChange = { open = it },
        modifier = modifier
            .onGloballyPositioned { anchor = it.boundsInRoot() }
            .clickable(interactionSource = null, indication = null, role = Role.Button) { open = true },
    )
    GlassMenu(
        expanded = open,
        anchor = anchor,
        onDismiss = { open = false },
        items = options.map { option ->
            GlassMenuItem(option.label, selected = option.value == selected, onClick = { onSelect(option.value) })
        },
    )
}

@Composable
private fun ValuePill(
    value: String,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (open) OPEN_ROTATION else 0f, MaterialTheme.motionScheme.fastSpatialSpec())
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier
            .widthIn(max = PillMaxWidth)
            .clip(CircleShape)
            .background(scheme.surfaceContainerHighest)
            .semantics {
                if (!enabled) return@semantics
                if (open) {
                    collapse {
                        onOpenChange(false)
                        true
                    }
                } else {
                    expand {
                        onOpenChange(true)
                        true
                    }
                }
            }
            .padding(start = 13.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            painterResource(R.drawable.ic_expand_more),
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp).rotate(rotation),
        )
    }
}

package io.github.expressivevulcan.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import io.github.expressivevulcan.R

private val PromptShape = RoundedCornerShape(32.dp)

/**
 * Every question the app asks: one line and two buttons of the same size. A question that needs more than its
 * [title] to be understood needs a better title, so [content] is only for something to fill in.
 */
@Composable
internal fun Prompt(
    title: String,
    action: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    cancel: String = stringResource(R.string.action_cancel),
    enabled: Boolean = true,
    busy: Boolean = false,
    destructive: Boolean = false,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    BasicAlertDialog(onDismissRequest = { if (!busy) onCancel() }) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setWindowAnimations(R.style.PromptAnimation) }
        Surface(
            shape = PromptShape,
            color = colors.surfaceContainerHigh,
            modifier = Modifier.testTag("prompt"),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 16.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics { heading() },
                )
                if (content != null) {
                    Column(
                        modifier = Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(top = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        content = content,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 26.dp).height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val choice = Modifier.weight(1f).fillMaxHeight().heightIn(min = 54.dp)
                    PromptButton(cancel, onCancel, !busy,
                        ButtonDefaults.buttonColors(colors.surfaceContainerHighest, colors.onSurface), choice.testTag("prompt_cancel"))
                    PromptButton(action, onConfirm, enabled && !busy,
                        if (destructive) ButtonDefaults.buttonColors(colors.error, colors.onError) else ButtonDefaults.buttonColors(),
                        choice.testTag("prompt_confirm"))
                }
            }
        }
    }
}

@Composable
private fun PromptButton(label: String, onClick: () -> Unit, enabled: Boolean, colors: ButtonColors, modifier: Modifier) {
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = colors,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    ) { Text(label, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) }
}

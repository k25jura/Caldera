package io.github.expressivevulcan.ui.journal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R

/** The selection, composition and pending typing style live only as long as this editor. */
@Stable
internal class MessageEditor(initial: String) {
    var body by mutableStateOf(StyledBody.draft(initial))
        private set
    var value by mutableStateOf(TextFieldValue(body.text))
        private set
    var active by mutableIntStateOf(body.style(value.selection))
        private set

    companion object {
        // The text stays in the account's draft store. Only caret positions enter the saved state.
        fun saver(initial: String) = listSaver<MessageEditor, Int>(
            save = { listOf(it.value.selection.start, it.value.selection.end, it.active) },
            restore = { (start, end, formats) ->
                MessageEditor(initial).apply {
                    val length = body.text.length
                    value = value.copy(selection = TextRange(start.coerceIn(0, length), end.coerceIn(0, length)))
                    active = formats
                }
            },
        )
    }

    fun update(next: TextFieldValue, save: (String) -> Unit) {
        if (next.text != value.text) {
            body = body.edit(next.text, value.selection, next.selection, active)
            save(body.encode())
        } else if (next.selection != value.selection) {
            active = body.style(next.selection)
        }
        value = next
    }

    fun format(format: Emphasis, save: (String) -> Unit) {
        if (value.selection.collapsed) {
            active = active xor format.bit
        } else {
            body = body.toggle(value.selection, format)
            active = body.style(value.selection)
            save(body.encode())
        }
    }
}

@Composable
internal fun FormatBar(editor: MessageEditor, enabled: Boolean, save: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.journal_body), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(start = 4.dp))
        Emphasis.entries.forEach { format ->
            IconToggleButton(
                checked = editor.active and format.bit != 0,
                onCheckedChange = { editor.format(format, save) },
                enabled = enabled,
                colors = IconButtonDefaults.iconToggleButtonColors(
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Icon(painterResource(format.icon), stringResource(format.label), Modifier.size(22.dp))
            }
        }
    }
}

@Composable
internal fun MessageField(
    editor: MessageEditor,
    enabled: Boolean,
    modifier: Modifier,
    save: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val labels = Emphasis.entries.map { stringResource(it.label) }
    val transformation = remember(editor.body) {
        val text = editor.body.annotated()
        VisualTransformation { input ->
            TransformedText(if (input.text == text.text) text else input, OffsetMapping.Identity)
        }
    }
    BasicTextField(
        value = editor.value,
        onValueChange = { editor.update(it, save) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        visualTransformation = transformation,
        cursorBrush = SolidColor(colors.primary),
        enabled = enabled,
        modifier = modifier.testTag("message_body").clip(MaterialTheme.shapes.large)
            .background(colors.surfaceContainerHigh)
            .appendTextContextMenuComponents {
                if (enabled && !editor.value.selection.collapsed) {
                    separator()
                    Emphasis.entries.forEach { format ->
                        item(format, labels[format.ordinal], format.icon) {
                            editor.format(format, save)
                            close()
                        }
                    }
                }
            },
        decorationBox = { input ->
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                if (editor.value.text.isEmpty()) {
                    Text(stringResource(R.string.journal_body_hint), color = colors.onSurfaceVariant)
                }
                input()
            }
        },
    )
}

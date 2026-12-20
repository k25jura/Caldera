package io.github.expressivevulcan.ui.journal

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R

/** Keep both actions in reach when a translation or a list of recipients wraps. */
@Composable
internal fun JournalPrompt(
    @DrawableRes icon: Int,
    title: String,
    @StringRes action: Int,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    enabled: Boolean = true,
    busy: Boolean = false,
    destructive: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!busy) onCancel() },
        icon = { Icon(painterResource(icon), null, tint = if (destructive) colors.error else colors.primary) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
                    color = colors.onSurface, modifier = Modifier.padding(bottom = 4.dp))
                content()
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled && !busy,
                    colors = if (destructive) ButtonDefaults.buttonColors(colors.error, colors.onError)
                        else ButtonDefaults.buttonColors(),
                ) { Text(stringResource(action), textAlign = TextAlign.Center) }
                TextButton(onClick = onCancel, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.action_cancel), textAlign = TextAlign.Center)
                }
            }
        },
    )
}

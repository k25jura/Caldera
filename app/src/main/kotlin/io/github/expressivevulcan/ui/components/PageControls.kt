package io.github.expressivevulcan.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.expressivevulcan.R

/** Float above the calendars and use the same inset as the home page controls. */
@Composable
internal fun RefreshablePage(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        enabled = enabled,
        state = state,
        indicator = {
            PageOverlaySlot {
                PullToRefreshDefaults.LoadingIndicator(
                    state = state,
                    isRefreshing = refreshing,
                    modifier = Modifier.align(Alignment.TopCenter).zIndex(1f)
                        .statusBarsPadding().padding(top = 60.dp).testTag("refresh_indicator"),
                )
            }
        },
        modifier = Modifier.fillMaxSize(),
        content = content,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun EmptyState(text: String, @DrawableRes icon: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialShapes.Cookie12Sided.toShape()
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Box(Modifier.size(100.dp).background(colors.secondaryContainer, shape), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(44.dp), colors.onSecondaryContainer)
        }
        Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant)
    }
}

/** A single input target, including the 20dp inset before the magnifier. */
@Composable
internal fun GlassSearchField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    onClose: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val focus = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    GlassSurface(LocalPageOverlay.current.hazeState, CircleShape, modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val closeVisible = maxWidth >= 148.dp && (onClose != null || focused || value.isNotEmpty())
            val iconOnly = maxWidth < 116.dp && value.isEmpty()
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                modifier = fieldModifier.onFocusChanged { focused = it.hasFocus }.fillMaxWidth().heightIn(min = 56.dp)
                    .semantics { if (iconOnly) contentDescription = hint },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
                decorationBox = { input ->
                    val tint = colors.primary.copy(alpha = 0.045f)
                    if (iconOnly) {
                        Box(Modifier.fillMaxWidth().background(tint), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp), colors.onSurfaceVariant)
                            input()
                        }
                    } else Row(
                        Modifier.background(tint).padding(start = 20.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp), colors.onSurfaceVariant)
                        Box(Modifier.weight(1f).padding(start = 12.dp, end = 6.dp), contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) Text(hint, color = colors.onSurfaceVariant, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                            input()
                        }
                        if (closeVisible) {
                            IconButton({
                                if (onClose != null) onClose() else {
                                    if (value.isNotEmpty()) onChange("")
                                    focus.clearFocus()
                                }
                            }) {
                                Icon(painterResource(R.drawable.ic_close),
                                    stringResource(if (onClose != null) R.string.journal_close_search else R.string.journal_clear_search))
                            }
                        }
                    }
                },
            )
        }
    }
}

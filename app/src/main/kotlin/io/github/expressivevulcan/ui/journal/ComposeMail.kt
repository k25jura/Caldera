package io.github.expressivevulcan.ui.journal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.data.person
import io.github.expressivevulcan.ui.components.*
import io.github.expressivevulcan.ui.components.Prompt
import io.github.expressivevulcan.ui.components.pageSides

@Composable
internal fun ComposeMail(
    controller: JournalController,
    id: String,
    teacher: String?,
    onPick: () -> Unit,
    onBack: () -> Unit,
) {
    val account by controller.store.account.collectAsStateWithLifecycle(null)
    val directory = controller.directory()
    val draft = controller.draft?.takeIf { it.id == id }
    val sample = account?.isSample == true
    val noBox = account != null && !sample && account?.boxKey.isNullOrBlank()
    val busy = controller.sending
    val focus = LocalFocusManager.current
    var query by rememberSaveable(id) { mutableStateOf(teacher.orEmpty()) }
    var matched by rememberSaveable(id) { mutableStateOf(false) }
    var confirm by rememberSaveable(id) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(controller.completed) { if (controller.completed == id) onBack() }
    LaunchedEffect(id) { controller.restore(id) }
    LaunchedEffect(account?.boxKey, sample) {
        if (sample || account?.boxKey != null) controller.refresh(Shelf.Contacts)
    }
    LaunchedEffect(directory, teacher, draft?.id) {
        if (draft != null && !matched && !busy && teacher != null && query == teacher) {
            if (draft.people.isEmpty()) {
                directory.teacher(teacher)?.let { address ->
                    controller.update(id) { it.copy(people = listOf(address)) }
                    query = ""
                    matched = true
                }
            } else {
                matched = true
                query = ""
            }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { controller.flush(id) }
    DisposableEffect(id) { onDispose { controller.flush(id) } }
    BackHandler(busy) { }
    val editor = if (draft != null) {
        rememberSaveable(id, saver = MessageEditor.saver(draft.body)) { MessageEditor(draft.body) }
    } else null
    val ready = !busy && account != null && !noBox && draft != null && draft.people.isNotEmpty() &&
        draft.title.isNotBlank() && editor?.body?.text?.isNotBlank() == true && query.isBlank()
    val title = stringResource(R.string.journal_mail_new)
    SubPageScaffold(
        title, onBack, modifier = Modifier.imePadding(), bottomFade = false,
        header = {
            ComposeHeader(title, busy, ready, onBack, onDiscard = { confirm = true }, onSend = { confirm = false })
        },
    ) {
        if (draft != null && editor != null) {
            val padding = pageContentPadding()
            val density = LocalDensity.current
            var headerHeight by remember { mutableIntStateOf(0) }
            val changeBody: (String) -> Unit = { body -> controller.update(id) { it.copy(body = body) } }
            // The body occupies the remaining viewport. On short screens the form itself can
            // scroll too, so both a long recipient list and the keyboard leave editable space.
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)).padding(pageSides())) {
                val top = padding.calculateTopPadding()
                val height = maxHeight - top - with(density) { headerHeight.toDp() } - 16.dp
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = top, bottom = 16.dp)) {
                    Column(Modifier.onSizeChanged { headerHeight = it.height }) {
                        JournalInfo(if (sample) R.string.journal_preview_send else R.string.journal_draft_hint)
                        if (controller.draftError != 0) Hint(stringResource(controller.draftError), true)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        Caption(R.string.journal_to)
                        if (noBox) Hint(stringResource(R.string.journal_no_box), true)
                        RecipientField(
                            directory, draft.people, query, { query = it; matched = true },
                            onChange = { people ->
                                matched = true
                                controller.update(id) { it.copy(people = people) }
                            },
                            onPick = {
                                focus.clearFocus()
                                query = ""
                                matched = true
                                onPick()
                            },
                            enabled = !busy && !noBox,
                            loading = controller.loading[Shelf.Contacts] == true,
                            failed = controller.failed[Shelf.Contacts] == true,
                            onRetry = { controller.refresh(Shelf.Contacts) },
                        )
                        Caption(R.string.journal_subject)
                        ComposerField(draft.title, { subject -> controller.update(id) { it.copy(title = subject) } }, R.string.journal_subject_hint,
                            !busy, Modifier.fillMaxWidth().testTag("message_subject"))
                        FormatBar(editor, !busy, changeBody)
                    }
                    MessageField(editor, !busy, Modifier.fillMaxWidth().height(height.coerceAtLeast(168.dp)), changeBody)
                }
            }
        }
    }
    if (draft != null) confirm?.let { discard ->
        SendDialog(draft, discard, dismiss = { confirm = null }, enabled = discard || ready) {
            confirm = null
            focus.clearFocus()
            controller.finish(discard, sample)
        }
    }
}

@Composable
private fun ComposeHeader(
    title: String,
    busy: Boolean,
    ready: Boolean,
    back: () -> Unit,
    onDiscard: () -> Unit,
    onSend: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth / LocalDensity.current.fontScale < 334.dp
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(LocalPageOverlay.current.hazeState, CircleShape) {
                Row {
                    MailAction(R.drawable.ic_arrow_back, R.string.action_back, !busy, back)
                    MailAction(R.drawable.ic_delete, R.string.journal_discard, !busy, onDiscard)
                }
            }
            Text(title, Modifier.weight(1f).padding(horizontal = 8.dp).pageHeaderFade().testTag("page_title"),
                textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium,
                lineHeight = 19.sp, maxLines = if (compact) 2 else 1, overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp))
            if (compact) {
                GlassActionButton(onSend, Modifier.size(48.dp), enabled = ready, padding = PaddingValues(0.dp)) {
                    Icon(painterResource(R.drawable.ic_send), stringResource(R.string.journal_send))
                }
            } else {
                GlassActionButton(onSend, Modifier.heightIn(min = 48.dp), enabled = ready) {
                    Icon(painterResource(R.drawable.ic_send), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.journal_send))
                }
            }
        }
    }
}

@Composable
private fun Caption(label: Int) {
    Text(stringResource(label), Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun JournalInfo(label: Int) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(R.drawable.ic_info), null, Modifier.size(17.dp), color)
            Text(stringResource(label), Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.bodySmall, color = color, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SendDialog(draft: JournalEntry, discard: Boolean, dismiss: () -> Unit, enabled: Boolean, confirm: () -> Unit) {
    val first = draft.people.firstOrNull()?.person()?.name.orEmpty()
    val others = draft.people.size - 1
    Prompt(
        title = if (discard) stringResource(R.string.journal_discard_confirm)
            else stringResource(R.string.journal_send_confirm, if (others > 0) "$first +$others" else first),
        action = stringResource(if (discard) R.string.journal_discard_many else R.string.journal_send),
        enabled = enabled,
        destructive = discard,
        onCancel = dismiss,
        onConfirm = confirm,
    )
}

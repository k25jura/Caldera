package io.github.expressivevulcan.ui.journal

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.unit.sp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.hebe.MailAddress
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.shell.initialsOf
import io.github.expressivevulcan.ui.teachers.*

@Composable
internal fun JournalController.directory(): List<MailAddress> {
    val entries by remember(store) { store.entries(Shelf.Contacts) }.collectAsStateWithLifecycle(emptyList())
    return remember(entries) { entries.flatMap { it.people }.filter { it.key.isNotBlank() }.distinctBy { it.key } }
}

/** Keep the register's own-teachers grouping, but select real address book keys even for namesakes. */
internal fun recipientLists(teachers: TeacherLists?, contacts: List<MailAddress>): TeacherLists {
    val yours = teachers?.yours.orEmpty().associateBy { nameKey(it.name) }
    val others = teachers?.others.orEmpty().associateBy { nameKey(it.name) }
    val own = mutableListOf<TeacherRow>()
    val school = mutableListOf<TeacherRow>()
    for (address in contacts) {
        val key = nameKey(address.name.substringBefore(" (").substringBefore(" ["))
        val person = yours[key] ?: others[key]
        val detail = (person?.subjects.orEmpty() + listOfNotNull(address.group, person?.role)).distinct()
        val row = TeacherRow(address.name, detail, null, address.key)
        if (key in yours) own += row else school += row
    }
    return TeacherLists(own, school)
}

@Composable
internal fun RecipientPicker(controller: JournalController, id: String, teachers: TeacherLists?, onBack: () -> Unit) {
    LaunchedEffect(id) { controller.restore(id) }
    val draft = controller.draft?.takeIf { it.id == id }
    val directory = controller.directory()
    LaunchedEffect(Unit) { if (directory.isEmpty()) controller.refresh(Shelf.Contacts) }
    val lists = remember(teachers, directory) { recipientLists(teachers, directory) }
    TeachersScreen(
        lists = lists.takeUnless { draft == null || directory.isEmpty() && controller.loading[Shelf.Contacts] == true },
        onBack = onBack,
        existing = draft?.people.orEmpty().mapTo(mutableSetOf()) { it.key },
        onAdd = { ids ->
            if (draft != null) {
                val byKey = directory.associateBy { it.key }
                controller.update(id) { current ->
                    val all = (current.people + ids.mapNotNull(byKey::get)).distinctBy { it.key }
                    current.copy(people = all)
                }
                onBack()
            }
        },
    )
}

@Composable
internal fun RecipientField(
    directory: List<MailAddress>,
    chosen: List<MailAddress>,
    query: String,
    onQuery: (String) -> Unit,
    onChange: (List<MailAddress>) -> Unit,
    onPick: () -> Unit,
    enabled: Boolean,
    loading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val options = remember(directory, query, chosen) {
        if (query.isBlank()) emptyList() else {
            val words = nameKey(query).split(' ')
            val selected = chosen.mapTo(mutableSetOf()) { it.key }
            directory.filter { address ->
                val label = nameKey(address.name + " " + address.group.orEmpty())
                address.key !in selected && words.all { it in label }
            }
        }
    }
    val selectedList = rememberLazyListState()
    LaunchedEffect(chosen.size) {
        if (chosen.isNotEmpty()) selectedList.animateScrollToItem(chosen.lastIndex)
    }
    AnimatedVisibility(chosen.isNotEmpty(), enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(),
        exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut()) {
        LazyRow(state = selectedList, horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            items(chosen, key = { it.key }) { address ->
                InputChip(
                    selected = true,
                    onClick = { onChange(chosen - address) },
                    label = { Text(address.name) },
                    enabled = enabled,
                    modifier = Modifier.animateItem(),
                    shape = CircleShape,
                    trailingIcon = {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.journal_remove_recipient, address.name),
                            Modifier.size(18.dp))
                    },
                )
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ComposerField(query, onQuery, R.string.journal_recipient, enabled,
            modifier = Modifier.weight(1f).testTag("recipient_query"), search = true)
        FilledTonalIconButton(onPick, Modifier.size(54.dp), enabled = enabled) {
            Icon(painterResource(R.drawable.ic_person_add), stringResource(R.string.journal_pick_teachers))
        }
    }
    if (failed) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Hint(stringResource(R.string.journal_error), error = true) }
            IconButton(onRetry) { Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.action_refresh)) }
        }
    }
    AnimatedVisibility(
        visible = query.isNotBlank(),
        enter = expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Top) + fadeIn(motion.fastEffectsSpec()),
        exit = shrinkVertically(motion.fastSpatialSpec(), shrinkTowards = Alignment.Top) + fadeOut(motion.fastEffectsSpec()),
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 6.dp)
            .clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainer)
            .animateContentSize(motion.defaultSpatialSpec())) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (options.isEmpty() && query.isNotBlank() && !loading && !failed) {
                Text(stringResource(if (directory.isEmpty()) R.string.journal_no_address else R.string.journal_no_match), Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Stop only residual vertical motion, after the suggestion list has had its turn.
            val containScroll = remember { object : NestedScrollConnection {
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
                    Offset(0f, available.y)
                override suspend fun onPostFling(consumed: Velocity, available: Velocity) = Velocity(0f, available.y)
            } }
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 190.dp)
                .nestedScroll(containScroll).testTag("recipient_suggestions")) {
                items(options, key = { it.key }) { address ->
                    val add = stringResource(R.string.journal_add_recipient, address.name)
                    Row(
                        Modifier.animateItem().fillMaxWidth().clickable(enabled, onClickLabel = add) {
                            onChange(chosen + address)
                            onQuery("")
                        }.padding(horizontal = 14.dp, vertical = 10.dp).heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AccountAvatar(initialsOf(address.name), null, 36.dp, Modifier.clearAndSetSemantics {})
                        Column(Modifier.weight(1f)) {
                            Text(address.name, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                            address.group?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Icon(painterResource(R.drawable.ic_add), add, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ComposerField(
    value: String,
    change: (String) -> Unit,
    placeholder: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    search: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value, change, modifier = modifier, enabled = enabled, singleLine = true,
        placeholder = {
            Text(stringResource(placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 16.sp))
        },
        shape = if (search) CircleShape else MaterialTheme.shapes.large,
        leadingIcon = if (!search) null else ({
            Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(start = 10.dp).size(22.dp))
        }),
        trailingIcon = if (!search || value.isEmpty()) null else ({
            IconButton({ change("") }, Modifier.padding(end = 5.dp), enabled = enabled) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.journal_clear_search), Modifier.size(22.dp))
            }
        }),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceContainerHigh,
            unfocusedContainerColor = colors.surfaceContainerHigh,
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            disabledIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
        ),
    )
}

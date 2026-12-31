package io.github.expressivevulcan.ui.journal

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.db.JournalEntry
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.data.person
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.components.*
import io.github.expressivevulcan.ui.format.shortDate
import io.github.expressivevulcan.ui.format.shortDayMonth
import io.github.expressivevulcan.ui.shell.initialsOf
import java.time.LocalDate

@Composable
internal fun JournalEntry.subject() = when {
    withdrawn -> stringResource(R.string.journal_withdrawn)
    else -> title.ifBlank { stringResource(R.string.journal_no_subject) }
}

@Composable
internal fun JournalEntry.correspondent() = names().ifBlank { stringResource(R.string.journal_no_recipients) }

@Composable
internal fun MailRow(
    row: JournalEntry,
    position: RowPosition,
    unread: Boolean,
    starred: Boolean,
    picked: Boolean,
    selecting: Boolean,
    modifier: Modifier = Modifier,
    open: Boolean = false,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onStar: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val draft = row.shelf == Shelf.Drafts
    val subject = row.subject()
    val name = row.correspondent()
    val fill by animateColorAsState(
        when {
            picked -> colors.primaryContainer
            open -> colors.secondaryContainer
            unread -> lerp(colors.surfaceContainerHigh, colors.primary, .105f)
            else -> colors.surfaceContainerHigh
        }, motion.fastEffectsSpec(),
    )
    val ink = when {
        picked -> colors.onPrimaryContainer
        open -> colors.onSecondaryContainer
        else -> colors.onSurface
    }
    val quiet = if (picked) colors.onPrimaryContainer else colors.onSurfaceVariant
    val today = LocalDate.now()
    val stamp = when (val date = row.date) {
        null -> ""
        today -> row.time.take(5).ifEmpty { shortDayMonth(date) }
        else -> if (date.year == today.year) shortDayMonth(date) else shortDate(date)
    }
    val source = remember { MutableInteractionSource() }
    val select = stringResource(if (picked) R.string.journal_deselect else R.string.journal_select, subject)
    val state = if (unread) stringResource(R.string.journal_unread) else null
    Row(
        modifier.fillMaxWidth().pressScale(source).clip(rowShape(position)).background(fill)
            .combinedClickable(
                interactionSource = source, indication = null,
                onClick = if (selecting) onToggle else onOpen,
                onLongClickLabel = select, onLongClick = onToggle,
            )
            .semantics {
                if (selecting) selected = picked
                if (state != null) stateDescription = state
            }
            .padding(start = 10.dp, top = 11.dp, end = 12.dp, bottom = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionAvatar(row.people.firstOrNull()?.person()?.name.orEmpty(), picked, select, onToggle)
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = ink,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.attachments.isNotEmpty()) {
                    Icon(painterResource(R.drawable.ic_attach_file), null, Modifier.size(16.dp), quiet)
                    Spacer(Modifier.width(4.dp))
                }
                Text(subject, maxLines = 2, overflow = TextOverflow.Ellipsis, color = if (unread) ink else quiet,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
        Column(Modifier.widthIn(min = 40.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp)) {
            if (stamp.isNotEmpty()) Text(stamp, color = quiet, maxLines = 1,
                style = MaterialTheme.typography.labelMedium)
            if (!draft) {
                // Keep the row and date still as the avatars flip. The whole row selects in this mode.
                if (selecting) Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    Icon(painterResource(if (starred) R.drawable.ic_star_fill else R.drawable.ic_star),
                        null, Modifier.size(22.dp), quiet)
                } else StarButton(starred, onStar, Modifier.size(32.dp))
            }
        }
    }
}

@Composable
private fun SelectionAvatar(name: String, picked: Boolean, label: String, toggle: () -> Unit) {
    val angle by animateFloatAsState(if (picked) 180f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec())
    val back by remember { derivedStateOf { angle >= 90f } }
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).clip(CircleShape).testTag("mail_avatar")
            .toggleable(picked, role = Role.Checkbox, onValueChange = { toggle() })
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(42.dp).graphicsLayer {
                cameraDistance = 12f * density
                rotationY = if (angle >= 90f) angle - 180f else angle
            }.clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            if (back) {
                Box(Modifier.fillMaxSize().background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_check), null, tint = colors.onPrimary)
                }
            } else if (name.isBlank()) {
                Icon(painterResource(R.drawable.ic_drafts), null, tint = colors.primary)
            } else AccountAvatar(initialsOf(name), null, 42.dp)
        }
    }
}

@Composable
internal fun StarButton(starred: Boolean, change: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val scale by animateFloatAsState(if (starred) 1.12f else 1f, MaterialTheme.motionScheme.fastSpatialSpec())
    IconToggleButton(starred, change, modifier) {
        Icon(
            painterResource(if (starred) R.drawable.ic_star_fill else R.drawable.ic_star),
            stringResource(if (starred) R.string.journal_unstar else R.string.journal_star),
            Modifier.size(22.dp).graphicsLayer { scaleX = scale; scaleY = scale },
            tint = if (starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

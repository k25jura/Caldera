package io.github.expressivevulcan.ui.account

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.components.GlassMenu
import io.github.expressivevulcan.ui.components.GlassMenuItem
import io.github.expressivevulcan.ui.components.pressScale
import io.github.expressivevulcan.ui.shell.AccountChip

private val ActiveSize = 104.dp
private val OtherSize = 48.dp
private val BadgeSize = 36.dp

/**
 * The accounts at the top of the account page: the active one large, the others smaller, then a
 * plus. With one account only the large avatar and the plus show, and on sample data no plus.
 * The pencil on the large avatar shows only when [canEditPicture] is set, and removing only when [hasPicture].
 * The row scrolls sideways, so a handful of accounts at a large text size are never clipped; [fallbackLabel]
 * names the large avatar for sample data, which has no chip.
 */
@Composable
fun AccountRow(
    accounts: List<AccountChip>,
    activeId: String?,
    fallbackInitials: String,
    canAdd: Boolean,
    onSwitch: (String) -> Unit,
    onAdd: () -> Unit,
    canEditPicture: Boolean = false,
    hasPicture: Boolean = false,
    onChoosePicture: () -> Unit = {},
    onRemovePicture: () -> Unit = {},
    modifier: Modifier = Modifier,
    fallbackLabel: String? = null,
) {
    val motion = MaterialTheme.motionScheme
    // Active first, the rest in their stored order. Sample data has no row, so its initials stand in.
    val active = accounts.firstOrNull { it.id == activeId }
    val others = accounts.filter { it.id != activeId }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        modifier = modifier.animateContentSize(motion.defaultSpatialSpec()).horizontalScroll(rememberScrollState()),
    ) {
        ActiveAvatar(
            initials = active?.initials ?: fallbackInitials,
            label = active?.label ?: fallbackLabel,
            picturePath = active?.picturePath,
            canEdit = canEditPicture,
            hasPicture = hasPicture,
            onChoose = onChoosePicture,
            onRemove = onRemovePicture,
        )
        others.forEach { chip ->
            val source = remember { MutableInteractionSource() }
            AccountAvatar(
                initials = chip.initials,
                picturePath = chip.picturePath,
                size = OtherSize,
                modifier = Modifier
                    .pressScale(source)
                    .clip(CircleShape)
                    .semantics { contentDescription = chip.label }
                    .testTag("account_${chip.id}")
                    .clickable(source, null, role = Role.Button) { onSwitch(chip.id) },
            )
        }
        if (canAdd) {
            val source = remember { MutableInteractionSource() }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .pressScale(source)
                    .size(OtherSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .testTag("account_add")
                    .clickable(source, null, onClickLabel = stringResource(R.string.action_add_account), role = Role.Button, onClick = onAdd),
            ) {
                Icon(
                    painterResource(R.drawable.ic_add),
                    stringResource(R.string.action_add_account),
                    Modifier.size(24.dp),
                    MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

/** The large avatar. A pencil badge on it opens the menu for the picture, where the account has a row to keep it in. */
@Composable
private fun ActiveAvatar(
    initials: String,
    label: String?,
    picturePath: String?,
    canEdit: Boolean,
    hasPicture: Boolean,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var anchor by remember { mutableStateOf(Rect.Zero) }
    Box {
        AccountAvatar(
            initials,
            picturePath,
            ActiveSize,
            Modifier.testTag("account_active").then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        )
        if (canEdit) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(BadgeSize)
                    .onGloballyPositioned { anchor = it.boundsInRoot() }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .testTag("account_picture_edit")
                    .clickable(onClickLabel = stringResource(R.string.account_picture_edit), role = Role.Button) { open = true },
            ) {
                Icon(
                    painterResource(R.drawable.ic_edit),
                    stringResource(R.string.account_picture_edit),
                    Modifier.size(18.dp),
                    MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
    GlassMenu(
        expanded = open,
        anchor = anchor,
        onDismiss = { open = false },
        items = buildList {
            add(GlassMenuItem(stringResource(R.string.account_picture_choose), onClick = onChoose))
            if (hasPicture) add(GlassMenuItem(stringResource(R.string.account_picture_remove), onClick = onRemove))
        },
    )
}

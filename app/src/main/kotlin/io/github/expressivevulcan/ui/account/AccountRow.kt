package io.github.expressivevulcan.ui.account

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import io.github.expressivevulcan.ui.components.pressScale
import io.github.expressivevulcan.ui.shell.AccountChip

private val ActiveSize = 104.dp
private val OtherSize = 48.dp

/**
 * The accounts at the top of the account page: the active one large, the others smaller, then a
 * plus. With one account only the large avatar and the plus show, and on sample data no plus.
 */
@Composable
fun AccountRow(
    accounts: List<AccountChip>,
    activeId: String?,
    fallbackInitials: String,
    canAdd: Boolean,
    onSwitch: (String) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.motionScheme
    // Active first, the rest in their stored order. Sample data has no row, so its initials stand in.
    val active = accounts.firstOrNull { it.id == activeId }
    val others = accounts.filter { it.id != activeId }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        modifier = modifier.animateContentSize(motion.defaultSpatialSpec()),
    ) {
        AccountAvatar(active?.initials ?: fallbackInitials, active?.picturePath, ActiveSize, Modifier.testTag("account_active"))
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

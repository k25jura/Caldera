package io.github.expressivevulcan.ui.home

import io.github.expressivevulcan.data.db.SyncStatusEntity

enum class OpenSync { Now, IfDue, None }

/**
 * What to do when the app comes to the front. An account with no successful sync has nothing to
 * show at all, so it syncs whatever the setting says.
 */
fun openSync(syncOnOpen: Boolean, statuses: List<SyncStatusEntity>): OpenSync = when {
    statuses.none { it.lastSuccessAt != null } -> OpenSync.Now
    syncOnOpen -> OpenSync.IfDue
    else -> OpenSync.None
}

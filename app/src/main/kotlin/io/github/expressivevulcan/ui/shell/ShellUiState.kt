package io.github.expressivevulcan.ui.shell

import io.github.expressivevulcan.data.db.AccountEntity
import io.github.expressivevulcan.data.db.SyncDomain
import io.github.expressivevulcan.data.db.SyncFailure
import io.github.expressivevulcan.data.db.SyncStatusEntity
import io.github.expressivevulcan.data.registry.StoredAccount
import java.time.Instant

data class ShellUiState(
    val pupilName: String,
    val initials: String,
    val subtitle: String?,
    val isSample: Boolean,
    val isSyncing: Boolean,
    val lastSyncedAt: Instant?,
    val failure: SyncFailure?,
    val failureDetail: String?,
    val pupilNumber: Int? = null,
    val accounts: List<AccountChip> = emptyList(),
    val activeAccountId: String? = null,
    val isParent: Boolean? = null,
    val classDisplay: String? = null,
    val schoolName: String? = null,
    val school: SchoolDetails = SchoolDetails(),
) {
    private val firstName get() = pupilName.trim().split(Regex("\\s+")).first()

    /** "Pupil, 3A" or "Parent of Jan, 3A". With the role unknown, only the class. */
    fun roleLine(pupil: String, parentOf: (String) -> String): String? {
        val role = when (isParent) {
            null -> null
            true -> parentOf(firstName)
            false -> pupil
        }
        return listOfNotNull(role, classDisplay).joinToString(", ").ifEmpty { null }
    }
}

/** What the account page shows of the school. [hasInfo] says the school information page has rows. */
data class SchoolDetails(
    val name: String? = null,
    val address: String? = null,
    val patron: String? = null,
    val nameWithPatron: String? = null,
    val hasInfo: Boolean = false,
)

private fun String?.known() = this?.takeIf { it.isNotBlank() }

/**
 * "SP nr 5 im. Jana Pawła II": the name and patron on one line. A name that already holds the patron
 * stays as it is, and a patron that starts with "im." gets no second one.
 */
fun nameWithPatron(name: String?, patron: String?): String? {
    val school = name.known() ?: return null
    val honoured = patron.known() ?: return school
    if (school.contains(honoured, ignoreCase = true)) return school
    return if (honoured.startsWith("im.", ignoreCase = true)) "$school $honoured" else "$school im. $honoured"
}

/** The constituent unit's words win over the school's, and nothing the server left blank is shown. */
fun schoolDetails(account: AccountEntity, hasInfo: Boolean): SchoolDetails {
    val name = account.constituentName.known() ?: account.schoolName.known()
    val patron = (account.constituentPatron.known() ?: account.schoolPatron.known())
        // Many names already read "im. Jana Pawła II", so the patron row would only repeat them.
        ?.takeUnless { name?.contains(it, ignoreCase = true) == true }
    return SchoolDetails(
        name = name,
        address = account.constituentAddress.known() ?: account.schoolAddress.known(),
        patron = patron,
        nameWithPatron = nameWithPatron(name, account.constituentPatron.known() ?: account.schoolPatron.known()),
        hasInfo = hasInfo,
    )
}

/** One stored account as the switcher shows it. [picturePath] is unused until pictures can be chosen. */
data class AccountChip(val id: String, val initials: String, val picturePath: String?, val label: String)

// Most urgent first: what the pupil must act on outranks what will pass by itself.
private val FAILURE_PRIORITY = listOf(
    SyncFailure.DeviceNotPaired,
    SyncFailure.AppUnsupported,
    SyncFailure.BadResponse,
    SyncFailure.Rejected,
    SyncFailure.ServerBusy,
    SyncFailure.Network,
)

// Only these have screens, so a failure elsewhere must not put a banner over tabs that work.
private val SHOWN_DOMAINS = setOf(
    SyncDomain.Grades,
    SyncDomain.TermGrades,
    SyncDomain.Behaviour,
    SyncDomain.Timetable,
    SyncDomain.Attendance,
    SyncDomain.AttendanceStats,
    SyncDomain.Exams,
    SyncDomain.LuckyNumber,
)

fun shellUiState(
    account: AccountEntity,
    statuses: List<SyncStatusEntity>,
    isSyncing: Boolean,
    stored: List<StoredAccount> = emptyList(),
    activeId: String? = null,
    hasSchoolInfo: Boolean = false,
): ShellUiState {
    val shown = statuses.filter { it.domain in SHOWN_DOMAINS }
    val worst = shown.filter { it.failure != null }.minByOrNull { FAILURE_PRIORITY.indexOf(it.failure) }
    return ShellUiState(
        pupilName = account.pupilName,
        initials = initialsOf(account.pupilName),
        subtitle = listOfNotNull(account.classDisplay, account.schoolName).joinToString(" · ").ifEmpty { null },
        isSample = account.isSample,
        isSyncing = isSyncing,
        pupilNumber = account.pupilNumber,
        lastSyncedAt = oldestSync(shown),
        failure = worst?.failure,
        failureDetail = worst?.failureDetail,
        classDisplay = account.classDisplay,
        schoolName = account.schoolName,
        school = schoolDetails(account, hasSchoolInfo),
    ).withAccounts(stored, activeId)
}

/** The switcher's accounts, and the role of the active one, which only the registry knows. */
fun ShellUiState.withAccounts(stored: List<StoredAccount>, activeId: String?) = copy(
    accounts = stored.map { AccountChip(it.id, initialsOf(it.pupilName), it.picturePath, it.pupilName) },
    activeAccountId = activeId,
    isParent = stored.firstOrNull { it.id == activeId }?.isParent,
)

internal fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when (parts.size) {
        0 -> "?"
        1 -> parts[0].take(1)
        else -> parts.first().take(1) + parts.last().take(1)
    }
}

/** The oldest domain, so a label reading "updated 08:00" is true of everything on screen. */
private fun oldestSync(statuses: List<SyncStatusEntity>): Instant? {
    if (statuses.isEmpty() || statuses.any { it.lastSuccessAt == null }) return null
    return statuses.mapNotNull { it.lastSuccessAt }.min()
}

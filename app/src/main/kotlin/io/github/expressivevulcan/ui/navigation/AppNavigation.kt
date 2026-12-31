package io.github.expressivevulcan.ui.navigation

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.NavDisplay
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.R
import io.github.expressivevulcan.data.ChangeKind
import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.data.db.Shelf
import io.github.expressivevulcan.notifications.OpenRequest
import io.github.expressivevulcan.ui.AppDestination
import io.github.expressivevulcan.ui.AppViewModel
import io.github.expressivevulcan.ui.account.AccountScreen
import io.github.expressivevulcan.ui.account.CROP_PREVIEW_SIDE
import io.github.expressivevulcan.ui.account.CropImage
import io.github.expressivevulcan.ui.account.CropScreen
import io.github.expressivevulcan.ui.account.SchoolInfoScreen
import io.github.expressivevulcan.ui.components.isWide
import io.github.expressivevulcan.ui.home.HomeEvent
import io.github.expressivevulcan.ui.home.HomeShell
import io.github.expressivevulcan.ui.home.HomeUiState
import io.github.expressivevulcan.ui.home.HomeViewModel
import io.github.expressivevulcan.ui.journal.*
import io.github.expressivevulcan.ui.journal.SchoolPage
import io.github.expressivevulcan.ui.pairing.PairingEvent
import io.github.expressivevulcan.ui.pairing.PairingScreen
import io.github.expressivevulcan.ui.pairing.PairingViewModel
import io.github.expressivevulcan.ui.settings.AboutScreen
import io.github.expressivevulcan.ui.settings.AppearanceSettings
import io.github.expressivevulcan.ui.settings.NotificationsSettings
import io.github.expressivevulcan.ui.settings.SettingsEvent
import io.github.expressivevulcan.ui.settings.SettingsHome
import io.github.expressivevulcan.ui.settings.SettingsUiState
import io.github.expressivevulcan.ui.settings.SettingsViewModel
import io.github.expressivevulcan.ui.teachers.TeachersScreen
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.GestureTimeline
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import io.github.expressivevulcan.updates.UpdateAnnouncement
import io.github.expressivevulcan.updates.UpdatesScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

/** How far the page underneath drifts, as a fraction of the width, and how small a swiped page gets. */
private const val UNDER_SHIFT = 0.25f
private const val GESTURE_SCALE = 0.93f
private const val GESTURE_UNDER_SHIFT = 0.35f

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Pairing : Route

    @Serializable
    data object Home : Route

    @Serializable
    data object Account : Route

    @Serializable
    data object Updates : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object SettingsAppearance : Route

    @Serializable
    data object SettingsNotifications : Route

    @Serializable
    data object About : Route

    @Serializable
    data object SchoolInfo : Route

    @Serializable
    data object Teachers : Route

    @Serializable
    data object Mail : Route

    @Serializable
    data class Write(val id: String, val teacher: String? = null) : Route

    @Serializable
    data class Letter(val shelf: String, val id: String) : Route

    @Serializable
    data class Recipients(val id: String) : Route

    @Serializable
    data object School : Route

    @Serializable
    data class Bulletin(val page: String) : Route

    @Serializable
    data object AddAccount : Route

    /** The photo just chosen as [accountId]'s picture, as the picker's Uri in text. */
    @Serializable
    data class CropPicture(val accountId: String, val uri: String) : Route
}

/**
 * Pairing replaces everything when no pupil is stored, and the stack takes over once one is.
 * [onReady] fires when there is something to show: the pairing form, or Home with its first data.
 */
@Composable
fun AppNavigation(
    container: AppContainer,
    modifier: Modifier = Modifier,
    onReady: () -> Unit = {},
    openRequest: OpenRequest? = null,
    onOpened: () -> Unit = {},
    openUpdates: Boolean = false,
    onUpdatesOpened: () -> Unit = {},
    markAllReadInToolbar: Boolean = false,
) {
    val appViewModel: AppViewModel = viewModel(
        factory = viewModelFactory { initializer { AppViewModel(container.accounts, container.accountsReady) } },
    )
    val destination by appViewModel.destination.collectAsStateWithLifecycle()
    val activeId by appViewModel.activeAccountId.collectAsStateWithLifecycle()

    AnimatedContent(
        targetState = destination,
        modifier = Modifier.fillMaxSize().background(LocalAppTokens.current.pageBackground),
        transitionSpec = { sequentialPageFade() },
        label = "signed-in destination",
    ) { shown ->
        when (shown) {
            AppDestination.Loading -> Unit
            AppDestination.Pairing -> {
                LaunchedEffect(Unit) { onReady() }
                PairingStack(container, appViewModel.pairingVisits, modifier, openUpdates && destination == shown, onUpdatesOpened)
            }
            AppDestination.Home -> SignedInStack(container, appViewModel.homeVisits, activeId, onReady, openRequest, onOpened,
                modifier, openUpdates && destination == shown, onUpdatesOpened, markAllReadInToolbar)
        }
    }
}

private fun androidx.compose.animation.AnimatedContentTransitionScope<*>.sequentialPageFade() =
    (fadeIn(tween(160, delayMillis = 130)) togetherWith fadeOut(tween(130))).using(SizeTransform(clip = false))

@Composable
private fun PairingStack(container: AppContainer, visit: Int, modifier: Modifier, openUpdates: Boolean, onUpdatesOpened: () -> Unit) {
    val backStack = rememberNavBackStack(Route.Pairing)
    UpdateRoute(container, backStack, openUpdates, onUpdatesOpened)
    PageStack(backStack, modifier, entryProvider {
        entry<Route.Pairing> { PairingPage(container, key = "pairing-$visit", adding = false) }
        entry<Route.Updates> { UpdatesScreen(container, onBack = { backStack.popIfNotRoot() }) }
    })
}

@Composable
private fun UpdateRoute(container: AppContainer, backStack: MutableList<NavKey>, requested: Boolean, handled: () -> Unit) {
    LaunchedEffect(requested) {
        if (requested) {
            backStack.pushIfNew(Route.Updates)
            handled()
        }
    }
    UpdateAnnouncement(container, suppressed = requested || backStack.lastOrNull() == Route.Updates) {
        backStack.pushIfNew(Route.Updates)
    }
}

/**
 * The ViewModel lives in the activity's store and outlasts this page, so leaving is what cancels
 * the chooser's session, and a rotation is not leaving.
 */
@Composable
private fun PairingPage(
    container: AppContainer,
    key: String,
    adding: Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val pairing: PairingViewModel = viewModel(
        key = key,
        factory = viewModelFactory {
            initializer { PairingViewModel(container.accounts, adding, container.applicationScope) }
        },
    )
    val state by pairing.state.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    LaunchedEffect(pairing) { pairing.onEvent(PairingEvent.OfferOtherPupils) }
    DisposableEffect(pairing) {
        onDispose {
            if (activity?.isChangingConfigurations != true) pairing.onEvent(PairingEvent.Cancel)
        }
    }
    PairingScreen(state, pairing::onEvent, modifier, onBack)
}

@Composable
private fun SignedInStack(
    container: AppContainer,
    visit: Int,
    activeId: String?,
    onReady: () -> Unit,
    openRequest: OpenRequest?,
    onOpened: () -> Unit,
    modifier: Modifier = Modifier,
    openUpdates: Boolean,
    onUpdatesOpened: () -> Unit,
    markAllReadInToolbar: Boolean,
) {
    val snapshot = container.accounts.activeAccount
    val home: HomeViewModel = viewModel(
        key = "home-$visit-${snapshot.id}",
        factory = viewModelFactory {
            initializer {
                HomeViewModel(container, snapshot.repository)
            }
        },
    )
    val state by home.state.collectAsStateWithLifecycle()
    val journal = home.journal
    val unreadMail by journal.unread.collectAsStateWithLifecycle(0)
    val flags by journal.flags.collectAsStateWithLifecycle()
    val noticeContext = LocalContext.current
    LaunchedEffect(journal, journal.notice) {
        if (journal.notice != 0) {
            Toast.makeText(noticeContext, journal.notice, Toast.LENGTH_LONG).show()
            journal.notice = 0
        }
    }
    val backStack = rememberNavBackStack(Route.Home)
    val wide = isWide()
    // What is open beside a list, for the list to mark.
    val beside = backStack.lastOrNull().takeIf { wide }
    if (state?.shell?.isParent == true) JustifyDialog(journal)
    UpdateRoute(container, backStack, openUpdates, onUpdatesOpened)
    var lastState by remember { mutableStateOf<HomeUiState?>(null) }
    val loaded = state?.takeIf { it.shell.activeAccountId == activeId }
    val shown = loaded ?: lastState
    SideEffect { if (loaded != null) lastState = loaded }
    val snackbar = remember { SnackbarHostState() }
    var previousAccount by remember { mutableStateOf<String?>(null) }
    val resources = androidx.compose.ui.platform.LocalResources.current

    LaunchedEffect(loaded?.shell?.activeAccountId) {
        val account = loaded?.shell ?: return@LaunchedEffect
        val previous = previousAccount
        previousAccount = account.activeAccountId
        if (previous != null && previous != account.activeAccountId && backStack.lastOrNull() != Route.Account) {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(resources.getString(R.string.account_switched, account.pupilName))
        }
    }

    LaunchedEffect(state != null) {
        if (state != null) onReady()
    }

    // Runs again for each new account, which is what gives a switch its own syncOnOpen.
    LifecycleStartEffect(home) {
        home.onAppOpened()
        onStopOrDispose { }
    }

    // A new active account is the only way an add ends, and it has nothing left to show. A
    // recreated activity sees the current id first, so only a real change gets past the drop.
    LaunchedEffect(Unit) {
        container.accounts.activeAccountId.drop(1).collect { backStack.remove(Route.AddAccount) }
    }

    // Held back until its account is showing, or the page about to go would use it up.
    val openTab = openRequest?.takeIf { it.accountId == activeId }?.tab
    val openSubject = openRequest?.takeIf { it.accountId == activeId }?.subject
    val openPage = openRequest?.takeIf { it.accountId == activeId }?.let { request ->
        when (request.page) {
            ChangeKind.Mail -> Route.Mail
            ChangeKind.Homework -> Route.Bulletin(SchoolPage.Homework.name)
            ChangeKind.Meetings -> Route.Bulletin(SchoolPage.Meetings.name)
            ChangeKind.Announcements -> Route.Bulletin(SchoolPage.Announcements.name)
            else -> Route.SchoolInfo.takeIf { request.schoolInfo }
        }
    }
    LaunchedEffect(openTab, openPage) {
        if (openPage != null) {
            if (backStack.lastOrNull() != openPage) {
                while (backStack.size > 1) backStack.popIfNotRoot()
                backStack.pushIfNew(openPage)
            }
            onOpened()
        } else if (openTab != null) {
            while (backStack.size > 1) backStack.popIfNotRoot()
        }
    }

    Box(Modifier.fillMaxSize()) {
        PageStack(backStack, modifier, entryProvider {
            entry<Route.Home> {
                AnimatedContent(
                    targetState = shown,
                    contentKey = { it?.shell?.activeAccountId ?: if (it == null) "loading" else "sample" },
                    transitionSpec = { sequentialPageFade() },
                    label = "active account",
                ) { frame ->
                  frame?.let { HomeShell(
                        state = it,
                        onEvent = { event ->
                            if (it.shell.activeAccountId == container.accounts.activeAccount.id) home.onEvent(event)
                        },
                        onOpenAccount = { backStack.pushIfNew(Route.Account) },
                        onAddAccount = { backStack.pushIfNew(Route.AddAccount) },
                        onOpenSettings = { backStack.pushIfNew(Route.Settings) },
                        onOpenMail = { backStack.pushIfNew(Route.Mail) },
                        onHomework = { backStack.pushIfNew(Route.Bulletin(SchoolPage.Homework.name)) },
                        onSchool = { backStack.pushIfNew(Route.School) },
                        mailUnread = unreadMail,
                        requested = flags,
                        onJustify = if (it.shell.isParent == true) ({ row ->
                            journal.requestFailed = false
                            journal.request = row
                        }) else null,
                        onOpenTeachers = { backStack.pushIfNew(Route.Teachers) },
                        onOpenSchoolInfo = { backStack.pushIfNew(Route.SchoolInfo) },
                        openTab = openTab.takeIf { frame.shell.activeAccountId == activeId },
                        openSubjectRequest = openSubject,
                        onTabOpened = onOpened,
                        markAllReadInToolbar = markAllReadInToolbar,
                        reviewVisibleItems = backStack.lastOrNull() == Route.Home && frame.shell.activeAccountId == activeId,
                    ) }
                }
            }
            entry<Route.Account> {
                shown?.let {
                    AccountScreen(
                        state = it,
                        deviceModel = Build.MODEL,
                        onEvent = { event ->
                            if (it.shell.activeAccountId == container.accounts.activeAccount.id) home.onEvent(event)
                        },
                        onOpenSettings = { backStack.pushIfNew(Route.Settings) },
                        onOpenAbout = { backStack.pushIfNew(Route.About) },
                        onOpenUpdates = { backStack.pushIfNew(Route.Updates) },
                        onAddAccount = { backStack.pushIfNew(Route.AddAccount) },
                        onBack = { backStack.popIfNotRoot() },
                        pictureFailures = home.pictureFailures,
                        onCropPicture = { id, uri -> backStack.pushIfNew(Route.CropPicture(id, uri)) },
                    )
                }
            }
            entry<Route.Settings>(metadata = listPane(PaneHint(R.string.pane_pick_section, R.drawable.ic_tune))) {
                val (settingsState, onSettingsEvent) = settingsViewModel(container)
                SettingsHome(settingsState, onSettingsEvent, onOpen = { backStack.openBeside(Route.Settings, it, wide) },
                    onBack = { backStack.closeList(Route.Settings) }, open = beside as? Route)
            }
            entry<Route.SettingsAppearance>(metadata = detailPane()) {
                val (settingsState, onSettingsEvent) = settingsViewModel(container)
                AppearanceSettings(settingsState, onSettingsEvent, onBack = { backStack.popIfNotRoot() })
            }
            entry<Route.SettingsNotifications>(metadata = detailPane()) {
                val (settingsState, onSettingsEvent) = settingsViewModel(container)
                NotificationsSettings(
                    settingsState,
                    onSettingsEvent,
                    onBack = { backStack.popIfNotRoot() },
                    accounts = container.accounts.accounts.collectAsStateWithLifecycle(emptyList()).value,
                    activeAccountId = activeId,
                )
            }
            entry<Route.About> {
                AboutScreen(onBack = { backStack.popIfNotRoot() })
            }
            entry<Route.Updates> {
                UpdatesScreen(container, onBack = { backStack.popIfNotRoot() })
            }
            entry<Route.SchoolInfo> {
                state?.let {
                    SchoolInfoScreen(it.schoolInfo, onBack = { backStack.popIfNotRoot() }, unread = it.updates.schoolInfo,
                        onReview = { key -> home.onEvent(HomeEvent.MarkUpdatesRead(listOf(key))) })
                }
            }
            entry<Route.Teachers> {
                TeachersScreen(home.teachers.collectAsStateWithLifecycle().value, onBack = { backStack.popIfNotRoot() },
                    onMail = { teacher ->
                        if (backStack.lastOrNull() == Route.Teachers) backStack.pushIfNew(Route.Write(journal.begin(), teacher))
                    })
            }
            entry<Route.School>(metadata = listPane(PaneHint(R.string.pane_pick_section, R.drawable.ic_school))) {
                SchoolScreen({ backStack.openBeside(Route.School, Route.Bulletin(it.name), wide) }, { backStack.closeList(Route.School) },
                    open = (beside as? Route.Bulletin)?.page)
            }
            entry<Route.Bulletin>(metadata = detailPane()) { route ->
                BulletinScreen(SchoolPage.valueOf(route.page), journal, state?.grades?.behaviour?.rows.orEmpty(),
                    state?.updates?.behaviour.orEmpty(), { home.onEvent(HomeEvent.MarkUpdatesRead(listOf(it))) },
                    { backStack.popIfNotRoot() })
            }
            entry<Route.Mail>(metadata = listPane(PaneHint(R.string.pane_pick_message, R.drawable.ic_mail))) {
                MailScreen(journal,
                    onCompose = { if (backStack.lastOrNull() == Route.Mail || beside is Route.Letter) backStack.pushIfNew(Route.Write(journal.begin(it))) },
                    onRead = { backStack.openBeside(Route.Mail, Route.Letter(it.shelf.name, it.id), wide) },
                    onBack = { backStack.closeList(Route.Mail) },
                    open = (beside as? Route.Letter)?.id)
            }
            entry<Route.Letter>(metadata = detailPane()) { route ->
                ReadMail(journal, Shelf.valueOf(route.shelf), route.id, onCompose = { message, forward ->
                    if (backStack.lastOrNull() == route) backStack.pushIfNew(Route.Write(journal.begin(message, forward)))
                }) {
                    if (backStack.lastOrNull() == route) backStack.popIfNotRoot()
                }
            }
            entry<Route.Recipients> { route ->
                RecipientPicker(journal, route.id, home.teachers.collectAsStateWithLifecycle().value) {
                    if (backStack.lastOrNull() == route) backStack.popIfNotRoot()
                }
            }
            entry<Route.Write> { route ->
                ComposeMail(journal, route.id, route.teacher,
                    onPick = { if (backStack.lastOrNull() == route) backStack.pushIfNew(Route.Recipients(route.id)) }) {
                    if (backStack.lastOrNull() == route) backStack.popIfNotRoot()
                }
            }
            entry<Route.CropPicture> { route ->
                CropPage(
                    container,
                    route,
                    // Removing the route answers once, so a second tap while the page leaves does nothing.
                    onSave = { frame -> if (backStack.remove(route)) home.onEvent(route.saved(frame)) },
                    onCancel = { backStack.remove(route) },
                )
            }
            entry<Route.AddAccount> {
                PairingPage(container, key = "add-account", adding = true, onBack = { backStack.popIfNotRoot() })
            }
        })
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 82.dp)) {
            AccountSwitchNotice(it.visuals.message)
        }
    }
}

@Composable
private fun PageStack(backStack: MutableList<NavKey>, modifier: Modifier, entries: (NavKey) -> NavEntry<NavKey>) {
    val stackMotion = remember { StackMotion() }
    val wide = isWide()
    val sideBySide = remember(wide, stackMotion) { listOf(ListDetailStrategy<NavKey>(wide, stackMotion), SinglePaneSceneStrategy()) }
    BackGate {
        NavDisplay(
            backStack = backStack,
            modifier = modifier.fillMaxSize().clipToBounds().background(LocalAppTokens.current.pageBackground),
            onBack = { backStack.popIfNotRoot() },
            sceneStrategies = sideBySide,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberLeavingPageDecorator(stackMotion)),
            // Pages are opaque and never fade while they move, so the one on top always covers the one
            // below. A new page slides over the whole width; the old one drifts back and dims beneath it.
            transitionSpec = {
                stackMotion.push()
                slideInHorizontally(AppSpring.stack()) { it }
                    .togetherWith(slideOutHorizontally(AppSpring.stack()) { -(it * UNDER_SHIFT).toInt() })
            },
            popTransitionSpec = {
                stackMotion.pop(gesture = false)
                slideInHorizontally(AppSpring.stack()) { -(it * UNDER_SHIFT).toInt() }
                    .togetherWith(slideOutHorizontally(AppSpring.stack()) { it })
            },
            // Reveal the previous page beside the current one as the edge moves with the swipe.
            predictivePopTransitionSpec = {
                stackMotion.pop(gesture = true)
                slideInHorizontally(GestureTimeline.comeIn()) { -(it * GESTURE_UNDER_SHIFT).toInt() }
                    .togetherWith(
                        slideOutHorizontally(GestureTimeline.follow()) { it } +
                            scaleOut(GestureTimeline.head(GESTURE_SHRINK_PART), targetScale = GESTURE_SCALE),
                    )
            },
            entryProvider = entries,
        )
    }
}

@Composable
private fun AccountSwitchNotice(message: String) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_check_circle), contentDescription = null, modifier = Modifier.size(22.dp))
            Text(message, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The save a crop page asks for: always for the account it was opened for. */
internal fun Route.CropPicture.saved(frame: CropFrame) = HomeEvent.ChoosePicture(accountId, uri.toUri(), frame)

/** Calls [onClose] once another account becomes the current one. No account at all, mid-load, isn't a change. */
@Composable
internal fun CloseWhenAccountChanges(accountId: String, activeAccountId: Flow<String?>, onClose: () -> Unit) {
    val close by rememberUpdatedState(onClose)
    LaunchedEffect(accountId, activeAccountId) {
        activeAccountId.filterNotNull().first { it != accountId }
        close()
    }
}

/**
 * Reads the photo straight away, while the picker's grant is fresh. One that can't be read leaves
 * with the same message a failed save gives, and the current picture stays. The page closes when
 * its account stops being the current one.
 */
@Composable
private fun CropPage(container: AppContainer, route: Route.CropPicture, onSave: (CropFrame) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    CloseWhenAccountChanges(route.accountId, container.accounts.activeAccountId, onCancel)
    val image by produceState<CropImage?>(null, route.uri) {
        val uri = route.uri.toUri()
        val size = container.avatars.uprightSize(uri)
        val preview = size?.let { container.avatars.preview(uri, CROP_PREVIEW_SIDE) }
        if (size == null || preview == null) {
            Toast.makeText(context, R.string.account_picture_failed, Toast.LENGTH_SHORT).show()
            onCancel()
        } else {
            value = CropImage(preview.asImageBitmap(), size.width, size.height)
        }
    }
    CropScreen(image, onSave, onCancel)
}

/**
 * One store for the home page and the four pages under it, so a language picked on one is what the
 * home row shows. The ViewModel lives in the activity's store, like every other one here.
 */
@Composable
private fun settingsViewModel(container: AppContainer): Pair<SettingsUiState, (SettingsEvent) -> Unit> {
    val settings: SettingsViewModel = viewModel(
        factory = viewModelFactory { initializer { SettingsViewModel(container.settings) } },
    )
    val state by settings.state.collectAsStateWithLifecycle()
    return state to settings::onEvent
}

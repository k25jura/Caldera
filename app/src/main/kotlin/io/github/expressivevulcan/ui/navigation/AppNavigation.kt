package io.github.expressivevulcan.ui.navigation

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.scaleOut
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.R
import io.github.expressivevulcan.notifications.OpenRequest
import io.github.expressivevulcan.ui.AppDestination
import io.github.expressivevulcan.ui.AppViewModel
import io.github.expressivevulcan.ui.account.AccountScreen
import io.github.expressivevulcan.ui.account.CROP_PREVIEW_SIDE
import io.github.expressivevulcan.data.CropFrame
import io.github.expressivevulcan.ui.account.CropImage
import io.github.expressivevulcan.ui.account.CropScreen
import io.github.expressivevulcan.ui.account.SchoolInfoScreen
import io.github.expressivevulcan.ui.home.HomeEvent
import io.github.expressivevulcan.ui.home.HomeShell
import io.github.expressivevulcan.ui.home.HomeViewModel
import io.github.expressivevulcan.ui.teachers.TeachersScreen
import io.github.expressivevulcan.ui.pairing.PairingEvent
import io.github.expressivevulcan.ui.pairing.PairingScreen
import io.github.expressivevulcan.ui.pairing.PairingViewModel
import io.github.expressivevulcan.ui.settings.AboutScreen
import io.github.expressivevulcan.ui.settings.AppearanceSettings
import io.github.expressivevulcan.ui.settings.LanguageSettings
import io.github.expressivevulcan.ui.settings.NotificationsSettings
import io.github.expressivevulcan.ui.settings.SettingsEvent
import io.github.expressivevulcan.ui.settings.SettingsHome
import io.github.expressivevulcan.ui.settings.SettingsUiState
import io.github.expressivevulcan.ui.settings.SettingsViewModel
import io.github.expressivevulcan.ui.settings.SyncSettings
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.theme.GestureTimeline
import io.github.expressivevulcan.ui.theme.LocalAppTokens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable

/** How far the page underneath drifts, as a fraction of the width, and how small a swiped page gets. */
private const val UNDER_SHIFT = 0.25f
private const val GESTURE_SCALE = 0.965f
private const val GESTURE_UNDER_SHIFT = 0.35f

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Home : Route

    @Serializable
    data object Account : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object SettingsAppearance : Route

    @Serializable
    data object SettingsNotifications : Route

    @Serializable
    data object SettingsSync : Route

    @Serializable
    data object SettingsLanguage : Route

    @Serializable
    data object About : Route

    @Serializable
    data object SchoolInfo : Route

    @Serializable
    data object Teachers : Route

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
) {
    val appViewModel: AppViewModel = viewModel(
        factory = viewModelFactory { initializer { AppViewModel(container.accounts, container.accountsReady) } },
    )
    val destination by appViewModel.destination.collectAsStateWithLifecycle()
    val activeId by appViewModel.activeAccountId.collectAsStateWithLifecycle()

    when (destination) {
        AppDestination.Loading -> Unit
        AppDestination.Pairing -> {
            LaunchedEffect(Unit) { onReady() }
            // Keyed so nothing typed into a form survives a sign-out and a later visit.
            PairingPage(container, key = "pairing-${appViewModel.pairingVisits}", adding = false, modifier)
        }
        AppDestination.Home -> SignedInStack(container, appViewModel.homeVisits, activeId, onReady, openRequest, onOpened, modifier)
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
) {
    val home: HomeViewModel = viewModel(
        key = "home-$visit-$activeId",
        factory = viewModelFactory {
            initializer {
                HomeViewModel(container, activeId?.let(container.accounts::repository) ?: container.accounts.activeRepository.value)
            }
        },
    )
    val state by home.state.collectAsStateWithLifecycle()
    val backStack = rememberNavBackStack(Route.Home)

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
    val openSchoolInfo = openRequest?.let { it.accountId == activeId && it.schoolInfo } == true
    LaunchedEffect(openTab, openSchoolInfo) {
        if (openSchoolInfo) {
            if (backStack.lastOrNull() != Route.SchoolInfo) {
                while (backStack.size > 1) backStack.popIfNotRoot()
                backStack.pushIfNew(Route.SchoolInfo)
            }
            onOpened()
        } else if (openTab != null) {
            while (backStack.size > 1) backStack.popIfNotRoot()
        }
    }

    val stackMotion = remember { StackMotion() }

    // Everything on screen starts again for the new account. The stack sits outside, so the page stays.
    key(activeId) {
      BackGate {
        NavDisplay(
            backStack = backStack,
            modifier = modifier.fillMaxSize().clipToBounds().background(LocalAppTokens.current.pageBackground),
            onBack = { backStack.popIfNotRoot() },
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
                            scaleOut(GestureTimeline.head(GESTURE_SHRINK_PART), targetScale = GESTURE_SCALE) +
                            fadeOut(GestureTimeline.fadeAway()),
                    )
            },
            entryProvider = entryProvider {
                entry<Route.Home> {
                    state?.let { HomeShell(
                            state = it,
                            onEvent = home::onEvent,
                            onOpenAccount = { backStack.pushIfNew(Route.Account) },
                            onAddAccount = { backStack.pushIfNew(Route.AddAccount) },
                            onOpenSettings = { backStack.pushIfNew(Route.Settings) },
                            onOpenTeachers = { backStack.pushIfNew(Route.Teachers) },
                            onOpenSchoolInfo = { backStack.pushIfNew(Route.SchoolInfo) },
                            openTab = openTab,
                            openSubjectRequest = openSubject,
                            onTabOpened = onOpened,
                        ) }
                }
                entry<Route.Account> {
                    state?.let {
                        AccountScreen(
                            state = it,
                            deviceModel = Build.MODEL,
                            onEvent = home::onEvent,
                            onOpenSettings = { backStack.pushIfNew(Route.Settings) },
                            onOpenAbout = { backStack.pushIfNew(Route.About) },
                            onAddAccount = { backStack.pushIfNew(Route.AddAccount) },
                            onBack = { backStack.popIfNotRoot() },
                            pictureFailures = home.pictureFailures,
                            onCropPicture = { id, uri -> backStack.pushIfNew(Route.CropPicture(id, uri)) },
                        )
                    }
                }
                entry<Route.Settings> {
                    val (settingsState, _) = settingsViewModel(container)
                    SettingsHome(settingsState, onOpen = { backStack.pushIfNew(it) }, onBack = { backStack.popIfNotRoot() })
                }
                entry<Route.SettingsAppearance> {
                    val (settingsState, onSettingsEvent) = settingsViewModel(container)
                    AppearanceSettings(settingsState, onSettingsEvent, onBack = { backStack.popIfNotRoot() })
                }
                entry<Route.SettingsNotifications> {
                    val (settingsState, onSettingsEvent) = settingsViewModel(container)
                    NotificationsSettings(settingsState, onSettingsEvent, onBack = { backStack.popIfNotRoot() })
                }
                entry<Route.SettingsSync> {
                    val (settingsState, onSettingsEvent) = settingsViewModel(container)
                    SyncSettings(settingsState, onSettingsEvent, onBack = { backStack.popIfNotRoot() })
                }
                entry<Route.SettingsLanguage> {
                    val (settingsState, onSettingsEvent) = settingsViewModel(container)
                    LanguageSettings(settingsState, onSettingsEvent, onBack = { backStack.popIfNotRoot() })
                }
                entry<Route.About> {
                    AboutScreen(onBack = { backStack.popIfNotRoot() })
                }
                entry<Route.SchoolInfo> {
                    state?.let { SchoolInfoScreen(it.schoolInfo, onBack = { backStack.popIfNotRoot() }) }
                }
                entry<Route.Teachers> {
                    TeachersScreen(home.teachers.collectAsStateWithLifecycle().value, onBack = { backStack.popIfNotRoot() })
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
            },
        )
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

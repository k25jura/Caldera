package io.github.expressivevulcan.ui.navigation

import android.os.Build
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import io.github.expressivevulcan.AppContainer
import io.github.expressivevulcan.ui.AppDestination
import io.github.expressivevulcan.ui.AppViewModel
import io.github.expressivevulcan.ui.account.AccountScreen
import io.github.expressivevulcan.ui.grades.BehaviourScreen
import io.github.expressivevulcan.ui.grades.SubjectScreen
import io.github.expressivevulcan.ui.grades.subjectUiState
import io.github.expressivevulcan.ui.home.HomeShell
import io.github.expressivevulcan.ui.home.HomeViewModel
import io.github.expressivevulcan.ui.pairing.PairingScreen
import io.github.expressivevulcan.ui.pairing.PairingViewModel
import io.github.expressivevulcan.ui.settings.AboutScreen
import io.github.expressivevulcan.ui.settings.SettingsScreen
import io.github.expressivevulcan.ui.settings.SettingsViewModel
import kotlinx.serialization.Serializable

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Home : Route

    @Serializable
    data class Subject(val name: String) : Route

    @Serializable
    data object Behaviour : Route

    @Serializable
    data object Account : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data object About : Route
}

/** Pairing replaces everything when no pupil is stored, and the stack takes over once one is. */
@Composable
fun AppNavigation(container: AppContainer, modifier: Modifier = Modifier) {
    val appViewModel: AppViewModel = viewModel(
        factory = viewModelFactory { initializer { AppViewModel(container.repository) } },
    )
    val destination by appViewModel.destination.collectAsStateWithLifecycle()

    when (destination) {
        AppDestination.Loading -> Unit
        AppDestination.Pairing -> {
            // Keyed so nothing typed into a form survives a sign-out and a later visit.
            val pairing: PairingViewModel = viewModel(
                key = "pairing-${appViewModel.pairingVisits}",
                factory = viewModelFactory { initializer { PairingViewModel(container.repository) } },
            )
            val state by pairing.state.collectAsStateWithLifecycle()
            PairingScreen(state, pairing::onEvent, modifier)
        }
        AppDestination.Home -> SignedInStack(container, appViewModel.homeVisits, modifier)
    }
}

@Composable
private fun SignedInStack(container: AppContainer, visit: Int, modifier: Modifier = Modifier) {
    val home: HomeViewModel = viewModel(
        key = "home-$visit",
        factory = viewModelFactory { initializer { HomeViewModel(container) } },
    )
    val state by home.state.collectAsStateWithLifecycle()
    val backStack = rememberNavBackStack(Route.Home)
    val motion = MaterialTheme.motionScheme

    LifecycleStartEffect(home) {
        home.onAppOpened()
        onStopOrDispose { }
    }

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { backStack.popIfNotRoot() },
        transitionSpec = {
            (slideInHorizontally(motion.defaultSpatialSpec()) { it / 4 } + fadeIn(motion.defaultEffectsSpec()))
                .togetherWith(slideOutHorizontally(motion.defaultSpatialSpec()) { -it / 8 } + fadeOut(motion.fastEffectsSpec()))
        },
        popTransitionSpec = {
            (slideInHorizontally(motion.defaultSpatialSpec()) { -it / 8 } + fadeIn(motion.defaultEffectsSpec()))
                .togetherWith(slideOutHorizontally(motion.defaultSpatialSpec()) { it / 4 } + fadeOut(motion.fastEffectsSpec()))
        },
        predictivePopTransitionSpec = {
            (slideInHorizontally(motion.defaultSpatialSpec()) { -it / 8 } + fadeIn(motion.defaultEffectsSpec()))
                .togetherWith(slideOutHorizontally(motion.defaultSpatialSpec()) { it / 4 } + fadeOut(motion.fastEffectsSpec()))
        },
        entryProvider = entryProvider {
            entry<Route.Home> {
                state?.let { HomeShell(
                        state = it,
                        onEvent = home::onEvent,
                        onOpenAccount = { backStack.pushIfNew(Route.Account) },
                        onOpenSubject = { name -> backStack.pushIfNew(Route.Subject(name)) },
                        onOpenBehaviour = { backStack.pushIfNew(Route.Behaviour) },
                    ) }
            }
            entry<Route.Subject> { route ->
                state?.let {
                    SubjectScreen(
                        state = subjectUiState(route.name, it.grades.subjects.flatMap { subject -> subject.grades }, it.allGrades, it.grades.results),
                        onBack = { backStack.popIfNotRoot() },
                    )
                }
            }
            entry<Route.Behaviour> {
                state?.let { BehaviourScreen(it.grades.behaviour, onBack = { backStack.popIfNotRoot() }) }
            }
            entry<Route.Account> {
                state?.let {
                    AccountScreen(
                        state = it,
                        deviceModel = Build.MODEL,
                        onEvent = home::onEvent,
                        onOpenSettings = { backStack.pushIfNew(Route.Settings) },
                        onOpenAbout = { backStack.pushIfNew(Route.About) },
                        onBack = { backStack.popIfNotRoot() },
                    )
                }
            }
            entry<Route.Settings> {
                val settings: SettingsViewModel = viewModel(
                    factory = viewModelFactory { initializer { SettingsViewModel(container.settings) } },
                )
                val settingsState by settings.state.collectAsStateWithLifecycle()
                SettingsScreen(settingsState, settings::onEvent, onBack = { backStack.popIfNotRoot() })
            }
            entry<Route.About> {
                AboutScreen(onBack = { backStack.popIfNotRoot() })
            }
        },
    )
}

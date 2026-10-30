package io.github.expressivevulcan

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.expressivevulcan.ui.AppDestination
import io.github.expressivevulcan.ui.AppViewModel
import io.github.expressivevulcan.ui.home.HomeRoute
import io.github.expressivevulcan.ui.home.HomeViewModel
import io.github.expressivevulcan.ui.pairing.PairingScreen
import io.github.expressivevulcan.ui.pairing.PairingViewModel
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme

class MainActivity : AppCompatActivity() {

    private val container: AppContainer
        get() = (application as ExpressiveVulcanApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // Nothing draws until settings load, so a stored theme never flashes the default one.
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            settings?.let { loaded ->
                ExpressiveVulcanTheme(
                    themeMode = loaded.themeMode,
                    wallpaperColors = loaded.wallpaperColors,
                    languageTag = LocalConfiguration.current.locales[0].toLanguageTag(),
                ) {
                    AppRoot(container)
                }
            }
        }
    }
}

@Composable
private fun AppRoot(container: AppContainer, modifier: Modifier = Modifier) {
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
        AppDestination.Home -> {
            val home: HomeViewModel = viewModel(
                key = "home-${appViewModel.homeVisits}",
                factory = viewModelFactory { initializer { HomeViewModel(container) } },
            )
            val state by home.state.collectAsStateWithLifecycle()
            state?.let { HomeRoute(it, home::onEvent, modifier) }
        }
    }
}

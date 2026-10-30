package io.github.expressivevulcan

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.ui.components.LocalGlassEnabled
import io.github.expressivevulcan.ui.navigation.AppNavigation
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
                    CompositionLocalProvider(LocalGlassEnabled provides loaded.frostedGlass) {
                        AppNavigation(container)
                    }
                }
            }
        }
    }
}

package io.github.expressivevulcan

import android.os.Bundle
import android.os.SystemClock
import android.view.animation.DecelerateInterpolator
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.expressivevulcan.ui.components.LocalGlassEnabled
import io.github.expressivevulcan.ui.navigation.AppNavigation
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme

class MainActivity : AppCompatActivity() {

    private val container: AppContainer
        get() = (application as ExpressiveVulcanApp).container

    // Plain, because the splash screen polls it from outside composition.
    @Volatile
    private var contentReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val started = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition { !contentReady && SystemClock.uptimeMillis() - started < SPLASH_LIMIT_MILLIS }
        splash.setOnExitAnimationListener { provider ->
            provider.view.animate()
                .alpha(0f)
                .setDuration(SPLASH_FADE_MILLIS)
                .setInterpolator(DecelerateInterpolator())
                .withEndAction(provider::remove)
                .start()
        }
        setContent {
            // Nothing draws until settings load, so a stored theme never flashes the default one.
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            settings?.let { loaded ->
                ExpressiveVulcanTheme(
                    themeMode = loaded.themeMode,
                    wallpaperColors = loaded.wallpaperColors,
                    accent = loaded.accentColor,
                    languageTag = LocalConfiguration.current.locales[0].toLanguageTag(),
                ) {
                    CompositionLocalProvider(LocalGlassEnabled provides loaded.frostedGlass) {
                        AppNavigation(container, onReady = { contentReady = true })
                    }
                }
            }
        }
    }

    private companion object {
        // Long enough for Room, and short enough that a stuck load still reaches the app.
        const val SPLASH_LIMIT_MILLIS = 3_000L
        const val SPLASH_FADE_MILLIS = 320L
    }
}

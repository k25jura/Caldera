package io.github.expressivevulcan

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.animation.DecelerateInterpolator
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.expressivevulcan.data.AccentColor
import io.github.expressivevulcan.notifications.Notifier
import io.github.expressivevulcan.notifications.OpenRequest
import io.github.expressivevulcan.notifications.openRequest
import io.github.expressivevulcan.ui.components.LocalGlassEnabled
import io.github.expressivevulcan.ui.components.LocalGlassTransparency
import io.github.expressivevulcan.ui.navigation.AppNavigation
import io.github.expressivevulcan.ui.theme.ExpressiveVulcanTheme
import io.github.expressivevulcan.updates.AppUpdates
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val container: AppContainer
        get() = (application as ExpressiveVulcanApp).container

    // Plain, because the splash screen polls it from outside composition.
    @Volatile
    private var contentReady = false

    private val opening = MutableStateFlow<OpenRequest?>(null)
    private var updatesRequested by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        container.applicationScope.launch { container.updates.check() }
    }

    // Leaving for the home screen, where the widget may still have the language or the hour from before.
    override fun onStop() {
        super.onStop()
        container.applicationScope.launch { container.widgets.refresh() }
    }

    // Removing the splash re-applies the XML theme's bar icons, so the theme sets them again after.
    private var splashRemoved by mutableStateOf(false)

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
                .withEndAction {
                    provider.remove()
                    splashRemoved = true
                }
                .start()
        }
        // A recreated activity gets the same intent again, and that tap has been handled.
        if (savedInstanceState == null) openFromNotification(intent)
        setContent {
            // Nothing draws until settings load, so a stored theme never flashes the default one.
            val settings by container.settings.settings.collectAsStateWithLifecycle(initialValue = null)
            val openRequest by opening.collectAsStateWithLifecycle()
            settings?.let { loaded ->
                LaunchedEffect(loaded.wallpaperColors, loaded.accentColor) {
                    rememberSplashColor(loaded.wallpaperColors, loaded.accentColor)
                }
                ExpressiveVulcanTheme(
                    themeMode = loaded.themeMode,
                    wallpaperColors = loaded.wallpaperColors,
                    accent = loaded.accentColor,
                    languageTag = LocalConfiguration.current.locales[0].toLanguageTag(),
                    systemBarsKey = splashRemoved,
                ) {
                    CompositionLocalProvider(
                        LocalGlassEnabled provides loaded.frostedGlass,
                        LocalGlassTransparency provides loaded.glassTransparency / 100f,
                    ) {
                        AppNavigation(
                            container,
                            onReady = { contentReady = true },
                            openRequest = openRequest,
                            onOpened = { opening.value = null },
                            openUpdates = updatesRequested,
                            onUpdatesOpened = { updatesRequested = false },
                            markAllReadInToolbar = loaded.markAllReadInToolbar,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openFromNotification(intent)
    }

    /** The system draws the splash before the app runs, so it keeps the theme for the next launch. */
    private fun rememberSplashColor(wallpaperColors: Boolean, accent: AccentColor) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val theme = if (wallpaperColors) {
            R.style.Theme_ExpressiveVulcan_Splash_Wallpaper
        } else {
            when (accent) {
                AccentColor.VulcanBlue -> R.style.Theme_ExpressiveVulcan_Splash_VulcanBlue
                AccentColor.Violet -> R.style.Theme_ExpressiveVulcan_Splash_Violet
                AccentColor.Red -> R.style.Theme_ExpressiveVulcan_Splash_Red
                AccentColor.Orange -> R.style.Theme_ExpressiveVulcan_Splash_Orange
                AccentColor.Gold -> R.style.Theme_ExpressiveVulcan_Splash_Gold
                AccentColor.Green -> R.style.Theme_ExpressiveVulcan_Splash_Green
                AccentColor.Teal -> R.style.Theme_ExpressiveVulcan_Splash_Teal
                AccentColor.Pink -> R.style.Theme_ExpressiveVulcan_Splash_Pink
            }
        }
        splashScreen.setSplashScreenTheme(theme)
    }

    /** A tap can start the process, so this waits for the accounts. One signed out since it was posted is ignored. */
    private fun openFromNotification(intent: Intent) {
        // Recents replays the intent that first opened the task, which may be an old tap.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.action == AppUpdates.ACTION_OPEN_UPDATES) {
            updatesRequested = true
            return
        }
        val request = openRequest(
            intent.getStringExtra(Notifier.EXTRA_ACCOUNT_ID),
            intent.getStringExtra(Notifier.EXTRA_TAB),
            intent.getStringExtra(Notifier.EXTRA_SUBJECT),
        ) ?: return
        lifecycleScope.launch {
            container.accountsReady.first { it }
            if (container.accounts.accounts.first().none { it.id == request.accountId }) return@launch
            try {
                container.accounts.switchTo(request.accountId)
            } catch (_: IllegalArgumentException) {
                return@launch
            }
            if (request.tab != null || request.schoolInfo) opening.value = request
        }
    }

    private companion object {
        // Long enough for Room, and short enough that a stuck load still reaches the app.
        const val SPLASH_LIMIT_MILLIS = 3_000L
        const val SPLASH_FADE_MILLIS = 320L
    }
}

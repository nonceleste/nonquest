package com.nonquest.app

import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.navigation.AppNavigation
import com.nonquest.app.ui.intro.LaunchIntro
import com.nonquest.app.ui.theme.PuddleThemeHost
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val app = application as NonquestApp
        var splashGone by mutableStateOf(false)
        // The app's cat starts exactly where the splash cat stands, so the splash must vanish without a fade.
        installSplashScreen().setOnExitAnimationListener { splash ->
            splash.remove()
            splashGone = true
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            val welcomed by app.prefs.welcomed.collectAsStateWithLifecycle()
            val followSystem by app.prefs.followSystem.collectAsStateWithLifecycle()
            val savedDark by app.prefs.darkTheme.collectAsStateWithLifecycle()
            var introDone by remember { mutableStateOf(introPlayed || !app.prefs.welcomed.value) }
            val dark = if (followSystem) isSystemInDarkTheme() else savedDark
            LaunchedEffect(introDone) {
                // Loading Discord blocks the screen for a moment, which would freeze the opening animation.
                if (introDone) app.session.resumeSavedSession()
            }
            var wordmark by remember { mutableStateOf<Rect?>(null) }
            var barsDark by remember { mutableStateOf(dark) }
            LaunchedEffect(Unit) {
                // Android skips the splash callback on some launches, such as after a configuration restart.
                delay(1500)
                splashGone = true
            }
            LaunchedEffect(barsDark, welcomed, introDone) {
                val lightBars = welcomed && introDone && !barsDark
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = lightBars
                    isAppearanceLightNavigationBars = lightBars
                }
            }
            PuddleThemeHost(dark, onStatusBarTheme = { barsDark = it }) {
                AppNavigation(app.session, app.accounts, app.prefs, app.desk, app.updater, splashGone, introDone, onWordmarkPlaced = { wordmark = it })
                if (!introDone) LaunchIntro(splashGone, wordmark, onFinished = { introPlayed = true; introDone = true })
            }
        }
        // After setContent, which clears the window. Off to the side, so the page keeps its size and stays alive but is never drawn.
        val parking = FrameLayout(this).apply { translationX = PARKED_PX }
        addContentView(parking, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        app.session.useParking(parking)
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) = app.session.dropParking(parking)
        })
    }

    private companion object {
        const val PARKED_PX = 100_000f

        /** Kept per process, because Android hands back saved state even on a fresh start from the launcher. */
        var introPlayed = false
    }
}

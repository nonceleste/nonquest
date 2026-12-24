package com.nonquest.app.ui.theme

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.PixelCopy
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.coroutines.resume
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private const val SWITCH_SETTLE_MS = 110L

/** Runs a change that redraws the whole screen, such as the language, behind the same water as the theme. */
val LocalScreenChange = staticCompositionLocalOf<(change: () -> Unit) -> Unit> { { change -> change() } }

private class OldScreen(image: Bitmap, light: Boolean) {
    val wipe = PuddleWipe(Size(image.width.toFloat(), image.height.toFloat()), light)
    val brush = ShaderBrush(ImageShader(image.asImageBitmap()))
}

/** Switches the theme behind a picture of the old screen that the water then washes away. */
@Composable
fun PuddleThemeHost(dark: Boolean, onStatusBarTheme: (dark: Boolean) -> Unit, content: @Composable () -> Unit) {
    val window = LocalActivity.current?.window
    val updateBar by rememberUpdatedState(onStatusBarTheme)
    val wantedDark by rememberUpdatedState(dark)
    var shownDark by remember { mutableStateOf(dark) }
    var oldScreen by remember { mutableStateOf<OldScreen?>(null) }
    val progress = remember { Animatable(0f) }

    val turn = remember { Mutex() }
    var changing by remember { mutableStateOf(false) }

    // One wipe at a time. A wipe that started during another would photograph a half changed screen.
    suspend fun wipe(light: Boolean, onStatusBar: () -> Unit = {}, change: () -> Unit) = turn.withLock {
        val old = window?.let { captureWindow(it) }?.let { OldScreen(it, light) }
        if (old != null) progress.snapTo(0f)
        oldScreen = old
        change()
        if (old != null) {
            // The new screen and the image upload cost a long frame; let it pass before time starts running.
            repeat(2) { withFrameNanos { } }
            coroutineScope {
                val bar = launch {
                    snapshotFlow { progress.value }.first { old.wipe.reachedStatusBar(it) }
                    onStatusBar()
                }
                progress.animateTo(1f, PuddleSpec)
                bar.cancel()
            }
        }
        onStatusBar()
        oldScreen = null
    }

    LaunchedEffect(window) {
        snapshotFlow { wantedDark }.collect { next ->
            if (next == shownDark) return@collect
            delay(SWITCH_SETTLE_MS)
            wipe(light = !next, onStatusBar = { updateBar(next) }) { shownDark = next }
        }
    }

    val scope = rememberCoroutineScope()
    val changeScreen = { change: () -> Unit ->
        if (!changing) {
            changing = true
            scope.launch { try { wipe(light = true, change = change) } finally { changing = false } }
        }
    }

    NonquestTheme(shownDark) {
        Box {
            CompositionLocalProvider(LocalScreenChange provides changeScreen, content = content)
            // Touches wait until the water is gone, because the picture on top no longer matches what is below it.
            if (changing || dark != shownDark || oldScreen != null) Box(Modifier.fillMaxSize().pointerInput(Unit) {})
            oldScreen?.let { old ->
                Canvas(Modifier.fillMaxSize()) { drawPath(old.wipe.oldArea(progress.value), old.brush) }
            }
        }
    }
}

private suspend fun captureWindow(window: Window): Bitmap? {
    val view = window.decorView
    val scale = Settings.Global.getFloat(view.context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    if (scale == 0f || view.width <= 0 || view.height <= 0) return null
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    val copied = withTimeoutOrNull(400) {
        suspendCancellableCoroutine { cont ->
            try {
                PixelCopy.request(window, bitmap, { cont.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            } catch (_: IllegalArgumentException) {
                // The window has no surface yet, so the theme changes without the effect.
                cont.resume(false)
            }
        }
    }
    return if (copied == true) bitmap else null
}

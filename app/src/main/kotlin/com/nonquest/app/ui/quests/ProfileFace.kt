package com.nonquest.app.ui.quests

import android.animation.ValueAnimator
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nonquest.app.accounts.Account

/** Discord's gray picture, for a profile that never signed in. */
private const val NOBODY = "https://cdn.discordapp.com/embed/avatars/1.png"
private val FaceSize = 62.dp

/** The account as Discord shows it: its picture inside its own avatar decoration. A ring around both fills with the running quest. */
@Composable
fun ProfileFace(account: Account, open: Boolean, progress: Float?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val scale by animateFloatAsState(if (open) 1f else 0.92f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "faceScale")
    Box(modifier.size(86.dp).graphicsLayer { scaleX = scale; scaleY = scale }, contentAlignment = Alignment.Center) {
        AsyncImage(
            account.avatar.ifBlank { NOBODY }, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(FaceSize).clip(CircleShape).background(scheme.surfaceContainer)
        )
        if (account.decoration.isNotBlank()) {
            // Discord draws a decoration at 1.2 times the size of the picture, and moves it only while it has the attention.
            val frame = Modifier.size(FaceSize * 1.2f)
            val moves = open && ValueAnimator.areAnimatorsEnabled()
            var loaded by remember(account.decoration, moves) { mutableStateOf(false) }
            if (!loaded) AsyncImage(account.decoration.substringBefore("&animated"), contentDescription = null, modifier = frame)
            if (moves) AsyncImage(account.decoration, contentDescription = null, onSuccess = { loaded = true }, modifier = frame)
        }
        val ringed = progress != null || open && account.decoration.isBlank()
        if (ringed) {
            Canvas(Modifier.matchParentSize()) {
                val line = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
                val ring = (if (account.decoration.isBlank()) 36.dp else 41.dp).toPx()
                drawCircle(if (progress == null) scheme.primary else scheme.surfaceContainerHighest, ring, style = line)
                if (progress != null) {
                    drawArc(scheme.secondary, -90f, 360f * progress.coerceIn(0f, 1f), false, center - Offset(ring, ring), Size(ring * 2, ring * 2), style = line)
                }
            }
        }
    }
}

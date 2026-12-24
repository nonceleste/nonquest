package com.nonquest.app.ui.quests

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.nonquest.app.accounts.Account
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState

/** Discord's gray picture, for a profile that never signed in. */
private const val NOBODY = "https://cdn.discordapp.com/embed/avatars/1.png"
private val AwayGray = Color(0xFF80848E)

/** Green while nonquest is connected as this account, gray for one that waits, nothing without a sign-in. */
fun statusColor(account: Account, active: Boolean, state: SessionState): Color? = when {
    active && state.phase == SessionPhase.SIGNED_IN -> DoneGreen
    account.signedIn -> AwayGray
    else -> null
}

/** The account as Discord shows it: its picture inside its own avatar decoration, with a status dot. */
@Composable
fun ProfileFace(account: Account, size: Dp, dot: Color?, moves: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        AsyncImage(
            account.avatar.ifBlank { NOBODY }, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape).background(scheme.surfaceContainer)
        )
        if (account.decoration.isNotBlank()) {
            // Discord draws a decoration at 1.2 times the size of the picture, and moves it only while it has the attention.
            val frame = Modifier.requiredSize(size * 1.2f)
            val animated = moves && ValueAnimator.areAnimatorsEnabled()
            var loaded by remember(account.decoration, animated) { mutableStateOf(false) }
            if (!loaded) AsyncImage(account.decoration.substringBefore("&animated"), contentDescription = null, modifier = frame)
            if (animated) AsyncImage(account.decoration, contentDescription = null, onSuccess = { loaded = true }, modifier = frame)
        }
        dot?.let {
            Box(Modifier.align(Alignment.BottomEnd).size(size * 0.32f).background(scheme.background, CircleShape).padding(size * 0.055f).background(it, CircleShape))
        }
    }
}

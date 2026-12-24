package com.nonquest.app.ui.discord

import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.discord.ClaimStep
import com.nonquest.app.discord.DiscordSession
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.title
import com.nonquest.app.quests.visibleAt
import com.nonquest.app.queue.QuestDesk
import com.nonquest.app.ui.common.PillButton
import com.nonquest.app.ui.panel.NonquestPanel
import com.nonquest.app.ui.quests.rememberQuestView

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiscordPageScreen(session: DiscordSession, desk: QuestDesk, prefs: AppPrefs, onOpenPc: () -> Unit, onClose: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val loading by session.loading.collectAsStateWithLifecycle()
    val state by session.state.collectAsStateWithLifecycle()
    val page by session.page.collectAsStateWithLifecycle()

    val background = MaterialTheme.colorScheme.background.toArgb()

    var showPanel by rememberSaveable { mutableStateOf(false) }
    var qr by rememberSaveable { mutableStateOf(false) }
    val signedOut = state.phase == SessionPhase.SIGNED_OUT
    LaunchedEffect(qr, loading, signedOut) { if (signedOut && !loading) session.showQr(qr) }
    val claiming by session.claiming.collectAsStateWithLifecycle()
    DisposableEffect(session) { onDispose { session.endClaim(); session.refreshAfterPage() } }
    LaunchedEffect(session) { session.panelRequests.collect { showPanel = true } }

    BackHandler { page?.takeIf { it.canGoBack() }?.goBack() ?: onClose() }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = tr("Close")) }
            if (state.phase == SessionPhase.SIGNED_IN) {
                IconButton(onClick = session::toggleMenu) { Icon(Icons.Rounded.Menu, contentDescription = tr("Discord menu")) }
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Text("discord.com", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            }
            IconButton(onClick = { page?.reload() ?: session.open() }) { Icon(Icons.Rounded.Refresh, contentDescription = tr("Reload")) }
        }
        Box(Modifier.fillMaxWidth().height(3.dp)) {
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (state.phase == SessionPhase.IDLE || state.phase == SessionPhase.UNSUPPORTED) {
            state.problem?.let {
                Text(tr(it), color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(16.dp))
            }
        }
        page?.let { view ->
            key(view) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    factory = { context ->
                        session.attach(view, activity)
                        view.setBackgroundColor(background)
                        FrameLayout(context).apply { addView(view) }
                    },
                    onRelease = { if (session.page.value === view) session.park(view) }
                )
            }
        }
        if (signedOut && !WindowInsets.isImeVisible) SignInBar(qr) { qr = !qr }
        claiming?.let { claim ->
            state.quests.find { it.id == claim.id }?.let { quest ->
                ClaimBar(quest, claim.step, state, onOpen = { session.openQuest(it.id, claim = true) }, onCheck = { session.refresh(); session.openQuest(claim.id, claim = true) }, onDone = onClose)
            }
        }
    }

    if (showPanel) {
        val view = rememberQuestView(state, desk, prefs, onStarted = {}, onOpenPc = { showPanel = false; onOpenPc() }) { showPanel = false; session.openQuest(it.id, claim = it.readyToClaim) }
        NonquestPanel(view, onRefresh = session::refresh, onDismiss = { showPanel = false })
    }
}

/** The ways to sign in here. Discord lets only its own app use passkeys, so this says what works instead. */
@Composable
private fun SignInBar(qr: Boolean, onSwitch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (qr) tr("Scan with Discord on another phone") else tr("Use a password or a QR code"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                if (qr) tr("Open Settings there, then tap Scan QR Code.") else tr("Passkeys work only in Discord\u2019s own app."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        PillButton(onSwitch) { Text(if (qr) tr("Password") else tr("QR code")) }
    }
}

/** Says what to press, and after Discord confirms, what was won and what is left. */
@Composable
private fun ClaimBar(quest: Quest, step: ClaimStep, state: SessionState, onOpen: (Quest) -> Unit, onCheck: () -> Unit, onDone: () -> Unit) {
    val left = state.quests.visibleAt(System.currentTimeMillis()).filter { it.readyToClaim && it.id != quest.id }
    val title = quest.title(state.nitro)
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (quest.claimed) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
        Column(Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(if (quest.claimed) tr("Claimed: %s", title) else title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                when {
                    !quest.claimed -> when (step) {
                        ClaimStep.FINDING -> tr("Looking for this quest on Discord")
                        ClaimStep.MARKED -> tr("Press the marked button. If a captcha shows, solve it.")
                        ClaimStep.PRESSED -> if (state.refreshing) tr("Refreshing") else tr("Waiting for Discord. If a captcha shows, solve it.")
                        ClaimStep.MISSING -> tr("Discord did not show this quest. Try again in a moment.")
                    }
                    left.isEmpty() -> tr("That was the last one")
                    else -> tr("%s more to claim", left.size)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        when {
            !quest.claimed && step == ClaimStep.PRESSED -> PillButton(onCheck) { Text(tr("Check")) }
            !quest.claimed && step == ClaimStep.MISSING -> PillButton({ onOpen(quest) }, primary = true) { Text(tr("Try again")) }
            !quest.claimed -> Unit
            left.isEmpty() -> PillButton(onDone, primary = true) { Text(tr("Done")) }
            else -> PillButton({ onOpen(left.first()) }, primary = true) { Text(tr("Next")) }
        }
    }
}

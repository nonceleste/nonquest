package com.nonquest.app.ui.welcome

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.TermsList
import com.nonquest.app.ui.common.WideButton
import com.nonquest.app.ui.intro.NonquestWordmark

private const val STEPS = 4

/** First launch only: hello, language, look, rules, and a choice of tour. Discord stays closed until the user opens it. */
@Composable
fun Onboarding(ready: Boolean, prefs: AppPrefs, onFinish: (startTour: Boolean) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    if (step == 0) {
        WelcomeScreen(ready = ready, onAccept = { step = 1 })
        return
    }
    BackHandler { step -= 1 }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}.statusBarsPadding().navigationBarsPadding()
    ) {
        Box(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
            IconButton({ step -= 1 }, Modifier.align(Alignment.CenterStart)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back")) }
            NonquestWordmark(150.dp)
        }
        StepBar(step)
        AnimatedContent(
            step,
            Modifier.weight(1f),
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally(tween(Motion.Medium, easing = Motion.EmphasizedDecel)) { side * it / 5 } + fadeIn(tween(Motion.Medium))) togetherWith
                    (slideOutHorizontally(tween(Motion.Medium, easing = Motion.EmphasizedAccel)) { -side * it / 6 } + fadeOut(tween(Motion.Short)))
            },
            label = "onboarding"
        ) { shown ->
            when (shown) {
                1 -> LanguageStep(prefs) { step = 2 }
                2 -> LookStep(prefs) { step = 3 }
                3 -> RulesStep { step = 4 }
                else -> ReadyStep(onFinish)
            }
        }
    }
}

@Composable
private fun StepBar(step: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(STEPS) { index ->
            val filled by animateFloatAsState(if (index < step) 1f else 0f, tween(Motion.Long, easing = Motion.Emphasized), label = "step")
            Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(filled).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}

@Composable
private fun StepPage(title: String, detail: String, buttons: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = nunitoStyle(32, 800, 38))
            Text(detail, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
            content()
        }
        Column(Modifier.padding(vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = buttons)
    }
}

@Composable
private fun Choice(title: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun LanguageStep(prefs: AppPrefs, onNext: () -> Unit) = StepPage(
    tr("Choose your language"), tr("You can change it later in Appearance."), { WideButton(tr("Continue"), onClick = onNext) }
) {
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppLanguage.entries.forEach { language -> Choice(language.label, null, language == AppLanguage.current) { prefs.setLanguage(language) } }
    }
}

@Composable
private fun LookStep(prefs: AppPrefs, onNext: () -> Unit) {
    val dark by prefs.darkTheme.collectAsStateWithLifecycle()
    val follow by prefs.followSystem.collectAsStateWithLifecycle()
    StepPage(tr("Pick a look"), tr("Tap one to see it right away."), { WideButton(tr("Continue"), onClick = onNext) }) {
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice(tr("Dark"), tr("Black background"), !follow && dark) { prefs.setFollowSystem(false); prefs.setDarkTheme(true) }
            Choice(tr("Light"), tr("White background"), !follow && !dark) { prefs.setFollowSystem(false); prefs.setDarkTheme(false) }
            Choice(tr("Follow the phone"), tr("Changes with your system setting"), follow) { prefs.setFollowSystem(true) }
        }
    }
}

@Composable
private fun RulesStep(onNext: () -> Unit) {
    var agreed by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    StepPage(
        tr("Terms of use"), tr("Please read these points before you use nonquest."),
        {
            HorizontalDivider(color = scheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).toggleable(agreed, role = Role.Checkbox) { agreed = it }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CheckMark(agreed)
                Text(tr("I have read and agree to the terms of use."), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
            WideButton(tr("Agree and continue"), enabled = agreed, onClick = onNext)
        }
    ) { TermsList() }
}

@Composable
private fun CheckMark(checked: Boolean) {
    val shape = RoundedCornerShape(8.dp)
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(26.dp).clip(shape).background(if (checked) scheme.primary else Color.Transparent).border(2.dp, if (checked) scheme.primary else scheme.outline, shape),
        contentAlignment = Alignment.Center
    ) { if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun Agreement(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(scheme.surfaceContainer)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CheckMark(checked)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReadyStep(onFinish: (Boolean) -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; refused = !it }
    StepPage(
        tr("You are ready"),
        tr("Open your profile and sign in to Discord when you want to begin."),
        {
            WideButton(tr("Show me around")) { onFinish(true) }
            WideButton(tr("Skip the tour"), primary = false) { onFinish(false) }
        }
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Agreement(
                tr("Allow notifications"),
                if (refused) tr("Not allowed. You can change this in your phone\u2019s settings for nonquest.") else tr("See quest progress while the screen is off"),
                allowed
            ) { if (!allowed) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
        }
    }
}

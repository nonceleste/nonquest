package com.nonquest.app.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.i18n.tr
import com.nonquest.app.notice.Battery
import com.nonquest.app.notice.Notices
import com.nonquest.app.ui.common.CountryDialog
import com.nonquest.app.ui.common.CountryFlag
import com.nonquest.app.ui.common.LanguagePicker
import com.nonquest.app.ui.common.LookPicker
import com.nonquest.app.ui.common.SubPageScaffold
import com.nonquest.app.ui.common.TermsList
import com.nonquest.app.ui.common.TileIcon
import com.nonquest.app.ui.common.TileLine
import com.nonquest.app.ui.common.TileRow
import com.nonquest.app.ui.common.countryName
import com.nonquest.app.ui.quests.DoneGreen
import com.nonquest.app.ui.theme.LocalScreenChange

@Composable
fun AppearancePage(prefs: AppPrefs, onBack: () -> Unit) {
    val changeScreen = LocalScreenChange.current
    SubPageScaffold(tr("Appearance"), onBack) {
        AboutHeader(tr("Theme"))
        Column(Modifier.padding(horizontal = 16.dp)) { LookPicker(prefs) }
        AboutDivider()
        AboutHeader(tr("Language"))
        Column(Modifier.padding(horizontal = 16.dp)) { LanguagePicker { changeScreen { prefs.setLanguage(it) } } }
    }
}

@Composable
fun QuestSettingsPage(prefs: AppPrefs, notices: Notices, onBack: () -> Unit) {
    val context = LocalContext.current
    var exempt by remember { mutableStateOf(Battery.isExempt(context)) }
    var notified by remember { mutableStateOf(notices.allowed) }
    LifecycleResumeEffect(Unit) {
        exempt = Battery.isExempt(context)
        notified = notices.allowed
        onPauseOrDispose {}
    }
    SubPageScaffold(tr("Quests"), onBack) {
        GlobalSettings(prefs)
        AboutDivider()
        AboutHeader(tr("While quests run"))
        Column(Modifier.padding(horizontal = 16.dp)) {
            TileRow(
                tr("Notifications"),
                if (notified) tr("On. See the progress, finished quests, and when you can join again.") else tr("Off. Tap, then allow notifications for nonquest."),
                Modifier.clickable(role = Role.Button, onClick = notices::openSettings),
                art = { TileIcon(if (notified) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff) }
            ) { Allowed(notified) }
            TileLine()
            TileRow(
                tr("Run with the screen off"),
                if (exempt) tr("Allowed. The queue keeps running.") else tr("Not allowed yet, so your phone may stop the queue. Tap to allow it."),
                if (exempt) Modifier else Modifier.clickable(role = Role.Button) { Battery.ask(context) },
                art = { TileIcon(if (exempt) Icons.Outlined.BatteryChargingFull else Icons.Outlined.BatteryAlert) }
            ) { Allowed(exempt) }
        }
    }
}

@Composable
private fun GlobalSettings(prefs: AppPrefs) {
    val on by prefs.globalQuestsEnabled.collectAsStateWithLifecycle()
    val chosen by prefs.globalQuestCountry.collectAsStateWithLifecycle()
    val country = remember(chosen) { prefs.effectiveGlobalQuestCountry() }
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (choosing) CountryDialog(chosen, onPick = { choosing = false; prefs.setGlobalQuestCountry(it) }, onDismiss = { choosing = false })
    AboutHeader(tr("Global quests"))
    Column(Modifier.padding(horizontal = 16.dp)) {
        TileRow(
            tr("Show global quests"),
            tr("Shows a public list from discordquest.com in Profiles. No account data is sent. Checks periodically in the background for new quests."),
            Modifier.toggleable(on, role = Role.Switch, onValueChange = prefs::setGlobalQuestsEnabled),
            art = { TileIcon(Icons.Outlined.Language) }
        ) { Switch(on, onCheckedChange = null) }
        if (on) {
            TileLine()
            TileRow(
                tr("Your country"),
                if (country.isEmpty()) tr("Choose a country") else if (chosen.isEmpty()) tr("Follow the phone (%s)", countryName(country)) else countryName(country),
                Modifier.clickable(role = Role.Button) { choosing = true },
                art = { CountryFlag(country, 42.dp) }
            ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp)) }
        }
    }
}

/** A check when it is allowed, and otherwise the way to the setting. The text beside it says the same. */
@Composable
private fun Allowed(yes: Boolean) = Icon(
    if (yes) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
    contentDescription = null,
    tint = if (yes) DoneGreen else MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.size(26.dp)
)

@Composable
fun PrivacyPage(hasSession: Boolean, onSignOut: () -> Unit, onBack: () -> Unit) {
    SubPageScaffold(tr("Privacy & account"), onBack) {
        TermsList(Modifier.padding(horizontal = 16.dp))
        if (hasSession) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ActionRow(tr("Sign out"), tr("Remove the Discord login of the active profile from this phone"), onSignOut)
        }
    }
}

@Composable
private fun ActionRow(title: String, detail: String, onClick: () -> Unit) = ListItem(
    modifier = Modifier.clickable(onClick = onClick),
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    headlineContent = { Text(title) },
    supportingContent = { Text(detail) }
)

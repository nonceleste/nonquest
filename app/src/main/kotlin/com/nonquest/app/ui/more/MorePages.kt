package com.nonquest.app.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.discord.DiscordApp
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import com.nonquest.app.notice.Battery
import com.nonquest.app.quests.ClaimPlace
import com.nonquest.app.ui.common.ChoiceChip
import com.nonquest.app.ui.common.SubPageScaffold
import com.nonquest.app.ui.common.TermsList
import com.nonquest.app.ui.theme.LocalScreenChange

@Composable
fun AppearancePage(prefs: AppPrefs, onBack: () -> Unit) {
    val dark by prefs.darkTheme.collectAsStateWithLifecycle()
    val follow by prefs.followSystem.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val changeScreen = LocalScreenChange.current
    SubPageScaffold(tr("Appearance"), onBack) {
        SwitchRow(tr("Dark Mode"), tr("Switch between dark and light"), if (follow) systemDark else dark) { prefs.setFollowSystem(false); prefs.setDarkTheme(it) }
        SwitchRow(tr("Follow System"), tr("Match the dark mode setting of your phone"), follow) {
            if (it) prefs.setDarkTheme(systemDark)
            prefs.setFollowSystem(it)
        }
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(tr("Language")) },
            supportingContent = {
                Column {
                    Text(tr("Used for menus and notifications"))
                    Row(Modifier.padding(top = 10.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { language ->
                            ChoiceChip(language.label, language == AppLanguage.current) { if (language != AppLanguage.current) changeScreen { prefs.setLanguage(language) } }
                        }
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuestSettingsPage(prefs: AppPrefs, onBack: () -> Unit) {
    val place by prefs.claimPlace.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val installed = remember { DiscordApp.isInstalled(context) }
    var exempt by remember { mutableStateOf(Battery.isExempt(context)) }
    SubPageScaffold(tr("Quests"), onBack) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(tr("Where to claim")) },
            supportingContent = {
                Column {
                    Text(
                        when {
                            !installed -> tr("The Discord app is not installed, so claims open in nonquest.")
                            place == null -> tr("nonquest asks at your next claim and remembers the answer.")
                            else -> tr("Claims open there right away.")
                        }
                    )
                    FlowRow(Modifier.padding(top = 10.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null to tr("Ask me"), ClaimPlace.HERE to tr("In nonquest"), ClaimPlace.APP to tr("In the Discord app")).forEach { (choice, label) ->
                            ChoiceChip(label, place == choice) { prefs.setClaimPlace(choice) }
                        }
                    }
                }
            }
        )
        LifecycleResumeEffect(Unit) {
            exempt = Battery.isExempt(context)
            onPauseOrDispose {}
        }
        if (exempt) InfoRow(tr("Run with the screen off"), tr("Allowed. Your phone lets the queue go on."))
        else ActionRow(tr("Run with the screen off"), tr("Not allowed yet, so your phone may stop the queue. Tap to allow it.")) { Battery.ask(context) }
        InfoRow(tr("Use the same account"), tr("The Discord app can only claim for the account that is signed in there."))
    }
}

@Composable
fun PrivacyPage(hasSession: Boolean, onSignOut: () -> Unit, onBack: () -> Unit) {
    SubPageScaffold(tr("Privacy & Account"), onBack) {
        TermsList(Modifier.padding(horizontal = 16.dp))
        if (hasSession) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ActionRow(tr("Sign out"), tr("Remove the Discord login of the active profile from this phone"), onSignOut)
        }
    }
}

@Composable
private fun InfoRow(title: String, detail: String) = ListItem(
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    headlineContent = { Text(title) },
    supportingContent = { Text(detail) }
)

@Composable
private fun ActionRow(title: String, detail: String, onClick: () -> Unit) = ListItem(
    modifier = Modifier.clickable(onClick = onClick),
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    headlineContent = { Text(title) },
    supportingContent = { Text(detail) }
)

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) = ListItem(
    modifier = Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange),
    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    headlineContent = { Text(title) },
    supportingContent = { Text(detail) },
    trailingContent = { Switch(checked = checked, onCheckedChange = null) }
)

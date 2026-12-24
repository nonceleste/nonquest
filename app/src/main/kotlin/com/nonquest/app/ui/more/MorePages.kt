package com.nonquest.app.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.ChoiceChip
import com.nonquest.app.ui.common.SubPageScaffold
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

@Composable
fun QuestSettingsPage(prefs: AppPrefs, onBack: () -> Unit) {
    val claimHere by prefs.claimHere.collectAsStateWithLifecycle()
    SubPageScaffold(tr("Quests"), onBack) {
        SwitchRow(tr("Claim inside nonquest"), tr("On claims on Discord\u2019s page in nonquest. Off opens the Discord app when it is installed."), claimHere, prefs::setClaimHere)
        InfoRow(tr("Use the same account"), tr("The Discord app can only claim for the account that is signed in there."))
    }
}

@Composable
fun PrivacyPage(hasSession: Boolean, onSignOut: () -> Unit, onBack: () -> Unit) {
    SubPageScaffold(tr("Privacy & Account"), onBack) {
        InfoRow(tr("Account risk"), tr("Discord discourages quest automation. It can warn or restrict your account."))
        InfoRow(tr("Sign in"), tr("You sign in on Discord\u2019s own page. nonquest does not read or store your password or token."))
        InfoRow(tr("Stored data"), tr("Each profile keeps its own Discord session on this phone, apart from the others. nonquest has no server and sends no analytics."))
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

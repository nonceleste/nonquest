package com.nonquest.app.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.BuildConfig
import com.nonquest.app.R
import com.nonquest.app.accounts.Account
import com.nonquest.app.discord.DiscordApp
import com.nonquest.app.discord.SERVER_LINK
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.SubPageScaffold
import com.nonquest.app.ui.common.pressClickable
import com.nonquest.app.ui.quests.PlaceOption
import com.nonquest.app.ui.quests.ProfileFace
import com.nonquest.app.ui.quests.known
import com.nonquest.app.update.REPO
import com.nonquest.app.update.REPO_URL

private const val AUTHOR_URL = "https://github.com/nonceleste"
internal const val QUESTKU_URL = "https://github.com/norvramis/questku"
private const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
private const val FLAGS_URL = "https://github.com/HatScripts/circle-flags"
private const val FONT_URL = "https://github.com/googlefonts/NunitoSans"

/** [accounts] are the signed-in profiles, and [onOpenServer] opens the server inside nonquest with the picked one. */
@Composable
fun AboutPage(accounts: List<Account>, onOpenServer: (Account) -> Unit, onOpenPc: () -> Unit, onBack: () -> Unit) {
    val soon = tr("Coming soon")
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    val installed = remember { DiscordApp.isInstalled(context) }
    fun openOutside() {
        if (!installed || !DiscordApp.openServer(context)) runCatching { uriHandler.openUri(SERVER_LINK) }
    }
    if (choosing && accounts.isNotEmpty()) ServerDialog(accounts, installed, onHere = { choosing = false; onOpenServer(it) }, onOutside = { choosing = false; openOutside() }, onDismiss = { choosing = false })
    SubPageScaffold(tr("About"), onBack) {
        Column(
            Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                painterResource(R.drawable.nonquest_mark_mono),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(72.dp)
            )
            Text("nonquest", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(tr("Version %s", BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AboutHeader(tr("Community"))
        AboutRow(ImageVector.vectorResource(R.drawable.ic_discord), tr("Discord server"), tr("Ask, share ideas, and hear about new versions")) { if (accounts.isEmpty()) openOutside() else choosing = true }
        AboutRow(ImageVector.vectorResource(R.drawable.ic_telegram), tr("Telegram"), soon, dimmed = true)
        AboutRow(Icons.Outlined.Person, tr("Developer"), tr("nonquest by nonceleste. Copyright 2026."), AUTHOR_URL)
        AboutRow(Icons.Outlined.Code, tr("Source code"), REPO, REPO_URL)
        AboutRow(Icons.Outlined.Public, tr("nonquest for browsers"), "norvramis/questku", QUESTKU_URL)
        AboutDivider()
        AboutHeader(tr("Play on PC"))
        CategoryRow(Icons.Outlined.DesktopWindows, tr("Play on PC?"), tr("How to finish game quests on a computer"), onOpenPc)
        AboutDivider()
        AboutHeader(tr("Project"))
        AboutRow(Icons.Outlined.NewReleases, tr("Release notes"), tr("See what changed in each version"), "$REPO_URL/releases")
        AboutRow(Icons.Outlined.BugReport, tr("Report a problem"), tr("Open an issue on GitHub"), "$REPO_URL/issues")
        AboutRow(Icons.Outlined.Balance, tr("License"), tr("Free and open source under GPL-3.0, with no warranty."), LICENSE_URL)
        AboutRow(Icons.Outlined.VolunteerActivism, tr("If you reuse nonquest"), tr("Keep the original credit and link, mark your changes, share the source under GPL-3.0, and do not claim it as your own work."))
        AboutRow(Icons.Outlined.TextFields, tr("Font"), tr("Nunito Sans by The Nunito Sans Project Authors, SIL Open Font License 1.1."), FONT_URL)
        AboutRow(Icons.Outlined.Flag, tr("Flags"), tr("circle-flags by HatScripts, MIT License."), FLAGS_URL)
        AboutRow(Icons.Outlined.Gavel, tr("Independent project"), tr("nonquest is not affiliated with or endorsed by Discord."))
        Spacer(Modifier.height(16.dp))
    }
}

/** A server is joined by one account, so the user picks which one opens the invite. */
@Composable
private fun ServerDialog(accounts: List<Account>, installed: Boolean, onHere: (Account) -> Unit, onOutside: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    title = { Text(tr("Open the server where?")) },
    text = {
        // Only the profiles scroll, so a long list never hides the way out of nonquest.
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (accounts.size > 1) tr("In nonquest, which switches to the profile you pick") else tr("In nonquest"))
            Column(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(18.dp)).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                accounts.forEach { account ->
                    PlaceOption(account.title, account.known(), { onHere(account) }) { ProfileFace(account, 40.dp, dot = null, moves = false) }
                }
            }
            Text(tr("Outside nonquest"))
            if (installed) PlaceOption(ImageVector.vectorResource(R.drawable.ic_discord), tr("In the Discord app"), tr("With the account that is signed in there"), onOutside)
            else PlaceOption(Icons.AutoMirrored.Outlined.OpenInNew, tr("In the browser"), tr("With the account that is signed in there"), onOutside)
        }
    },
    confirmButton = {},
    dismissButton = { TextButton(onDismiss) { Text(tr("Cancel"), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
)

@Composable
internal fun AboutDivider() = HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
internal fun AboutHeader(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.secondary,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
)

@Composable
internal fun AboutRow(icon: ImageVector, title: String, detail: String, url: String? = null, dimmed: Boolean = false, onClick: (() -> Unit)? = null) {
    val uriHandler = LocalUriHandler.current
    val open = onClick ?: url?.let { { runCatching { uriHandler.openUri(it) }; Unit } }
    ListItem(
        modifier = (if (open == null) Modifier else Modifier.pressClickable(onClick = open))
            .graphicsLayer { alpha = if (dimmed) 0.55f else 1f },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(24.dp)) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(detail) },
        trailingContent = url?.let {
            { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = tr("Opens in browser"), modifier = Modifier.size(18.dp)) }
        }
    )
}

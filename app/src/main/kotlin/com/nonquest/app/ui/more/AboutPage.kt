package com.nonquest.app.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.BuildConfig
import com.nonquest.app.R
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.SubPageScaffold
import com.nonquest.app.ui.common.pressClickable
import com.nonquest.app.update.REPO
import com.nonquest.app.update.REPO_URL

private const val AUTHOR_URL = "https://github.com/nonceleste"
internal const val QUESTKU_URL = "https://github.com/norvramis/questku"
private const val LICENSE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"
private const val FONT_URL = "https://github.com/googlefonts/NunitoSans"

@Composable
fun AboutPage(prefs: AppPrefs, onOpenPc: () -> Unit, onBack: () -> Unit) {
    // Before the repository is public its rows are dimmed instead of opening a missing page.
    val public by prefs.repoPublic.collectAsStateWithLifecycle()
    val soon = tr("Coming soon")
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
        AboutRow(Icons.Outlined.Person, tr("Developer"), tr("nonquest by nonceleste. Copyright 2026."), AUTHOR_URL)
        AboutRow(Icons.Outlined.Code, tr("Source Code"), if (public) REPO else soon, REPO_URL.takeIf { public }, dimmed = !public)
        AboutRow(Icons.Outlined.Public, tr("nonquest for browsers"), "norvramis/questku", QUESTKU_URL)
        AboutDivider()
        AboutHeader(tr("Play on PC"))
        CategoryRow(Icons.Outlined.DesktopWindows, tr("Play on PC?"), tr("How to finish game quests on a computer"), onOpenPc)
        AboutDivider()
        AboutHeader(tr("Project"))
        AboutRow(Icons.Outlined.NewReleases, tr("Release Notes"), if (public) tr("See what changed in each version") else soon, "$REPO_URL/releases".takeIf { public }, dimmed = !public)
        AboutRow(Icons.Outlined.BugReport, tr("Report a Problem"), if (public) tr("Open an issue on GitHub") else soon, "$REPO_URL/issues".takeIf { public }, dimmed = !public)
        AboutRow(Icons.Outlined.Balance, tr("License"), tr("Free and open source under GPL-3.0, with no warranty."), LICENSE_URL)
        AboutRow(Icons.Outlined.VolunteerActivism, tr("If you reuse nonquest"), tr("Keep the original credit and link, mark what you changed, share your source under GPL-3.0, and do not present it as your own original work."))
        AboutRow(Icons.Outlined.TextFields, tr("Font"), tr("Nunito Sans by The Nunito Sans Project Authors, SIL Open Font License 1.1."), FONT_URL)
        AboutRow(Icons.Outlined.Forum, tr("Discord"), tr("nonquest is not affiliated with or endorsed by Discord."))
        Spacer(Modifier.height(16.dp))
    }
}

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
internal fun AboutRow(icon: ImageVector, title: String, detail: String, url: String? = null, dimmed: Boolean = false) {
    val uriHandler = LocalUriHandler.current
    ListItem(
        modifier = (if (url == null) Modifier else Modifier.pressClickable { runCatching { uriHandler.openUri(url) } })
            .graphicsLayer { alpha = if (dimmed) 0.55f else 1f },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(detail) },
        trailingContent = url?.let {
            { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = tr("Opens in browser"), modifier = Modifier.size(18.dp)) }
        }
    )
}

package com.nonquest.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr

private class Term(val icon: ImageVector, val title: String, val detail: String)

private fun terms() = listOf(
    Term(
        Icons.Outlined.WarningAmber, tr("Account risk"),
        tr("Discord does not allow quest automation. It warns accounts, also for Watch quests, and may limit their quest access or sign them out. Play and Stream quests carry more risk, because they run under the identity of Discord\u2019s desktop app. You accept this risk.")
    ),
    Term(Icons.Outlined.PersonOutline, tr("Your own account"), tr("Use nonquest only with accounts that belong to you.")),
    Term(Icons.Outlined.Lock, tr("Data and privacy"), tr("Your sign-in stays on this phone. nonquest does not store your password or token, and has no server and no analytics.")),
    Term(Icons.Outlined.Gavel, tr("License"), tr("nonquest is free under GPL-3.0, comes without warranty, and is not affiliated with Discord Inc."))
)

/** The icon at the start of a row in the welcome steps and the terms. */
@Composable
fun TileIcon(icon: ImageVector) = Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
}

/** What a user agrees to before the first start. It can be read again under Privacy & Account. */
@Composable
fun TermsList(modifier: Modifier = Modifier) = Column(modifier) {
    val scheme = MaterialTheme.colorScheme
    terms().forEachIndexed { index, term ->
        if (index > 0) HorizontalDivider(Modifier.padding(start = 58.dp), color = scheme.outlineVariant)
        Row(Modifier.padding(vertical = 15.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TileIcon(term.icon)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(term.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(term.detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
        if (index == 0) DiscordNotice(Modifier.padding(bottom = 18.dp))
    }
}

private const val POLICY_URL = "https://discord.com/safety/platform-manipulation-policy-explainer"

/** The message Discord really sends, word for word in English, so the risk is not only our claim. */
@Composable
private fun DiscordNotice(modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Discord sends this message to accounts"), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = NoticeGreen, modifier = Modifier.size(20.dp))
                Text(tr("Quest Activity Notice"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text(
                tr("Hey, we noticed some unusual Quest activity on your account. Quest rewards are meant for people who genuinely complete the tasks, such as playing a game or watching a video, and something didn\u2019t add up on our end. Relying on scripts, tools, or other methods to fake Quest completion is a violation of our Inauthentic Engagement policy."),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                tr("We\u2019re not taking any action from this warning, but if it keeps happening, we may need to limit your Quest access."),
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold
            )
        }
        HorizontalDivider(color = scheme.surfaceContainerHighest)
        Text(
            tr("Read Discord\u2019s policy"),
            style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = scheme.secondary,
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { runCatching { uriHandler.openUri(POLICY_URL) } }.heightIn(min = 44.dp).padding(horizontal = 14.dp, vertical = 12.dp)
        )
    }
}

private val NoticeGreen = Color(0xFF23A55A)

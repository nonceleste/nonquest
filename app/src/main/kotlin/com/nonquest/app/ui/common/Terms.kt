package com.nonquest.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr

private class Term(val icon: ImageVector, val title: String, val detail: String)

private fun terms() = listOf(
    Term(
        Icons.Outlined.WarningAmber, tr("Account risk"),
        tr("Discord does not allow quest automation and may warn, restrict, or sign out an account. Play and Stream quests carry more risk, because they run under the identity of Discord\u2019s desktop app. You accept this risk.")
    ),
    Term(Icons.Outlined.PersonOutline, tr("Your own account"), tr("Use nonquest only with accounts that belong to you.")),
    Term(Icons.Outlined.Lock, tr("Data and privacy"), tr("Your sign-in stays on this phone. nonquest does not store your password or token, and has no server and no analytics.")),
    Term(Icons.Outlined.Gavel, tr("License"), tr("nonquest is free under GPL-3.0, comes without warranty, and is not affiliated with Discord Inc."))
)

/** What a user agrees to before the first start. It can be read again under Privacy & Account. */
@Composable
fun TermsList(modifier: Modifier = Modifier) = Column(modifier) {
    val scheme = MaterialTheme.colorScheme
    terms().forEachIndexed { index, term ->
        if (index > 0) HorizontalDivider(Modifier.padding(start = 58.dp), color = scheme.outlineVariant)
        Row(Modifier.padding(vertical = 15.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(42.dp).background(scheme.surfaceContainer, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Icon(term.icon, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(term.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(term.detail, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

package com.nonquest.app.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.SubPageScaffold

private const val DISCORD_DOWNLOAD_URL = "https://discord.com/download"

/** How to finish a Play or Stream quest for real: join on the phone, play on the computer, claim on the phone. */
@Composable
fun PcPage(onBack: () -> Unit) {
    SubPageScaffold(tr("Play on PC"), onBack) {
        Column(
            Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 20.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Outlined.DesktopWindows, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(56.dp))
            Text(tr("Game quests run on a computer"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(
                tr("Discord counts play time only from its own app there. Your phone does the rest."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        AboutHeader(tr("What to do"))
        Steps(
            listOf(
                tr("On your phone, tap the quest and join it on Discord."),
                tr("On your computer, open the Discord app and sign in with the same account."),
                tr("Start the game of that quest and keep Discord open. For a Stream quest, also stream the game in a voice channel."),
                tr("Play until the time of the quest is full. Discord counts it by itself."),
                tr("Back on your phone, tap the refresh button. The quest moves to Ready to claim.")
            )
        )
        AboutDivider()
        AboutHeader(tr("Run quests on your PC"))
        AboutRow(Icons.Outlined.Public, "questku", tr("Our tool for Discord in your computer\u2019s browser. Its setup guide is on GitHub. Discord may sign you out or restrict your account for using it."), QUESTKU_URL)
        AboutDivider()
        AboutHeader(tr("Good to know"))
        AboutRow(Icons.Outlined.Download, tr("Get Discord for your computer"), "discord.com/download", DISCORD_DOWNLOAD_URL)
        AboutRow(Icons.Outlined.PhoneAndroid, tr("Why not on the phone?"), tr("Discord refuses play time that a phone reports. Pretending to be a computer can sign you out or get your account restricted, so nonquest does not do it."))
        AboutRow(Icons.Outlined.CardGiftcard, tr("Watch quests"), tr("These still run on your phone, also with the screen off."))
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Steps(steps: List<String>) = Column(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
) {
    steps.forEachIndexed { index, step ->
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("${index + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(24.dp), textAlign = TextAlign.Center)
            Text(step, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}

package com.nonquest.app.ui.quests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.i18n.indonesianStrings
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.AchievementResult
import com.nonquest.app.quests.ActivityDesk
import com.nonquest.app.quests.ActivityStep
import com.nonquest.app.quests.OpenPermission
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.subtitle
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.discordIcon

/** The question, the wait, and the result of an activity quest, over whatever screen is open. */
@Composable
fun ActivityDialogs(desk: ActivityDesk, onOpenDiscord: () -> Unit) {
    val step by desk.step.collectAsStateWithLifecycle()
    fun openDiscord() {
        desk.close()
        onOpenDiscord()
    }
    when (val shown = step) {
        null -> Unit
        is ActivityStep.Asking -> ConsentDialog(shown.quest, desk::allow, desk::close)
        is ActivityStep.Running -> RunningDialog(shown.activity)
        is ActivityStep.Leftover -> LeftoverDialog(tr("A permission may still be there"), null, shown.left, desk, ::openDiscord)
        is ActivityStep.Ended -> {
            val (title, detail) = shown.result.words(left = shown.left != null)
            if (shown.left != null) LeftoverDialog(title, detail, shown.left, desk, ::openDiscord) else EndDialog(title, detail, desk::close)
        }
    }
}

@Composable
private fun ConsentDialog(quest: Quest, onAllow: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    title = { Text(tr("Allow this activity?")) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr("%s needs a permission on your Discord account for a moment:", quest.subtitle()))
            listOf(
                tr("nonquest lets the activity read your basic profile and use its app commands and items."),
                tr("nonquest reports the achievement as done, all at once and without you playing it."),
                tr("nonquest takes the permission back.")
            ).forEachIndexed { index, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${index + 1}", color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                    Text(line)
                }
            }
            Text(tr("This breaks Discord\u2019s rules and can put your account at risk."), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        }
    },
    confirmButton = { ActionButton(onAllow, primary = true) { Text(tr("Allow and run")) } },
    dismissButton = { Later(tr("Cancel"), onDismiss) }
)

@Composable
private fun RunningDialog(activity: String) = AlertDialog(
    onDismissRequest = {},
    properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    title = { Text(tr("Running the activity")) },
    text = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
            Text(tr("Keep nonquest open until the permission of %s is taken back.", activity))
        }
    },
    confirmButton = {}
)

private fun AchievementResult.words(left: Boolean): Pair<String, String> = when (this) {
    is AchievementResult.Failed -> tr("The activity did not finish") to activityProblem(reason)
    is AchievementResult.Completed -> (if (left) tr("Sent, but the permission may still be there") else tr("Achievement sent")) to listOfNotNull(
        tr("The activity accepted it. The quest shows as ready to claim once Discord counts it."),
        if (left) null else if (revoked > 0) tr("The permission was taken back.") else tr("You had already allowed this activity before, so that older permission stays.")
    ).joinToString("\n\n")
}

@Composable
private fun EndDialog(title: String, detail: String, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    title = { Text(title) },
    text = { Text(detail) },
    confirmButton = { ActionButton(onClose, primary = true) { Text(tr("OK")) } }
)

/** Comes back at every start until the user says that the permission is gone. */
@Composable
private fun LeftoverDialog(title: String, detail: String?, left: OpenPermission, desk: ActivityDesk, onOpenDiscord: () -> Unit) = AlertDialog(
    onDismissRequest = desk::close,
    properties = DialogProperties(dismissOnClickOutside = false),
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    title = { Text(title) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            detail?.let { Text(it) }
            Text(tr("nonquest could not confirm that the permission of %s is gone from the Discord account of %s.", left.activity, left.profile), color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
            Text(tr("Remove it yourself in Discord: Settings, then Authorized Apps. On the web page that is under Connected Apps. It may have another name there."))
        }
    },
    confirmButton = { ActionButton(onOpenDiscord, primary = true, icon = discordIcon()) { Text(tr("Open Discord")) } },
    dismissButton = { Later(tr("Removed")) { desk.removed(left) } }
)

private const val SERVER_REFUSED = "Activity server returned HTTP "

/** Technical texts of Android or a server say nothing to the user, so only known reasons are shown. */
private fun activityProblem(reason: String): String = when {
    reason.startsWith(SERVER_REFUSED) -> tr("The activity refused the request (%s).", reason.removePrefix(SERVER_REFUSED))
    reason in indonesianStrings -> tr(reason)
    else -> tr("The activity did not work. Check your connection, then try again.")
}

@Composable
private fun Later(label: String, onClick: () -> Unit) = TextButton(onClick) { Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant) }

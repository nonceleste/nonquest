package com.nonquest.app.ui.quests

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nonquest.app.accounts.Account
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.ClaimPlace
import com.nonquest.app.ui.common.PickRow
import com.nonquest.app.ui.common.TileIcon
import com.nonquest.app.ui.common.TileLine
import com.nonquest.app.ui.common.ValueRow
import com.nonquest.app.ui.common.ValueSheet
import com.nonquest.app.ui.common.discordIcon

/** Where the rewards of this profile are claimed. The Discord app can only claim for the account that is signed in there, so each profile has its own answer. */
@Composable
fun ClaimPlaceRow(account: Account, onPick: (ClaimPlace?) -> Unit, modifier: Modifier = Modifier) {
    var choosing by rememberSaveable(account.id) { mutableStateOf(false) }
    val place = account.claimPlace
    if (choosing) {
        fun pick(value: ClaimPlace?) {
            choosing = false
            onPick(value)
        }
        ValueSheet(tr("Where to claim"), tr("For the profile %s. Other profiles have their own choice.", account.title), onDismiss = { choosing = false }) {
            Column(Modifier.selectableGroup()) {
                PickRow(tr("In nonquest"), tr("Discord\u2019s page opens here at the quest, and nonquest leads you to the next reward."), place == ClaimPlace.HERE, art = { TileIcon(Icons.Outlined.Language) }) { pick(ClaimPlace.HERE) }
                TileLine()
                PickRow(tr("In the Discord app"), tr("Sign in there as %s too, or the reward will not show.", account.handle.ifBlank { account.title }), place == ClaimPlace.APP, art = { TileIcon(discordIcon()) }) { pick(ClaimPlace.APP) }
                TileLine()
                PickRow(tr("Ask when claiming"), tr("nonquest asks at your next claim and remembers the answer."), place == null, art = { TileIcon(Icons.AutoMirrored.Outlined.HelpOutline) }) { pick(null) }
            }
        }
    }
    ValueRow(
        Icons.Rounded.Redeem, tr("Where to claim"), tr("Only for this profile"),
        when (place) {
            ClaimPlace.HERE -> tr("In nonquest")
            ClaimPlace.APP -> tr("Discord app")
            null -> tr("Ask")
        },
        marked = place != null, changeLabel = tr("Change where to claim"), modifier = modifier
    ) { choosing = true }
}

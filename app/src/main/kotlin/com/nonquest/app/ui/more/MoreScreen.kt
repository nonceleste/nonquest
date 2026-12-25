package com.nonquest.app.ui.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nonquest.app.R
import com.nonquest.app.i18n.tr
import com.nonquest.app.notice.Battery
import com.nonquest.app.notice.Notices
import com.nonquest.app.ui.common.barSpace

enum class MorePage(val route: String) {
    APPEARANCE("more/appearance"), QUESTS("more/quests"), PRIVACY("more/privacy"), PC("more/pc"), HELP("more/help"), ABOUT("more/about")
}

@Composable
fun MoreScreen(notices: Notices, onNavigate: (MorePage) -> Unit) {
    val context = LocalContext.current
    var notified by remember { mutableStateOf(notices.allowed) }
    var exempt by remember { mutableStateOf(Battery.isExempt(context)) }
    LifecycleResumeEffect(Unit) {
        notified = notices.allowed
        exempt = Battery.isExempt(context)
        onPauseOrDispose {}
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 32.dp), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.nonquest_mark_mono),
                contentDescription = "nonquest",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(68.dp)
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        if (!notified || !exempt) {
            Spacer(Modifier.height(10.dp))
            AboutHeader(tr("Not allowed yet"))
            if (!notified) CategoryRow(Icons.Outlined.NotificationsOff, tr("Notifications"), tr("Tap and allow them, or you will not see when quests finish."), notices::openSettings)
            if (!exempt) CategoryRow(Icons.Outlined.BatteryAlert, tr("Run with the screen off"), tr("Not allowed yet, so your phone may stop the queue. Tap to allow it.")) { Battery.ask(context) }
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        CategoryRow(Icons.Outlined.Palette, tr("Appearance"), tr("Dark mode, system theme, and language")) { onNavigate(MorePage.APPEARANCE) }
        CategoryRow(Icons.Outlined.SportsEsports, tr("Quests"), tr("Claims, notifications, and the screen off")) { onNavigate(MorePage.QUESTS) }
        CategoryRow(Icons.Outlined.Security, tr("Privacy & Account"), tr("Account risk, stored data, and sign out")) { onNavigate(MorePage.PRIVACY) }
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
        CategoryRow(Icons.Outlined.DesktopWindows, tr("Play on PC"), tr("How to finish game quests on a computer")) { onNavigate(MorePage.PC) }
        CategoryRow(Icons.AutoMirrored.Outlined.HelpOutline, tr("Help & Guide"), tr("Sign in, quests, and common problems")) { onNavigate(MorePage.HELP) }
        CategoryRow(Icons.Outlined.Info, tr("About"), tr("Version, license, and credits")) { onNavigate(MorePage.ABOUT) }
        Spacer(Modifier.height(barSpace()))
    }
}

@Composable
internal fun CategoryRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
        headlineContent = { Text(title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(subtitle) }
    )
}

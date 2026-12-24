package com.nonquest.app.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.BarHeight
import com.nonquest.app.ui.common.BarMargin

/** [picture] takes the place of the icon, such as the face of the active account. */
internal data class NavBarItem(val label: String, val selected: ImageVector, val unselected: ImageVector, val picture: String = "", val marked: Boolean = false)

/** A pill that floats over the screen. Only the open tab spells out its name. */
@Composable
internal fun FloatingNavBar(items: List<NavBarItem>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = BarMargin),
        contentAlignment = Alignment.Center
    ) {
        Row(
            Modifier.height(BarHeight).clip(CircleShape).background(scheme.surfaceContainer).border(1.dp, scheme.surfaceContainerHigh, CircleShape).padding(6.dp).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            items.forEachIndexed { index, item -> NavItem(item, index == selectedIndex) { onSelect(index) } }
        }
    }
}

@Composable
private fun NavItem(item: NavBarItem, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val back by animateColorAsState(if (selected) scheme.primary else Color.Transparent, label = "navBack")
    val ink by animateColorAsState(if (selected) scheme.onPrimary else scheme.onSurfaceVariant, label = "navInk")
    Row(
        Modifier.height(BarHeight - 12.dp).defaultMinSize(minWidth = 58.dp).clip(CircleShape).background(back)
            .selectable(selected, role = Role.Tab) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .semantics { if (!selected) contentDescription = item.label }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box {
            if (item.picture.isNotBlank()) AsyncImage(item.picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(28.dp).clip(CircleShape))
            else Icon(if (selected) item.selected else item.unselected, contentDescription = null, tint = ink, modifier = Modifier.size(25.dp))
            if (item.marked) {
                val news = tr("New version available")
                Box(Modifier.align(Alignment.TopEnd).size(9.dp).background(scheme.secondary, CircleShape).semantics { contentDescription = news })
            }
        }
        AnimatedVisibility(selected, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) {
            Text(item.label, color = ink, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 9.dp))
        }
    }
}

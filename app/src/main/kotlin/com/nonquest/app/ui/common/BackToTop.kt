package com.nonquest.app.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import kotlinx.coroutines.launch

/** From further down a list jumps to here first, so the way up never takes long. */
private const val NEAR_TOP = 6

@Composable
fun BackToTop(list: LazyListState, modifier: Modifier = Modifier, from: Int = 3) {
    val far by remember(list, from) { derivedStateOf { list.firstVisibleItemIndex >= from } }
    BackToTop(far, modifier) {
        if (list.firstVisibleItemIndex > NEAR_TOP) list.scrollToItem(NEAR_TOP)
        list.animateScrollToItem(0)
    }
}

/** For pages without a list: shows once a whole screen was scrolled away. */
@Composable
fun BackToTop(scroll: ScrollState, modifier: Modifier = Modifier) {
    val far by remember(scroll) { derivedStateOf { scroll.value > scroll.viewportSize * 0.7f } }
    BackToTop(far, modifier) { scroll.animateScrollTo(0) }
}

@Composable
private fun BackToTop(shown: Boolean, modifier: Modifier, onClick: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    AnimatedVisibility(shown, modifier, enter = scaleIn(initialScale = 0.6f) + fadeIn(), exit = scaleOut(targetScale = 0.6f) + fadeOut()) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(scheme.surfaceContainerHigh).border(1.dp, scheme.surfaceContainerHighest, CircleShape)
                .clickable(role = Role.Button) { scope.launch { onClick() } },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = tr("Back to the top"), tint = scheme.onSurface, modifier = Modifier.size(23.dp)) }
    }
}

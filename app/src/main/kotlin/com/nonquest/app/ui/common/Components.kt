package com.nonquest.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.nonquest.app.R
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.theme.BrandInk
import kotlinx.coroutines.delay

val BarHeight = 60.dp
val BarMargin = 14.dp

/** What the floating bar covers at the bottom of a tab, with a little air above it. */
@Composable
fun barSpace(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + BarMargin + BarHeight + 12.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabScaffold(title: String, tour: GuideHost.() -> GuideTour, actions: @Composable RowScope.() -> Unit = {}, showHelp: Boolean = true, header: @Composable () -> Unit = { Text(title, fontWeight = FontWeight.SemiBold) }, content: @Composable () -> Unit) {
    val guide = LocalGuide.current
    val welcomed by guide.welcomed.collectAsStateWithLifecycle()
    // The first tab is already here behind the welcome steps, so its tour waits until they are done.
    LaunchedEffect(welcomed) {
        delay(450)
        guide.showOnce(guide.tour())
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = header,
                actions = {
                    actions()
                    if (showHelp) IconButton(onClick = { guide.show(guide.tour()) }) {
                        Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = tr("Guide"))
                    }
                }
            )
        }
    ) { padding -> Box(Modifier.fillMaxSize().padding(padding)) { content() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubPageScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back")) }
                }
            )
        }
    ) { padding ->
        val scroll = rememberScrollState()
        Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
            // The last lines must be able to scroll out from under the button.
            Column(Modifier.fillMaxSize().verticalScroll(scroll).navigationBarsPadding().padding(bottom = if (scroll.maxValue > 0) 64.dp else 0.dp), content = content)
            BackToTop(scroll, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp))
        }
    }
}

/** Fills its place with a quest's picture. Discord makes these for a dark page, so what they leave open stays dark. */
@Composable
fun QuestPicture(url: String, modifier: Modifier = Modifier, alignment: Alignment = Alignment.Center) {
    Box(modifier.background(BrandInk), contentAlignment = Alignment.Center) {
        if (url.isBlank()) {
            Icon(painterResource(R.drawable.nonquest_mark_mono), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
        } else {
            AsyncImage(url, contentDescription = null, contentScale = ContentScale.Crop, alignment = alignment, modifier = Modifier.fillMaxSize())
        }
    }
}

val ButtonShape = RoundedCornerShape(50)

/** Every button of the app that does something. Only destructive ones are red. */
@Composable
fun ActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    danger: Boolean = false,
    /** The second choice beside a primary button, as light as on Discord's quest cards. */
    bright: Boolean = false,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 44.dp) {
        Button(
            onClick = onClick,
            enabled = enabled,
            shape = ButtonShape,
            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (danger) scheme.error else if (primary) scheme.primary else if (bright) scheme.onSurface else scheme.surfaceContainerHighest,
                contentColor = if (danger) scheme.onError else if (primary) scheme.onPrimary else if (bright) scheme.surface else scheme.onSurface
            ),
            contentPadding = contentPadding,
            modifier = modifier.heightIn(min = 44.dp)
        ) {
            icon?.let { Icon(it, contentDescription = null, modifier = Modifier.padding(end = 7.dp).size(19.dp)) }
            content()
        }
    }
}

/** A small action beside a main button. */
@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp).clip(ButtonShape)
            .background(scheme.surfaceContainerHighest)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = scheme.onSurface, modifier = Modifier.size(21.dp)) }
}

@Composable
fun discordIcon(): ImageVector = ImageVector.vectorResource(R.drawable.ic_discord)

/** The one main step of a screen or sheet. */
@Composable
fun WideButton(label: String, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) =
    ActionButton(onClick, modifier.fillMaxWidth().heightIn(min = 52.dp), primary = primary, enabled = enabled, icon = icon) {
        Text(label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }

/** One of a few choices side by side. The chosen one is blue. */
@Composable
fun ChoiceChip(label: String, picked: Boolean, modifier: Modifier = Modifier, count: Int? = null, enabled: Boolean = true, role: Role = Role.RadioButton, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (picked) scheme.onPrimary else scheme.onSurface
    val touch = if (role == Role.Checkbox) Modifier.toggleable(picked, enabled, role) { onClick() } else Modifier.selectable(picked, enabled, role, onClick)
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (picked) scheme.primary else scheme.surfaceContainer)
            .then(touch)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink)
        count?.let { Text(it.toString(), style = MaterialTheme.typography.labelLarge, color = ink.copy(alpha = 0.75f)) }
    }
}

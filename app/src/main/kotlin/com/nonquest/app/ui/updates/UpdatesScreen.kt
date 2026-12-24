package com.nonquest.app.ui.updates

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.BuildConfig
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.GuideTarget
import com.nonquest.app.ui.common.GuideTour
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.SpotlightShape
import com.nonquest.app.ui.common.TabScaffold
import com.nonquest.app.ui.common.WideButton
import com.nonquest.app.ui.common.barSpace
import com.nonquest.app.ui.common.guideTarget
import com.nonquest.app.ui.common.pressClickable
import com.nonquest.app.update.REPO
import com.nonquest.app.update.Release
import com.nonquest.app.update.UpdateState
import com.nonquest.app.update.UpdateStep
import com.nonquest.app.update.Updater
import com.nonquest.app.update.highlights
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun UpdatesScreen(updater: Updater) {
    val state by updater.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    val idle = state.step == UpdateStep.IDLE

    TabScaffold(
        title = tr("Updates"),
        tour = {
            GuideTour("updates", listOf(
                step(GuideTarget.CHECK, tr("Check for updates"), tr("Tap here to look for the newest version. nonquest also looks once a day."), SpotlightShape.CIRCLE),
                step(GuideTarget.UPDATE, tr("Install a new version"), tr("A new version shows here with its notes. Android asks you before it installs."), corner = 16f)
            ))
        },
        actions = {
            IconButton(onClick = { updater.check() }, enabled = idle, modifier = Modifier.guideTarget(GuideTarget.CHECK)) {
                Icon(Icons.Rounded.Refresh, contentDescription = tr("Check for updates"))
            }
        }
    ) {
        Column(Modifier.fillMaxSize()) {
            if (state.step == UpdateStep.DOWNLOADING) Progress(tr("Downloading %s%", (state.progress * 100).toInt()), state.progress)
            if (state.step == UpdateStep.VERIFYING) Progress(tr("Checking the download"), null)
            val release = state.release
            when {
                state.step == UpdateStep.CHECKING -> Checking()
                release == null -> NoUpdate(state) { updater.check() }
                else -> Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = barSpace()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    state.problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface) }
                    UpdateCard(release, state, Modifier.guideTarget(GuideTarget.UPDATE), onInstall = { updater.install(activity) }, onDownload = { confirm = true })
                }
            }
        }
    }

    state.release?.takeIf { confirm }?.let { release ->
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 0.dp,
            title = { Text(tr("Install the update?")) },
            text = { Text(tr("nonquest downloads %s and closes while Android installs it. A running quest pauses, and you can resume it afterwards.", release.tag)) },
            confirmButton = { ActionButton({ confirm = false; updater.download(activity) }, primary = true, icon = Icons.Rounded.Download) { Text(tr("Download")) } },
            dismissButton = { TextButton({ confirm = false }) { Text(tr("Cancel"), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        )
    }
}

@Composable
private fun Progress(label: String, value: Float?) = Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
    if (value == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator(progress = { value }, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(4.dp))
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Checking() = Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        MorphingBlobLoader(MaterialTheme.colorScheme.primary, Modifier.size(64.dp))
        Text(tr("Checking for updates"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NoUpdate(state: UpdateState, onCheck: () -> Unit) = Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.guideTarget(GuideTarget.UPDATE), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(
            if (state.upToDate) Icons.Rounded.CheckCircle else Icons.Outlined.NewReleases,
            contentDescription = null,
            tint = if (state.upToDate) scheme.secondary else scheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(48.dp)
        )
        Text(
            state.problem ?: state.notice ?: if (state.upToDate) tr("You have the newest version") else tr("No recent updates"),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Text(tr("Installed version %s", BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        ActionButton(onCheck, icon = Icons.Rounded.Refresh) { Text(tr("Check now")) }
    }
}

@Composable
private fun UpdateCard(release: Release, state: UpdateState, modifier: Modifier, onInstall: () -> Unit, onDownload: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(true) }
    val notes = remember(release) { release.highlights() }
    val turn by animateFloatAsState(if (open) 180f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "updateChevron")
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scheme.surfaceContainer)) {
        Row(
            Modifier.fillMaxWidth().pressClickable(haptic = true) { open = !open }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(release.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("github.com/$REPO", style = MaterialTheme.typography.labelSmall, color = scheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tr("Version %s is ready to install", release.tag), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = if (open) tr("Collapse") else tr("Expand"),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = turn }
            )
        }
        AnimatedVisibility(open, enter = Motion.folderEnter(), exit = Motion.folderExit()) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider(color = scheme.outlineVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetaTile(tr("Installed"), BuildConfig.VERSION_NAME, Modifier.weight(1f))
                    MetaTile(tr("Update"), release.tag, Modifier.weight(1f), accent = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetaTile(tr("Released"), releaseDate(release.publishedAt), Modifier.weight(1f))
                    MetaTile(tr("Size"), "%.1f MB".format(Locale.US, (release.apk?.size ?: 0) / 1_048_576f), Modifier.weight(1f))
                }
                notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
                state.notice?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.secondary) }
                val ready = state.file != null
                WideButton(if (ready) tr("Install") else tr("Download and install"), enabled = state.step == UpdateStep.IDLE, icon = Icons.Rounded.Download, onClick = if (ready) onInstall else onDownload)
            }
        }
    }
}

@Composable
private fun MetaTile(label: String, value: String, modifier: Modifier, accent: Boolean = false) = Column(
    modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.background).padding(horizontal = 10.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp)
) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    Text(
        value,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = if (accent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

private fun releaseDate(iso: String?): String = runCatching {
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag(AppLanguage.current.code)).format(Instant.parse(iso).atZone(ZoneId.systemDefault()))
}.getOrDefault("-")

@Composable
private fun MorphingBlobLoader(
    color: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "updateBlob")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blobPhase"
    )
    val rotDeg by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "blobRot"
    )
    val path = remember { Path() }
    val samples = 72
    val angles = remember { FloatArray(samples) { i -> (i * 2.0 * PI / samples).toFloat() } }
    val cosTable = remember { FloatArray(samples) { i -> cos(angles[i]) } }
    val sinTable = remember { FloatArray(samples) { i -> sin(angles[i]) } }
    val xs = remember { FloatArray(samples) }
    val ys = remember { FloatArray(samples) }

    Canvas(
        modifier = modifier.graphicsLayer { rotationZ = rotDeg }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val baseR = size.minDimension * 0.36f
        val p1 = phase
        val p2 = phase * 2f
        val p3 = -phase * 3f

        for (i in 0 until samples) {
            val angle = angles[i]
            val mod = 1f +
                0.14f * sin(angle * 3f + p1) +
                0.09f * cos(angle * 5f + p2) +
                0.05f * sin(angle * 2f + p3)
            val r = baseR * mod
            xs[i] = cx + cosTable[i] * r
            ys[i] = cy + sinTable[i] * r
        }

        path.reset()
        path.moveTo((xs[samples - 1] + xs[0]) / 2f, (ys[samples - 1] + ys[0]) / 2f)
        for (i in 0 until samples) {
            val next = if (i + 1 == samples) 0 else i + 1
            path.quadraticTo(xs[i], ys[i], (xs[i] + xs[next]) / 2f, (ys[i] + ys[next]) / 2f)
        }
        path.close()
        drawPath(path = path, color = color)
    }
}

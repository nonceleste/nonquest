package com.nonquest.app.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nonquest.app.discord.StatusButton
import com.nonquest.app.i18n.tr
import com.nonquest.app.status.GameStatus
import com.nonquest.app.status.MAX_BUTTONS
import com.nonquest.app.status.MAX_LABEL_CHARS
import com.nonquest.app.status.MAX_LINK_CHARS
import com.nonquest.app.status.cleanLink
import com.nonquest.app.ui.common.WideButton
import com.nonquest.app.ui.common.pressClickable

private val SlotShape = RoundedCornerShape(10.dp)

/** The buttons the way Discord shows them. A tap changes one, and the dashed place adds one. */
@Composable
fun StatusButtons(game: GameStatus, onChange: (GameStatus) -> Unit) {
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        game.buttons.forEachIndexed { index, button ->
            Slot(Modifier.background(scheme.surfaceContainerHighest), { editing = index }) {
                Text(button.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (game.buttons.size < MAX_BUTTONS) Slot(
            Modifier.drawBehind {
                val line = 1.5.dp.toPx()
                drawRoundRect(
                    scheme.outline, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(10.dp.toPx()),
                    Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
                )
            },
            { editing = game.ownButtons.size }
        ) { Icon(Icons.Rounded.Add, contentDescription = tr("Add a button"), tint = scheme.onSurfaceVariant) }
    }
    editing?.let { index ->
        ButtonSheet(game.ownButtons.getOrNull(index), onDismiss = { editing = null }) {
            onChange(game.withButton(index, it))
            editing = null
        }
    }
}

@Composable
private fun RowScope.Slot(look: Modifier, onClick: () -> Unit, content: @Composable () -> Unit) = Box(
    Modifier.weight(1f).pressClickable(onClick = onClick).clip(SlotShape).then(look).heightIn(min = 44.dp).padding(horizontal = 10.dp),
    contentAlignment = Alignment.Center
) { content() }

/** Null removes the button. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ButtonSheet(saved: StatusButton?, onDismiss: () -> Unit, onSave: (StatusButton?) -> Unit) {
    var label by remember { mutableStateOf(saved?.label.orEmpty()) }
    var link by remember { mutableStateOf(saved?.url.orEmpty()) }
    val clean = cleanLink(link)
    val wrong = link.isNotBlank() && clean == null
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (saved == null) tr("Add a button") else tr("Change the button"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                label, { label = it.take(MAX_LABEL_CHARS) }, Modifier.fillMaxWidth(), label = { Text(tr("Button text")) }, placeholder = { Text(tr("Watch my stream")) }, singleLine = true, shape = RoundedCornerShape(12.dp)
            )
            OutlinedTextField(
                link, { link = it.take(MAX_LINK_CHARS) }, Modifier.fillMaxWidth(), label = { Text(tr("Button link (https)")) }, placeholder = { Text("https://www.youtube.com") }, singleLine = true, isError = wrong, shape = RoundedCornerShape(12.dp),
                supportingText = if (wrong) ({ Text(tr("Use a full link that starts with https.")) }) else null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
            WideButton(tr("Save"), enabled = label.isNotBlank() && clean != null && (saved == null || label.trim() != saved.label || clean != saved.url)) { clean?.let { onSave(StatusButton(label.trim(), it)) } }
            if (saved != null) WideButton(tr("Remove the button"), primary = false) { onSave(null) }
        }
    }
}

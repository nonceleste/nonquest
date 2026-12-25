package com.nonquest.app.ui.quests

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.nonquest.app.accounts.Accounts
import com.nonquest.app.accounts.MAX_NAME_CHARS
import com.nonquest.app.discord.tokenConsoleSnippet
import com.nonquest.app.discord.cleanToken
import com.nonquest.app.discord.isLockedToken
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.Motion

@Composable
fun RenameDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(tr("Rename profile")) },
        text = { NameField(name) { name = it } },
        confirmButton = { ActionButton({ onConfirm(name) }, primary = true, enabled = Accounts.cleanName(name) != null && name.trim() != initial.trim()) { Text(tr("Save")) } },
        dismissButton = { CancelButton(onDismiss) }
    )
}

/** Without a token the user signs in on Discord's page. */
@Composable
fun NewProfileDialog(suggested: String, onConfirm: (name: String, token: String?) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    // Not saveable, because Android would write it into the saved state of the app.
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(tr("New profile")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                NameField(name, suggested) { name = it }
                TokenField(tr("Token (optional)"), tr("Leave this empty to sign in on Discord\u2019s page."), token) { token = it }
            }
        },
        confirmButton = {
            ActionButton({ onConfirm(name, cleanToken(token)) }, primary = true, enabled = token.isBlank() || cleanToken(token) != null) { Text(tr("Create")) }
        },
        dismissButton = { CancelButton(onDismiss) }
    )
}

@Composable
fun TokenDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(tr("Sign in with a token")) },
        text = { TokenField(tr("Token"), null, token) { token = it } },
        confirmButton = { ActionButton({ cleanToken(token)?.let(onConfirm) }, primary = true, enabled = cleanToken(token) != null) { Text(tr("Sign in")) } },
        dismissButton = { CancelButton(onDismiss) }
    )
}

@Composable
private fun NameField(value: String, suggested: String = "", onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(it.take(MAX_NAME_CHARS)) }, Modifier.fillMaxWidth(), label = { Text(tr("Profile name")) }, singleLine = true, shape = RoundedCornerShape(12.dp),
    visualTransformation = nameWhenEmpty(suggested, MaterialTheme.colorScheme.onSurfaceVariant)
)

/** A placeholder would stay hidden behind the label until the field is tapped. */
private fun nameWhenEmpty(suggested: String, color: Color) = VisualTransformation { typed ->
    if (typed.isNotEmpty()) TransformedText(typed, OffsetMapping.Identity)
    else TransformedText(AnnotatedString(suggested, SpanStyle(color)), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = 0
        override fun transformedToOriginal(offset: Int) = 0
    })
}

@Composable
private fun TokenField(label: String, hint: String?, value: String, onChange: (String) -> Unit) {
    val wrong = value.isNotBlank() && cleanToken(value) == null
    var shown by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value, { onChange(it.take(MAX_TOKEN_CHARS)) }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, isError = wrong, shape = RoundedCornerShape(12.dp),
            visualTransformation = if (shown) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailingIcon = { IconButton({ shown = !shown }) { Icon(if (shown) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = if (shown) tr("Hide the token") else tr("Show the token")) } }
        )
        (if (isLockedToken(value)) tr("This is the locked form from Discord\u2019s computer app. It does not work on other devices.") else if (wrong) tr("This is not a Discord token.") else hint)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Text(
            tr("A token opens the whole account. Use only your own and never share it. nonquest hands it to Discord\u2019s page and does not store it."),
            style = MaterialTheme.typography.bodySmall
        )
        TextButton({ guide = !guide }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.HelpOutline, contentDescription = null)
                Text(tr("How to get a token"))
            }
        }
        AnimatedVisibility(visible = guide, enter = Motion.folderEnter(), exit = Motion.folderExit()) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    tr("On a PC or laptop, open discord.com in a browser and sign in. Press F12 (or Ctrl+Shift+I), open Console, type allow pasting if asked, and run the command below to copy your token."),
                    style = MaterialTheme.typography.bodySmall
                )
                val snippet = tokenConsoleSnippet()
                Text(
                    snippet,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ActionButton({ clipboard.setText(AnnotatedString(snippet)); copied = true }, primary = false, icon = Icons.Outlined.ContentCopy) {
                    Text(if (copied) tr("Copied") else tr("Copy"))
                }
                Text(
                    tr("Or open Network in F12, pick an api request, and copy the authorization header."),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private const val MAX_TOKEN_CHARS = 200

@Composable
fun ConfirmDialog(title: String, detail: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false, cancel: Boolean = true, dismissLabel: String = tr("Cancel")) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(title) },
        text = { Text(detail) },
        confirmButton = { ActionButton(onConfirm, primary = true, danger = danger) { Text(confirm) } },
        dismissButton = { if (cancel) CancelButton(onDismiss, dismissLabel) }
    )
}

@Composable
private fun CancelButton(onClick: () -> Unit, label: String = tr("Cancel")) = TextButton(onClick) { Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant) }

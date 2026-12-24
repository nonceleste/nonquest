package com.nonquest.app.ui.quests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.nonquest.app.accounts.Accounts
import com.nonquest.app.accounts.MAX_NAME_CHARS
import com.nonquest.app.discord.cleanToken
import com.nonquest.app.discord.isLockedToken
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.ActionButton

@Composable
fun RenameDialog(initial: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(tr("Rename profile")) },
        text = { NameField(name) { name = it } },
        confirmButton = { ActionButton({ onConfirm(name) }, primary = true, enabled = Accounts.cleanName(name) != null) { Text(tr("Save")) } },
        dismissButton = { CancelButton(onDismiss) }
    )
}

/** Without a token the user signs in on Discord's page. */
@Composable
fun NewProfileDialog(initial: String, onConfirm: (name: String, token: String?) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    // Not saveable, because Android would write it into the saved state of the app.
    var token by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(tr("New profile")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                NameField(name) { name = it }
                TokenField(tr("Token (optional)"), tr("Leave this empty to sign in on Discord\u2019s page."), token) { token = it }
            }
        },
        confirmButton = {
            ActionButton({ onConfirm(name, cleanToken(token)) }, primary = true, enabled = Accounts.cleanName(name) != null && (token.isBlank() || cleanToken(token) != null)) { Text(tr("Create")) }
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
private fun NameField(value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(it.take(MAX_NAME_CHARS)) }, Modifier.fillMaxWidth(), label = { Text(tr("Profile name")) }, singleLine = true, shape = RoundedCornerShape(12.dp)
)

@Composable
private fun TokenField(label: String, hint: String?, value: String, onChange: (String) -> Unit) {
    val wrong = value.isNotBlank() && cleanToken(value) == null
    var shown by remember { mutableStateOf(false) }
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

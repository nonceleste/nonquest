package com.nonquest.app.ui.quests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.nonquest.app.accounts.Accounts
import com.nonquest.app.accounts.MAX_NAME_CHARS
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.PillButton

@Composable
fun AccountNameDialog(title: String, detail: String?, initial: String, confirm: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                detail?.let { Text(it) }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME_CHARS) },
                    label = { Text(tr("Profile name")) },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            PillButton({ onConfirm(name) }, primary = true, enabled = Accounts.cleanName(name) != null) { Text(confirm) }
        },
        dismissButton = { CancelButton(onDismiss) }
    )
}

@Composable
fun ConfirmDialog(title: String, detail: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false, cancel: Boolean = true) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(title) },
        text = { Text(detail) },
        confirmButton = { PillButton(onConfirm, primary = true, danger = danger) { Text(confirm) } },
        dismissButton = { if (cancel) CancelButton(onDismiss) }
    )
}

@Composable
private fun CancelButton(onClick: () -> Unit) = TextButton(onClick) { Text(tr("Cancel"), color = MaterialTheme.colorScheme.onSurfaceVariant) }

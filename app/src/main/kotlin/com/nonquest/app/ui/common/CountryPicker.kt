package com.nonquest.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.normalizeCountryCode
import java.text.Collator
import java.util.Locale

private class Country(val code: String, val name: String, val quests: Int?)

fun countryName(code: String): String {
    val clean = normalizeCountryCode(code)
    return if (clean.isEmpty()) tr("Unknown country") else Locale.Builder().setRegion(clean).build().getDisplayCountry(Locale.forLanguageTag(AppLanguage.current.code))
}

/** The round flag of a country, or a globe when there is none. */
@Composable
fun CountryFlag(code: String, size: Dp) {
    val scheme = MaterialTheme.colorScheme
    val clean = normalizeCountryCode(code)
    var missing by remember(clean) { mutableStateOf(clean.isEmpty()) }
    Box(Modifier.size(size).clip(CircleShape).background(scheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        if (missing) Icon(Icons.Outlined.Language, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(size * 0.6f))
        else AsyncImage("file:///android_asset/flags/${clean.lowercase(Locale.ROOT)}.webp", contentDescription = null, onError = { missing = true }, modifier = Modifier.fillMaxSize())
    }
}

/** An empty code follows the phone. With [count], the countries with the most quests come first. */
@Composable
fun CountryDialog(chosen: String, count: ((String) -> Int)? = null, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val phone = remember { normalizeCountryCode(Locale.getDefault().country) }
    val countries = remember(AppLanguage.current, count) {
        val byName = compareBy<Country, String>(Collator.getInstance(Locale.forLanguageTag(AppLanguage.current.code))) { it.name }
        Locale.getISOCountries().map { Country(it, countryName(it), count?.invoke(it)) }.sortedWith(compareByDescending<Country> { it.quests ?: 0 }.then(byName))
    }
    val found = countries.filter { it.name.contains(query.trim(), ignoreCase = true) || it.code.equals(query.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(tr("Your country")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    query, { query = it.take(40) }, Modifier.fillMaxWidth(), placeholder = { Text(tr("Search countries")) }, singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) }, shape = RoundedCornerShape(12.dp)
                )
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                    if (query.isBlank()) item(key = "phone") {
                        CountryRow(phone, null, if (phone.isEmpty()) tr("Follow the phone") else tr("Follow the phone (%s)", countryName(phone)), chosen.isEmpty()) { onPick("") }
                    }
                    items(found, key = { it.code }) { CountryRow(it.code, it.quests, it.name, it.code == chosen) { onPick(it.code) } }
                    if (found.isEmpty()) item(key = "none") { Text(tr("No country matches \"%s\".", query.trim()), Modifier.padding(vertical = 14.dp)) }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(tr("Close"), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    )
}

@Composable
private fun CountryRow(code: String, quests: Int?, name: String, picked: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(picked, role = Role.RadioButton, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp)
) {
    CountryFlag(code, 34.dp)
    Text(name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
    quests?.let { Text(if (it == 1) tr("1 quest") else tr("%s quests", it), style = MaterialTheme.typography.bodySmall) }
    if (picked) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
}

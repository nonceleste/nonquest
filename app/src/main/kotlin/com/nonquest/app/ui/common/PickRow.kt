package com.nonquest.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.R
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr

/** A row laid out like the terms of use: a picture, what it is, and a mark at the end. */
@Composable
fun TileRow(title: String, detail: String, modifier: Modifier = Modifier, art: @Composable () -> Unit, mark: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(modifier).padding(vertical = 15.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp)
) {
    art()
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    mark()
}

/** Starts where the text of a [TileRow] starts. */
@Composable
fun TileLine() = HorizontalDivider(Modifier.padding(start = 58.dp), color = MaterialTheme.colorScheme.outlineVariant)

/** One of several choices, of which exactly one is picked. */
@Composable
fun PickRow(title: String, detail: String, picked: Boolean, enabled: Boolean = true, art: @Composable () -> Unit, onClick: () -> Unit) =
    TileRow(title, detail, Modifier.alpha(if (enabled) 1f else 0.45f).selectable(picked, enabled, Role.RadioButton, onClick), art) { PickMark(picked) }

@Composable
private fun PickMark(picked: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val fill by animateColorAsState(if (picked) scheme.primary else Color.Transparent, tween(Motion.Short), label = "pick")
    Box(Modifier.size(26.dp).background(fill, CircleShape).border(2.dp, if (picked) scheme.primary else scheme.outline, CircleShape), contentAlignment = Alignment.Center) {
        if (picked) Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(17.dp))
    }
}

/** Each language describes itself in its own words, so it can be found from any other. */
@Composable
fun LanguagePicker(onPick: (AppLanguage) -> Unit) = Column(Modifier.selectableGroup()) {
    AppLanguage.entries.forEachIndexed { index, language ->
        if (index > 0) TileLine()
        val (flag, detail) = when (language) {
            AppLanguage.ENGLISH -> R.drawable.ic_flag_gb to "Menus, help, and notifications in English"
            AppLanguage.INDONESIAN -> R.drawable.ic_flag_id to "Menu, bantuan, dan notifikasi dalam bahasa Indonesia"
        }
        val shape = RoundedCornerShape(13.dp)
        PickRow(
            language.label, detail, language == AppLanguage.current,
            art = { Image(painterResource(flag), contentDescription = null, modifier = Modifier.size(42.dp).clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) }
        ) { if (language != AppLanguage.current) onPick(language) }
    }
}

@Composable
fun LookPicker(prefs: AppPrefs) {
    val dark by prefs.darkTheme.collectAsStateWithLifecycle()
    val follow by prefs.followSystem.collectAsStateWithLifecycle()
    Column(Modifier.selectableGroup()) {
        PickRow(tr("Dark"), tr("Black background, easy on the eyes at night"), !follow && dark, art = { TileIcon(Icons.Outlined.DarkMode) }) { prefs.setFollowSystem(false); prefs.setDarkTheme(true) }
        TileLine()
        PickRow(tr("Light"), tr("White background, easy to read in daylight"), !follow && !dark, art = { TileIcon(Icons.Outlined.LightMode) }) { prefs.setFollowSystem(false); prefs.setDarkTheme(false) }
        TileLine()
        PickRow(tr("Follow the phone"), tr("Changes with your system setting"), follow, art = { TileIcon(Icons.Outlined.PhoneAndroid) }) { prefs.setFollowSystem(true) }
    }
}

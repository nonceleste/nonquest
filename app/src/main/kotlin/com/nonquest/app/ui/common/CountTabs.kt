package com.nonquest.app.ui.common

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** Tabs with how much each holds. A null count shows only the name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountTabs(tabs: List<Pair<String, Int?>>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    SecondaryTabRow(
        selectedTabIndex = selected,
        containerColor = Color.Transparent,
        divider = { HorizontalDivider(color = scheme.outlineVariant) },
        modifier = modifier
    ) {
        tabs.forEachIndexed { index, (name, count) ->
            Tab(
                selected = index == selected,
                onClick = { onSelect(index) },
                selectedContentColor = scheme.onBackground,
                unselectedContentColor = scheme.onSurfaceVariant
            ) {
                Text(
                    buildAnnotatedString {
                        append(name)
                        if (count != null) withStyle(SpanStyle(color = scheme.onSurfaceVariant)) { append(" $count") }
                    },
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 14.dp)
                )
            }
        }
    }
}

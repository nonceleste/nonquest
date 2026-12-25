package com.nonquest.app.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.nonquest.app.i18n.tr
import com.nonquest.app.status.Game
import com.nonquest.app.status.PhoneGame
import com.nonquest.app.status.StatusDesk
import com.nonquest.app.status.searchGames
import com.nonquest.app.status.withStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The games on this phone first, and every game Discord knows once the user searches. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamesPage(desk: StatusDesk, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val games by desk.library.games.collectAsStateWithLifecycle()
    val failed by desk.library.failed.collectAsStateWithLifecycle()
    LaunchedEffect(desk) { desk.library.load() }
    val installed by produceState<List<PhoneGame>?>(null, games) { value = desk.library.installed() }
    val found by produceState<List<Game>?>(null, games, query) {
        val all = games
        if (query.isBlank() || all == null) {
            value = null
            return@produceState
        }
        delay(150)
        val known = withContext(Dispatchers.Default) { searchGames(all, query) }
        if (known.isNotEmpty()) value = known
        delay(350)
        value = withStore(known, desk.library.fromStore(query), query)
    }
    val packages = LocalContext.current.packageManager
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = { Text(tr("Pick a game"), fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back")) } }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).imePadding()) {
            OutlinedTextField(
                query, { query = it.take(80) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text(tr("Search all games")) }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) }, shape = RoundedCornerShape(12.dp)
            )
            Text(tr("Searches Discord\u2019s list and the App Store."), Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(vertical = 12.dp)) {
                when {
                    query.isBlank() -> {
                        item(key = "title") { Text(tr("Installed on this phone"), Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
                        if (installed?.isEmpty() == true) item(key = "none") { Hint(tr("No games were found on this phone.")) }
                        items(installed.orEmpty(), key = { it.packageName }) { game ->
                            GameRow(game.label, runCatching { packages.getApplicationIcon(game.packageName) }.getOrNull()) { desk.pick(game); onBack() }
                        }
                    }
                    found == null && games != null -> item(key = "searching") { Hint(tr("Searching")) }
                    games == null -> item(key = "wait") { Hint(if (failed) tr("The list of games did not load. Check your connection.") else tr("Loading the list of games")) }
                    found?.isEmpty() == true -> item(key = "nothing") { Hint(tr("No game matches \"%s\". You can type its name yourself on the page before.", query.trim())) }
                    else -> items(found.orEmpty(), key = { it.id }) { game -> GameRow(game.name, art(desk, game).ifBlank { null }) { desk.pick(game); onBack() } }
                }
            }
        }
    }
}

/** The poster shows at once, and the complete picture replaces it. */
@Composable
private fun art(desk: StatusDesk, game: Game): String {
    val image by produceState(game.image, game.id) {
        delay(200)
        value = desk.library.artOf(game)
    }
    return image
}

@Composable
private fun Hint(text: String) = Text(text, Modifier.padding(horizontal = 16.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun GameRow(name: String, picture: Any?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(24.dp))
        if (picture != null) AsyncImage(picture, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
    Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

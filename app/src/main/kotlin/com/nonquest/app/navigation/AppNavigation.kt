package com.nonquest.app.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.nonquest.app.AppPrefs
import com.nonquest.app.accounts.Account
import com.nonquest.app.accounts.AccountStore
import com.nonquest.app.discord.DiscordSession
import com.nonquest.app.discord.QUEST_HOME
import com.nonquest.app.discord.SERVER_PAGE
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.i18n.tr
import com.nonquest.app.notice.Battery
import com.nonquest.app.notice.Destination
import com.nonquest.app.notice.Notices
import com.nonquest.app.quests.GlobalQuestWatcher
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.QuestFilter
import com.nonquest.app.queue.QuestDesk
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.status.StatusDesk
import com.nonquest.app.ui.common.GuideHost
import com.nonquest.app.ui.common.LocalGuide
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.SpotlightGuideOverlay
import com.nonquest.app.ui.discord.DiscordPageScreen
import com.nonquest.app.ui.more.AboutPage
import com.nonquest.app.ui.more.AppearancePage
import com.nonquest.app.ui.more.HelpPage
import com.nonquest.app.ui.more.MorePage
import com.nonquest.app.ui.more.MoreScreen
import com.nonquest.app.ui.more.PcPage
import com.nonquest.app.ui.more.PrivacyPage
import com.nonquest.app.ui.more.QuestSettingsPage
import com.nonquest.app.ui.quests.AccountActions
import com.nonquest.app.ui.quests.ActivityDialogs
import com.nonquest.app.ui.quests.ConfirmDialog
import com.nonquest.app.ui.quests.GlobalQuestsPage
import com.nonquest.app.ui.quests.GlobalViewer
import com.nonquest.app.ui.quests.NewProfileDialog
import com.nonquest.app.ui.quests.ProfilePage
import com.nonquest.app.ui.quests.ProfilesScreen
import com.nonquest.app.ui.quests.QuestFocus
import com.nonquest.app.ui.quests.QuestsPage
import com.nonquest.app.ui.quests.RenameDialog
import com.nonquest.app.ui.quests.TokenDialog
import com.nonquest.app.ui.quests.rememberQuestView
import com.nonquest.app.ui.queue.QueueScreen
import com.nonquest.app.ui.status.GamePage
import com.nonquest.app.ui.status.GamesPage
import com.nonquest.app.ui.status.MusicPage
import com.nonquest.app.ui.status.PromoteDialog
import com.nonquest.app.ui.status.StatusPage
import com.nonquest.app.ui.updates.UpdatesScreen
import com.nonquest.app.ui.welcome.Onboarding
import com.nonquest.app.update.Updater
import kotlinx.coroutines.flow.MutableStateFlow

private const val DISCORD_PAGE = "discord/page"
private const val STATUS_PAGE = "status"
private const val GLOBAL_PAGE = "global"
private const val MUSIC_PAGE = "status/music"
private const val GAME_PAGE = "status/game"
private const val GAMES_PAGE = "status/games"

private enum class Tab(val label: String, val selected: ImageVector, val unselected: ImageVector) {
    PROFILES("Profiles", Icons.Rounded.People, Icons.Outlined.People),
    QUEUE("Queue", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    UPDATES("Updates", Icons.Rounded.NewReleases, Icons.Outlined.NewReleases),
    MORE("More", Icons.Rounded.MoreHoriz, Icons.Outlined.MoreHoriz)
}

/** The Profiles tab goes deeper in this order, and back the same way. */
private enum class Place { LIST, PROFILE, QUESTS }

private fun tabIndex(route: String?) = Tab.entries.indexOfFirst { it.name == route }

private fun enter(from: String?, to: String?, otherwise: EnterTransition): EnterTransition {
    if (tabIndex(from) < 0 || tabIndex(to) < 0) return otherwise
    val direction = if (tabIndex(to) >= tabIndex(from)) 1 else -1
    return slideInHorizontally(tween(Motion.Medium, easing = Motion.EmphasizedDecel)) { direction * it / 6 } + fadeIn(tween(200))
}

private fun exit(from: String?, to: String?, otherwise: ExitTransition): ExitTransition {
    if (tabIndex(from) < 0 || tabIndex(to) < 0) return otherwise
    val direction = if (tabIndex(to) >= tabIndex(from)) -1 else 1
    return slideOutHorizontally(tween(220, easing = Motion.EmphasizedAccel)) { direction * it / 8 } + fadeOut(tween(150))
}

@Composable
fun AppNavigation(session: DiscordSession, store: AccountStore, prefs: AppPrefs, desk: QuestDesk, status: StatusDesk, updater: Updater, notices: Notices, globalQuests: GlobalQuestWatcher, onRefreshGlobal: () -> Unit, request: MutableStateFlow<Destination?>, splashGone: Boolean, introDone: Boolean, onWordmarkPlaced: (Rect) -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val state by session.state.collectAsStateWithLifecycle()
    val welcomed by prefs.welcomed.collectAsStateWithLifecycle()
    val accounts by store.accounts.collectAsStateWithLifecycle()
    val guide = remember { GuideHost(prefs) }
    val globalOn by prefs.globalQuestsEnabled.collectAsStateWithLifecycle()
    val chosenCountry by prefs.globalQuestCountry.collectAsStateWithLifecycle()
    val catalog by globalQuests.state.collectAsStateWithLifecycle()
    val country = remember(chosenCountry) { prefs.effectiveGlobalQuestCountry() }
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    var place by rememberSaveable { mutableStateOf(Place.LIST) }
    var focus by remember { mutableStateOf<QuestFocus?>(null) }
    val context = LocalContext.current

    fun openTab(tab: Tab) = nav.navigate(tab.name) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    fun back() {
        if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) nav.popBackStack()
    }

    fun openPage(url: String? = null) {
        if (url == null) session.ensureOpen() else session.open(url)
        nav.navigate(DISCORD_PAGE) { launchSingleTop = true }
    }

    fun signInWith(token: String) {
        desk.queue.pause()
        session.signInWith(token)
        nav.navigate(DISCORD_PAGE) { launchSingleTop = true }
    }

    fun switchTo(account: Account) {
        desk.queue.pause()
        session.switchTo(account.id)
        place = Place.PROFILE
    }

    /** The invite of the server in nonquest, with the profile the user picked. */
    fun openServer(account: Account) {
        when {
            account.id == accounts.activeId -> openPage(SERVER_PAGE)
            desk.queue.state.value.phase == QueuePhase.RUNNING -> dialog = AccountDialog.Switch(account, SERVER_PAGE)
            else -> {
                switchTo(account)
                openPage(SERVER_PAGE)
            }
        }
    }

    fun openPc() = nav.navigate(MorePage.PC.route) { launchSingleTop = true }

    val questView = rememberQuestView(state, desk, prefs, store, onStarted = { openTab(Tab.QUEUE) }) {
        session.openQuest(it.id, claim = it.readyToClaim)
        nav.navigate(DISCORD_PAGE) { launchSingleTop = true }
    }
    // A saved tab would bring Discord's page back with it.
    fun backToStart() = nav.popBackStack(Tab.PROFILES.name, inclusive = false)

    /** Null shows the top of the list, where the rewards are. */
    fun showQuests(quest: Quest?) {
        desk.filter.value = QuestFilter()
        focus = QuestFocus(quest?.id)
        place = Place.QUESTS
    }

    fun openRewards() {
        showQuests(null)
        if (!backToStart()) openTab(Tab.PROFILES)
    }

    val requested by request.collectAsStateWithLifecycle()
    LaunchedEffect(requested, welcomed) {
        if (!welcomed) return@LaunchedEffect
        when (requested) {
            Destination.REWARDS -> openRewards()
            Destination.QUEUE -> {
                backToStart()
                openTab(Tab.QUEUE)
            }
            Destination.NEW_QUESTS -> {
                if (!backToStart()) openTab(Tab.PROFILES)
                place = Place.LIST
                if (globalOn) nav.navigate(GLOBAL_PAGE) { launchSingleTop = true }
            }
            Destination.HOME, null -> Unit
        }
        request.value = null
    }
    val running = questView.queue.phase == QueuePhase.RUNNING
    fun askForBattery() { if (!prefs.batteryAsked && !Battery.isExempt(context)) dialog = AccountDialog.Battery }
    fun askForRest() { if (status.available && status.settings.value.promote == null) dialog = AccountDialog.Promote else askForBattery() }
    val askForNotices = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { askForRest() }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !prefs.noticesAsked && !notices.allowed) {
            prefs.noticesAsked = true
            askForNotices.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else askForRest()
    }
    LaunchedEffect(state.phase) { if (state.phase == SessionPhase.SIGNED_OUT && dialog == AccountDialog.Promote) dialog = null }
    val update by updater.state.collectAsStateWithLifecycle()
    LaunchedEffect(updater) { updater.checkDaily() }
    // Rewards may have been claimed in the Discord app meanwhile.
    LifecycleResumeEffect(session) {
        session.refreshAfterPage()
        onPauseOrDispose {}
    }
    val showBar = tabIndex(route) >= 0
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground, LocalGuide provides guide) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            NavHost(
                navController = nav,
                startDestination = Tab.PROFILES.name,
                enterTransition = { enter(initialState.destination.route, targetState.destination.route, Motion.subScreenEnter()) },
                exitTransition = { exit(initialState.destination.route, targetState.destination.route, Motion.subScreenExit()) },
                popEnterTransition = { enter(initialState.destination.route, targetState.destination.route, Motion.subScreenPopEnter()) },
                popExitTransition = { exit(initialState.destination.route, targetState.destination.route, Motion.subScreenPopExit()) }
            ) {
                composable(Tab.PROFILES.name) {
                    BackHandler(enabled = place != Place.LIST) { place = Place.entries[place.ordinal - 1] }
                    AnimatedContent(
                        place,
                        transitionSpec = {
                            if (targetState > initialState) Motion.subScreenEnter() togetherWith Motion.subScreenExit()
                            else Motion.subScreenPopEnter() togetherWith Motion.subScreenPopExit()
                        },
                        label = "profilePlace"
                    ) { shown ->
                        when (shown) {
                            Place.LIST -> ProfilesScreen(
                                state, accounts, questView, catalog.takeIf { globalOn }, country,
                                onEdit = { dialog = AccountDialog.Rename(it) },
                                onDelete = { dialog = AccountDialog.Delete(it) },
                                onOpenGlobal = { nav.navigate(GLOBAL_PAGE) { launchSingleTop = true } },
                                onOpen = {
                                    when {
                                        it.id == accounts.activeId -> place = Place.PROFILE
                                        questView.queue.phase == QueuePhase.RUNNING -> dialog = AccountDialog.Switch(it)
                                        else -> switchTo(it)
                                    }
                                },
                                onAdd = { dialog = AccountDialog.Add },
                                showWordmark = introDone,
                                onWordmarkPlaced = onWordmarkPlaced
                            )
                            Place.PROFILE -> ProfilePage(
                                accounts.active, state, questView, status,
                                canDelete = accounts.others.isNotEmpty(),
                                actions = AccountActions(
                                    onOpen = { openPage() },
                                    onToken = { dialog = AccountDialog.Token },
                                    onOpenQuests = { openPage(QUEST_HOME) },
                                    onRefresh = session::refresh,
                                    onRename = { dialog = AccountDialog.Rename(it) },
                                    onSignOut = { dialog = AccountDialog.SignOut },
                                    onDelete = { dialog = AccountDialog.Delete(it) },
                                    onClaimPlace = store::setClaimPlace
                                ),
                                onBack = { place = Place.LIST },
                                onOpenQuests = ::showQuests,
                                onOpenStatus = { nav.navigate(STATUS_PAGE) { launchSingleTop = true } }
                            )
                            Place.QUESTS -> QuestsPage(state, questView, focus, onFocused = { focus = null }, onBack = { place = Place.PROFILE })
                        }
                    }
                }
                composable(Tab.QUEUE.name) { QueueScreen(questView, onOpenQuests = { showQuests(null); openTab(Tab.PROFILES) }) }
                composable(Tab.UPDATES.name) { UpdatesScreen(updater) }
                composable(Tab.MORE.name) { MoreScreen(notices) { page -> nav.navigate(page.route) { launchSingleTop = true } } }
                composable(MorePage.APPEARANCE.route) { AppearancePage(prefs, ::back) }
                composable(MorePage.QUESTS.route) { QuestSettingsPage(prefs, notices, ::back) }
                composable(MorePage.PRIVACY.route) { PrivacyPage(accounts.active.signedIn, { dialog = AccountDialog.SignOut }, ::back) }
                composable(MorePage.HELP.route) { HelpPage(::back) }
                composable(MorePage.PC.route) { PcPage(::back) }
                composable(MorePage.ABOUT.route) { AboutPage(accounts.list.filter { it.signedIn }, ::openServer, ::openPc, ::back) }
                composable(GLOBAL_PAGE) {
                    val known = state.quests.takeIf { state.phase == SessionPhase.SIGNED_IN && state.syncedAt != null }
                    GlobalQuestsPage(
                        catalog, GlobalViewer(known, chosenCountry, country),
                        onCountry = prefs::setGlobalQuestCountry,
                        onRefresh = onRefreshGlobal,
                        onOpenQuest = { showQuests(it); back() },
                        onBack = ::back
                    )
                }
                composable(STATUS_PAGE) { StatusPage(status, onMusic = { nav.navigate(MUSIC_PAGE) { launchSingleTop = true } }, onGame = { nav.navigate(GAME_PAGE) { launchSingleTop = true } }, ::back) }
                composable(MUSIC_PAGE) { MusicPage(status, accounts.active.title, ::back) }
                composable(GAME_PAGE) { GamePage(status, onPickGame = { nav.navigate(GAMES_PAGE) { launchSingleTop = true } }, ::back) }
                composable(GAMES_PAGE) { GamesPage(status, ::back) }
                composable(DISCORD_PAGE) { DiscordPageScreen(session, desk, prefs, store, ::openRewards, ::back) }
            }
            if (showBar) {
                FloatingNavBar(
                    items = Tab.entries.map { NavBarItem(tr(it.label), it.selected, it.unselected, if (it == Tab.PROFILES) accounts.active.avatar else "", marked = it == Tab.UPDATES && update.release != null) },
                    selectedIndex = tabIndex(route),
                    onSelect = { if (it == tabIndex(route) && it == Tab.PROFILES.ordinal) place = Place.LIST else openTab(Tab.entries[it]) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
            guide.active?.let { SpotlightGuideOverlay(it.steps, onDismiss = guide::close) }
            if (!welcomed) {
                Onboarding(ready = splashGone, prefs = prefs, onFinish = { startTour ->
                    if (!startTour) guide.skipAll()
                    prefs.setWelcomed()
                })
            }
        }
    }
    ActivityDialogs(desk.activities, onOpenDiscord = { openPage() })
    val dismiss = { dialog = null }
    when (val shown = dialog) {
        null -> Unit
        AccountDialog.Add -> if (session.supportsProfiles) {
            NewProfileDialog(
                suggested = accounts.suggestedName(),
                onConfirm = { name, token -> dismiss(); desk.queue.pause(); session.addAccount(name); place = Place.PROFILE; if (token == null) openPage() else signInWith(token) },
                onDismiss = dismiss
            )
        } else {
            ConfirmDialog(
                title = tr("Update needed"),
                detail = tr("Several profiles need a newer Android System WebView. Update it from the Play Store, then try again."),
                confirm = tr("OK"),
                onConfirm = dismiss,
                onDismiss = dismiss,
                cancel = false
            )
        }
        AccountDialog.Promote -> PromoteDialog { yes ->
            dismiss()
            if (state.phase == SessionPhase.SIGNED_IN) status.edit { it.copy(accepted = it.accepted || yes, promote = yes) }
            askForBattery()
        }
        AccountDialog.Battery -> ConfirmDialog(
            title = tr("Keep running with the screen off?"),
            detail = tr("Your phone may stop the queue when the screen turns off. Android will ask for permission next."),
            confirm = tr("Allow"),
            onConfirm = { dismiss(); prefs.batteryAsked = true; Battery.ask(context) },
            onDismiss = { dismiss(); prefs.batteryAsked = true },
            dismissLabel = tr("Not now")
        )
        is AccountDialog.Rename -> RenameDialog(
            initial = shown.account.name,
            onConfirm = { dismiss(); store.change { rename(shown.account.id, it) } },
            onDismiss = dismiss
        )
        AccountDialog.Token -> TokenDialog(onConfirm = { dismiss(); signInWith(it) }, onDismiss = dismiss)
        AccountDialog.SignOut -> ConfirmDialog(
            title = tr("Sign out?"),
            detail = tr("This clears the Discord session of %s on this phone. Other profiles stay signed in.", accounts.active.title),
            confirm = tr("Sign out"),
            onConfirm = { dismiss(); desk.queue.stop(); session.signOut() },
            onDismiss = dismiss,
            danger = true
        )
        is AccountDialog.Switch -> ConfirmDialog(
            title = tr("Pause the running quest?"),
            detail = tr("A quest runs on %s. It pauses when you open %s, and you can resume it later.", accounts.active.title, shown.account.title),
            confirm = tr("Switch"),
            onConfirm = { dismiss(); switchTo(shown.account); shown.page?.let(::openPage) },
            onDismiss = dismiss
        )
        is AccountDialog.Delete -> ConfirmDialog(
            title = tr("Delete %s?", shown.account.title),
            detail = tr("This removes the profile and its Discord session from this phone. Your Discord account itself is not deleted."),
            confirm = tr("Delete"),
            onConfirm = { dismiss(); if (shown.account.id == accounts.activeId) desk.queue.stop(); session.delete(shown.account.id); place = Place.LIST },
            onDismiss = dismiss,
            danger = true
        )
    }
}

private sealed interface AccountDialog {
    data object Add : AccountDialog
    data object SignOut : AccountDialog
    data object Promote : AccountDialog
    data object Battery : AccountDialog
    data object Token : AccountDialog
    data class Rename(val account: Account) : AccountDialog
    data class Switch(val account: Account, val page: String? = null) : AccountDialog
    data class Delete(val account: Account) : AccountDialog
}

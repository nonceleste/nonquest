package com.nonquest.app.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import com.nonquest.app.i18n.tr
import com.nonquest.app.queue.QuestDesk
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.ui.common.GuideHost
import com.nonquest.app.ui.common.GuideTarget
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
import com.nonquest.app.ui.quests.AccountNameDialog
import com.nonquest.app.ui.quests.ConfirmDialog
import com.nonquest.app.ui.quests.QuestsScreen
import com.nonquest.app.ui.quests.rememberQuestView
import com.nonquest.app.ui.queue.QueueScreen
import com.nonquest.app.ui.updates.UpdatesScreen
import com.nonquest.app.ui.welcome.Onboarding
import com.nonquest.app.update.Updater

private const val DISCORD_PAGE = "discord/page"

private enum class Tab(val label: String, val selected: ImageVector, val unselected: ImageVector) {
    PROFILES("Profiles", Icons.Rounded.People, Icons.Outlined.People),
    QUEUE("Queue", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    UPDATES("Updates", Icons.Rounded.NewReleases, Icons.Outlined.NewReleases),
    MORE("More", Icons.Rounded.MoreHoriz, Icons.Outlined.MoreHoriz)
}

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
fun AppNavigation(session: DiscordSession, store: AccountStore, prefs: AppPrefs, desk: QuestDesk, updater: Updater, splashGone: Boolean, introDone: Boolean, onWordmarkPlaced: (Rect) -> Unit) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val state by session.state.collectAsStateWithLifecycle()
    val welcomed by prefs.welcomed.collectAsStateWithLifecycle()
    val accounts by store.accounts.collectAsStateWithLifecycle()
    val guide = remember { GuideHost(prefs) }
    var dialog by remember { mutableStateOf<AccountDialog?>(null) }
    var profileOpen by rememberSaveable { mutableStateOf(false) }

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

    fun switchTo(account: Account) {
        desk.queue.pause()
        session.switchTo(account.id)
        profileOpen = true
    }

    fun openPc() = nav.navigate(MorePage.PC.route) { launchSingleTop = true }

    val questView = rememberQuestView(state, desk, prefs, onStarted = { openTab(Tab.QUEUE) }, onOpenPc = ::openPc) {
        session.openQuest(it.id, claim = it.readyToClaim)
        nav.navigate(DISCORD_PAGE) { launchSingleTop = true }
    }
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
                popExitTransition = { exit(initialState.destination.route, targetState.destination.route, Motion.subScreenPopExit()) },
                modifier = if (showBar) Modifier.navigationBarsPadding().padding(bottom = NotchedBarSurfaceHeight) else Modifier
            ) {
                composable(Tab.PROFILES.name) {
                    QuestsScreen(
                        state = state,
                        accounts = accounts,
                        actions = AccountActions(
                            onOpen = { openPage() },
                            onOpenQuests = { openPage(QUEST_HOME) },
                            onRefresh = session::refresh,
                            onSwitch = { if (questView.queue.phase == QueuePhase.RUNNING) dialog = AccountDialog.Switch(it) else switchTo(it) },
                            onRename = { dialog = AccountDialog.Rename(it) },
                            onSignOut = { dialog = AccountDialog.SignOut },
                            onDelete = { dialog = AccountDialog.Delete(it) }
                        ),
                        view = questView,
                        open = profileOpen,
                        onOpenChange = { profileOpen = it },
                        showWordmark = introDone,
                        onWordmarkPlaced = onWordmarkPlaced
                    )
                }
                composable(Tab.QUEUE.name) { QueueScreen(questView, onOpenQuests = { profileOpen = true; openTab(Tab.PROFILES) }) }
                composable(Tab.UPDATES.name) { UpdatesScreen(updater) }
                composable(Tab.MORE.name) { MoreScreen { page -> nav.navigate(page.route) { launchSingleTop = true } } }
                composable(MorePage.APPEARANCE.route) { AppearancePage(prefs, ::back) }
                composable(MorePage.QUESTS.route) { QuestSettingsPage(prefs, ::back) }
                composable(MorePage.PRIVACY.route) { PrivacyPage(accounts.active.signedIn, { dialog = AccountDialog.SignOut }, ::back) }
                composable(MorePage.HELP.route) { HelpPage(::back) }
                composable(MorePage.PC.route) { PcPage(::back) }
                composable(MorePage.ABOUT.route) { AboutPage(prefs, ::openPc, ::back) }
                composable(DISCORD_PAGE) { DiscordPageScreen(session, desk, prefs, ::openPc, ::back) }
            }
            if (showBar) {
                NotchedBottomNavBar(
                    items = Tab.entries.map { NavBarTabItem(it.name, tr(it.label), it.selected, it.unselected, marked = it == Tab.UPDATES && update.release != null) },
                    selectedIndex = tabIndex(route),
                    onSelect = { openTab(Tab.entries[it]) },
                    onCenterAction = { dialog = AccountDialog.Add },
                    onCenterActionPositioned = { guide.place(GuideTarget.CENTER_BUTTON, it) },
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
    val dismiss = { dialog = null }
    when (val shown = dialog) {
        null -> Unit
        AccountDialog.Add -> if (session.supportsProfiles) {
            AccountNameDialog(
                title = tr("New profile"),
                detail = tr("Sign in with your own Discord account next. Your other profiles stay signed in."),
                initial = accounts.suggestedName(),
                confirm = tr("Create"),
                onConfirm = { dismiss(); desk.queue.pause(); session.addAccount(it); profileOpen = true; openPage() },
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
        is AccountDialog.Rename -> AccountNameDialog(
            title = tr("Rename profile"),
            detail = null,
            initial = shown.account.name,
            confirm = tr("Save"),
            onConfirm = { dismiss(); store.change { rename(shown.account.id, it) } },
            onDismiss = dismiss
        )
        AccountDialog.SignOut -> ConfirmDialog(
            title = tr("Sign out?"),
            detail = tr("This clears the Discord session of %s on this phone. Other profiles stay signed in.", accounts.active.name),
            confirm = tr("Sign out"),
            onConfirm = { dismiss(); desk.queue.stop(); session.signOut() },
            onDismiss = dismiss,
            danger = true
        )
        is AccountDialog.Switch -> ConfirmDialog(
            title = tr("Pause the running quest?"),
            detail = tr("A quest runs on %s. It pauses when you open %s, and you can resume it later.", accounts.active.name, shown.account.name),
            confirm = tr("Switch"),
            onConfirm = { dismiss(); switchTo(shown.account) },
            onDismiss = dismiss
        )
        is AccountDialog.Delete -> ConfirmDialog(
            title = tr("Delete %s?", shown.account.name),
            detail = tr("This removes the profile and its Discord session from this phone. Your Discord account itself is not deleted."),
            confirm = tr("Delete"),
            onConfirm = { dismiss(); if (shown.account.id == accounts.activeId) desk.queue.stop(); session.delete(shown.account.id) },
            onDismiss = dismiss,
            danger = true
        )
    }
}

private sealed interface AccountDialog {
    data object Add : AccountDialog
    data object SignOut : AccountDialog
    data class Rename(val account: Account) : AccountDialog
    data class Switch(val account: Account) : AccountDialog
    data class Delete(val account: Account) : AccountDialog
}

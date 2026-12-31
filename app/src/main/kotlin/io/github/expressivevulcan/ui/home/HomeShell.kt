package io.github.expressivevulcan.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.attendance.AttendanceScreen
import io.github.expressivevulcan.ui.components.AvatarButton
import io.github.expressivevulcan.ui.components.ControlsFade
import io.github.expressivevulcan.ui.components.FloatingNavPill
import io.github.expressivevulcan.ui.components.GlassCircleButton
import io.github.expressivevulcan.ui.components.GlassMenu
import io.github.expressivevulcan.ui.components.GlassMenuItem
import io.github.expressivevulcan.ui.components.GlassSurface
import io.github.expressivevulcan.ui.components.LocalFreshRound
import io.github.expressivevulcan.ui.components.LocalPane
import io.github.expressivevulcan.ui.components.LocalTabShift
import io.github.expressivevulcan.ui.components.MenuDrag
import io.github.expressivevulcan.ui.components.MoreNavButton
import io.github.expressivevulcan.ui.components.NavPillItem
import io.github.expressivevulcan.ui.components.NavRail
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.Pane
import io.github.expressivevulcan.ui.components.PillMenu
import io.github.expressivevulcan.ui.components.RefreshablePage
import io.github.expressivevulcan.ui.components.ScreenMargin
import io.github.expressivevulcan.ui.components.isWide
import io.github.expressivevulcan.ui.components.menuTrigger
import io.github.expressivevulcan.ui.components.navRailWidth
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.pageHeaderFade
import io.github.expressivevulcan.ui.components.railHasLabels
import io.github.expressivevulcan.ui.components.swipeStep
import io.github.expressivevulcan.ui.components.windowPane
import io.github.expressivevulcan.ui.format.rememberLocale
import io.github.expressivevulcan.ui.format.weekdayDayMonth
import io.github.expressivevulcan.ui.grades.GradesScreen
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.shell.syncFailureText
import io.github.expressivevulcan.ui.tests.TestsScreen
import io.github.expressivevulcan.ui.theme.AppSpring
import io.github.expressivevulcan.ui.timetable.TimetableScreen
import io.github.expressivevulcan.ui.today.TodayScreen

enum class HomeTab(
    @StringRes val title: Int,
    val icon: Int,
    val selectedIcon: Int,
    val isExtra: Boolean = false,
) {
    Today(R.string.tab_today, R.drawable.ic_home, R.drawable.ic_home_fill),
    Grades(R.string.tab_grades, R.drawable.ic_star, R.drawable.ic_star_fill),
    Timetable(R.string.tab_timetable, R.drawable.ic_calendar_month, R.drawable.ic_calendar_month_fill),
    Attendance(R.string.tab_attendance, R.drawable.ic_task_alt, R.drawable.ic_task_alt_fill),
    Tests(R.string.tab_tests, R.drawable.ic_assignment, R.drawable.ic_assignment_fill, isExtra = true),
}

private val BannerHeight = 40.dp
private val RailMargin = 8.dp
/** Without bars over the page, its edges only have to clear the system's. */
private val WideFade = 10.dp
/** The banner sits in the middle of the second pane, which is about this much of the page. */
private const val BANNER_SHARE = 0.5f

private class TabHeading {
    var direction = 1f
}

@Composable
fun HomeShell(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier,
    onAddAccount: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenTeachers: () -> Unit = {},
    onOpenMail: () -> Unit = {},
    onHomework: () -> Unit = {},
    onSchool: () -> Unit = {},
    mailUnread: Int = 0,
    onJustify: ((io.github.expressivevulcan.data.db.AttendanceEntity) -> Unit)? = null,
    requested: Set<String> = emptySet(),
    onOpenSchoolInfo: () -> Unit = {},
    openTab: HomeTab? = null,
    openSubjectRequest: String? = null,
    onTabOpened: () -> Unit = {},
    markAllReadInToolbar: Boolean = false,
    reviewVisibleItems: Boolean = true,
) {
    // The database takes a moment to hear that something was seen, and a badge must not wait for it.
    var seen by remember { mutableStateOf(DiaryUpdates()) }
    var freshRound by remember { mutableIntStateOf(0) }
    val updates = remember(state.updates, seen) { state.updates - seen }
    val send = onEvent
    val onEvent: (HomeEvent) -> Unit = remember(send) {
        { event ->
            when (event) {
                is HomeEvent.MarkGradesRead -> seen += DiaryUpdates(grades = event.ids.toSet())
                is HomeEvent.MarkUpdatesRead -> seen += DiaryUpdates(tests = event.keys.toSet())
                is HomeEvent.MarkAllRead -> {
                    seen += event.updates
                    freshRound++
                }
                else -> Unit
            }
            send(event)
        }
    }
    var tab by rememberSaveable { mutableStateOf(HomeTab.Today) }
    val haptics = LocalHapticFeedback.current
    val selectTab: (HomeTab) -> Unit = { selected ->
        if (selected != tab) {
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            tab = selected
        }
    }
    var openSubject by rememberSaveable { mutableStateOf<String?>(null) }
    // Raised on each tap of a Today grade or a grades notification, so Grades shows the subject even when it is already open.
    var revealRequest by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(openTab, openSubjectRequest) {
        if (openTab != null) {
            tab = openTab
            openSubject = openSubjectRequest
            if (openSubjectRequest != null) revealRequest++
            onTabOpened()
        }
    }
    val hazeState = rememberHazeState()
    val tabStates = rememberSaveableStateHolder()
    val banner = syncFailureText(state.shell) ?: if (state.shell.isSample) stringResource(R.string.sample_banner) else null
    val (extraTabs, pillTabs) = HomeTab.entries.partition { it.isExtra }
    var moreOpen by remember { mutableStateOf(false) }
    val moreDrag = remember { MenuDrag() }
    val accountDrag = remember { MenuDrag() }
    var switcherOpen by remember { mutableStateOf(false) }
    var switcherAnchor by remember { mutableStateOf(Rect.Zero) }

    val locale = rememberLocale()
    // Today is headed by the date, with the name of a day off under it.
    val onToday = tab == HomeTab.Today
    val title = if (onToday) weekdayDayMonth(state.today.date, locale).replaceFirstChar { it.titlecase(locale) } else stringResource(tab.title)
    val subtitle = state.today.holiday.takeIf { onToday }
    val wide = isWide()
    val window = windowPane()
    val railSpace = window.start + RailMargin + navRailWidth()
    val toolbarMarksRead = markAllReadInToolbar && updates.any
    val onToolbarAction = {
        if (toolbarMarksRead) onEvent(HomeEvent.MarkAllRead(updates)) else onEvent(HomeEvent.Refresh)
    }
    val onSwipeAccount: (Int) -> Unit = { step ->
        val accounts = state.shell.accounts
        val current = accounts.indexOfFirst { it.id == state.shell.activeAccountId }
        if (current >= 0 && accounts.size > 1) {
            onEvent(HomeEvent.SwitchAccount(accounts[(current + step + accounts.size) % accounts.size].id))
        }
    }
    var moreAnchor by remember { mutableStateOf(Rect.Zero) }
    val moreUnread = mailUnread + updates.tests.size + updates.schoolInfo.size

    PageScaffold(
        hazeState = hazeState,
        modifier = modifier,
        fade = if (wide) WideFade else ControlsFade,
        chrome = {
            if (!wide) HomeTopBar(
                title = title,
                subtitle = subtitle,
                shell = state.shell,
                banner = banner,
                hazeState = hazeState,
                onOpenAccount = onOpenAccount,
                accountDrag = accountDrag,
                onOpenSwitcher = { bounds ->
                    switcherAnchor = bounds
                    switcherOpen = true
                },
                markAllReadInToolbar = toolbarMarksRead,
                onToolbarAction = onToolbarAction,
                onSwipeAccount = onSwipeAccount,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            if (wide) {
                NavRail(
                    items = pillTabs.map { it.navItem(updates) },
                    selectedIndex = pillTabs.indexOf(tab).takeIf { it >= 0 },
                    onSelect = { selectTab(pillTabs[it]) },
                    more = tab.takeIf { it.isExtra }?.navItem(updates),
                    moreLabel = stringResource(R.string.action_more_pages),
                    moreUnread = moreUnread,
                    onMore = { moreAnchor = it; moreOpen = true },
                    onHoldMore = { moreAnchor = it; moreDrag.start(); moreOpen = true },
                    moreModifier = Modifier.menuTrigger(moreDrag),
                    actionIcon = if (toolbarMarksRead) R.drawable.ic_done_all else R.drawable.ic_refresh,
                    actionLabel = stringResource(if (toolbarMarksRead) R.string.today_mark_all_read else R.string.action_refresh),
                    onAction = onToolbarAction,
                    hazeState = hazeState,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Vertical))
                        .padding(start = window.start + RailMargin, top = RailMargin, bottom = RailMargin),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HomeAvatar(state.shell, accountDrag, onOpenAccount, onSwipeAccount) { bounds ->
                            switcherAnchor = bounds
                            switcherOpen = true
                        }
                        if (railHasLabels()) Text(
                            state.shell.pupilName,
                            Modifier.weight(1f).clearAndSetSemantics {},
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                // Over the second pane, whose list scrolls clear of it.
                banner?.let {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                            .padding(end = window.end + ScreenMargin, bottom = RailMargin)
                            .fillMaxWidth(BANNER_SHARE),
                    ) { Banner(it, hazeState) }
                }
            } else Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = ScreenMargin, vertical = 12.dp),
            ) {
                FloatingNavPill(
                    items = pillTabs.map { it.navItem(updates) },
                    selectedIndex = pillTabs.indexOf(tab).takeIf { it >= 0 },
                    onSelect = { selectTab(pillTabs[it]) },
                    hazeState = hazeState,
                    modifier = Modifier.weight(1f).testTag("tab_bar"),
                )
                MoreNavButton(
                    selected = tab.takeIf { it.isExtra }?.navItem(updates),
                    contentDescription = stringResource(R.string.action_more_pages),
                    onClick = { moreOpen = true },
                    modifier = Modifier.menuTrigger(moreDrag),
                    onHold = { moreDrag.start(); moreOpen = true },
                    hazeState = hazeState,
                    unread = moreUnread,
                )
            }
            GlassMenu(
                expanded = switcherOpen,
                drag = accountDrag,
                anchor = switcherAnchor,
                onDismiss = { switcherOpen = false },
                items = switcherItems(state.shell, onEvent, onOpenAccount, onAddAccount, onOpenSettings),
                // The avatar sits at the start of the page, so the menu grows from there.
                fromStart = true,
            )
            PillMenu(
                expanded = moreOpen,
                drag = moreDrag,
                fromStart = wide,
                beside = moreAnchor.takeIf { wide },
                onDismiss = { moreOpen = false },
                items = buildList {
                    add(GlassMenuItem(stringResource(R.string.journal_mail), R.drawable.ic_mail,
                        count = mailUnread.takeIf { it > 0 }, onClick = onOpenMail))
                    add(GlassMenuItem(stringResource(R.string.journal_homework), R.drawable.ic_menu_book, onClick = onHomework))
                    extraTabs.forEach { page ->
                        add(GlassMenuItem(stringResource(page.title), page.icon, selected = page == tab, count = page.unread(updates).takeIf { it > 0 }, onClick = { selectTab(page) }))
                    }
                    add(GlassMenuItem(stringResource(R.string.journal_school), R.drawable.ic_school, onClick = onSchool))
                    add(GlassMenuItem(stringResource(R.string.tab_teachers), R.drawable.ic_person, onClick = onOpenTeachers))
                    // With no rows the page would only be empty.
                    if (state.shell.school.hasInfo) {
                        add(GlassMenuItem(stringResource(R.string.account_school_info), R.drawable.ic_info, count = updates.schoolInfo.size.takeIf { it > 0 }, onClick = onOpenSchoolInfo))
                    }
                    if (updates.any) {
                        add(GlassMenuItem.Divider)
                        add(GlassMenuItem(stringResource(R.string.today_mark_all_read), R.drawable.ic_done_all,
                            onClick = { onEvent(HomeEvent.MarkAllRead(updates)) }))
                    }
                },
            )
        },
    ) {
        val bannerRoom = if (banner != null) BannerHeight else 0.dp
        val padding = if (!wide) pageContentPadding(extraTop = bannerRoom) else PaddingValues(
            start = ScreenMargin,
            end = window.end + ScreenMargin,
            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + RailMargin,
            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + ScreenMargin + bannerRoom,
        )
        val pane = if (wide) Pane(window.width - railSpace, end = window.end) else null
        RefreshablePage(state.shell.isSyncing, { onEvent(HomeEvent.Refresh) }) {
            // Which way the tabs move, noted by the spec just before both of them compose with it.
            val heading = remember { TabHeading() }
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    heading.direction = if (targetState > initialState) 1f else -1f
                    // Each tab slides itself below, so its floating content can read the same offset.
                    EnterTransition.None togetherWith ExitTransition.None
                },
                modifier = Modifier.padding(start = if (wide) railSpace else 0.dp),
                label = "tab",
            ) { shown ->
                // Kept from when this tab last set off, so another switch doesn't turn it round half way.
                val direction = remember(transition.targetState) { heading.direction }
                val shift = transition.animateFloat(transitionSpec = { AppSpring.tab() }, label = "tab shift") {
                    when (it) {
                        EnterExitState.PreEnter -> direction
                        EnterExitState.Visible -> 0f
                        EnterExitState.PostExit -> -direction
                    }
                }
                val offset = remember(shift) { { shift.value } }
                // Keeps each tab's scroll position, open subjects and selected day while it is away.
                tabStates.SaveableStateProvider(shown.name) {
                    CompositionLocalProvider(LocalTabShift provides offset, LocalFreshRound provides freshRound, LocalPane provides pane) {
                        Box(Modifier.fillMaxSize().graphicsLayer {
                            // Along the tab bar: sideways over the pill, up and down beside the rail.
                            if (wide) translationY = offset() * size.height else translationX = offset() * size.width
                        }) {
                        when (shown) {
                            HomeTab.Today -> TodayScreen(
                                state = state.today,
                                // Today lists the current term, so the page must not open on another.
                                onOpenGrade = { grade ->
                                    onEvent(HomeEvent.SelectTerm(grade.periodId))
                                    onEvent(HomeEvent.MarkGradesRead(state.today.newGrades.filter { it.subjectName == grade.subjectName }.map { it.id }))
                                    openSubject = grade.subjectName
                                    revealRequest++
                                    tab = HomeTab.Grades
                                },
                                onMarkAllRead = { onEvent(HomeEvent.MarkGradesRead(state.today.newGrades.map { it.id })) },
                                contentPadding = padding,
                                onReview = { onEvent(HomeEvent.MarkUpdatesRead(listOf(it))) },
                            )
                            HomeTab.Grades -> GradesScreen(state.grades, openSubject, { openSubject = it }, padding, onEvent,
                                revealRequest = revealRequest, autoReviewPreviews = reviewVisibleItems && shown == tab)
                            HomeTab.Timetable -> TimetableScreen(state.timetable, padding, { onEvent(HomeEvent.ShowMonth(it)) },
                                unread = state.updates.timetable, unreadAttendance = state.updates.attendance,
                                onReview = { onEvent(HomeEvent.MarkUpdatesRead(listOf(it))) },
                                autoReviewDay = reviewVisibleItems && shown == tab,
                                onReviewDay = { onEvent(HomeEvent.MarkUpdatesRead(it)) })
                            HomeTab.Attendance -> AttendanceScreen(state.attendance, padding, { onEvent(HomeEvent.ShowMonth(it)) },
                                autoReviewDay = reviewVisibleItems && shown == tab,
                                onReviewDay = { onEvent(HomeEvent.MarkUpdatesRead(it)) },
                                onJustify = onJustify, requested = requested,
                                onYearShown = { onEvent(HomeEvent.ShowYear(it)) }, unread = state.updates.attendance,
                                onReview = { onEvent(HomeEvent.MarkUpdatesRead(listOf(it))) })
                            HomeTab.Tests -> TestsScreen(state.tests, padding, { onEvent(HomeEvent.ShowMonth(it)) },
                                unread = state.updates.tests, onReview = { onEvent(HomeEvent.MarkUpdatesRead(listOf(it))) },
                                autoReviewDay = reviewVisibleItems && shown == tab,
                                onReviewDay = { onEvent(HomeEvent.MarkUpdatesRead(it)) })
                        }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTab.navItem(updates: DiaryUpdates) = NavPillItem(icon, selectedIcon, stringResource(title), unread(updates))

/** Each new thing is counted once, on the page it belongs to. Today only repeats them, so it has no badge of its own. */
private fun HomeTab.unread(updates: DiaryUpdates): Int = when (this) {
    HomeTab.Today -> 0
    HomeTab.Grades -> updates.grades.size + updates.behaviour.size
    HomeTab.Attendance -> updates.attendance.size
    HomeTab.Timetable -> updates.timetable.size
    HomeTab.Tests -> updates.tests.size
}

@Composable
private fun HomeTopBar(
    title: String,
    subtitle: String?,
    shell: ShellUiState,
    banner: String?,
    hazeState: HazeState,
    onOpenAccount: () -> Unit,
    onOpenSwitcher: (Rect) -> Unit,
    accountDrag: MenuDrag,
    markAllReadInToolbar: Boolean,
    onToolbarAction: () -> Unit,
    onSwipeAccount: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.statusBarsPadding().padding(horizontal = ScreenMargin, vertical = 8.dp).fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            HomeAvatar(shell, accountDrag, onOpenAccount, onSwipeAccount, onOpenSwitcher)
            Box(
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp).heightIn(min = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = title to subtitle,
                    modifier = Modifier.pageHeaderFade(),
                    contentAlignment = Alignment.Center,
                    transitionSpec = { fadeIn(AppSpring.stackFade()) togetherWith fadeOut(AppSpring.stackFade()) },
                    label = "header title",
                ) { (heading, caption) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = heading,
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("page_title"),
                        )
                        caption?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("page_subtitle"),
                            )
                        }
                    }
                }
            }
            GlassCircleButton(
                icon = if (markAllReadInToolbar) R.drawable.ic_done_all else R.drawable.ic_refresh,
                contentDescription = stringResource(if (markAllReadInToolbar) R.string.today_mark_all_read else R.string.action_refresh),
                onClick = onToolbarAction,
                hazeState = hazeState,
            )
        }
        banner?.let { Banner(it, hazeState) }
    }
}

@Composable
private fun Banner(text: String, hazeState: HazeState) {
    GlassSurface(hazeState, CircleShape) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

/** A tap opens the account, holding it opens the switcher, and a swipe steps through the accounts. */
@Composable
private fun HomeAvatar(
    shell: ShellUiState,
    drag: MenuDrag,
    onOpenAccount: () -> Unit,
    onSwipeAccount: (Int) -> Unit,
    onOpenSwitcher: (Rect) -> Unit,
) {
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val active = shell.accounts.firstOrNull { it.id == shell.activeAccountId }
    AvatarButton(
        initials = shell.initials,
        picturePath = active?.picturePath,
        contentDescription = stringResource(R.string.action_open_account),
        onClick = onOpenAccount,
        onLongClick = { drag.start(); onOpenSwitcher(bounds) },
        longClickLabel = stringResource(R.string.action_switch_account),
        modifier = Modifier.testTag("avatar_button")
            .menuTrigger(drag)
            .swipeStep(Orientation.Vertical, enabled = shell.accounts.size > 1 && !drag.holding, onStep = onSwipeAccount)
            .onGloballyPositioned { bounds = it.boundsInRoot() },
    )
}

/** The accounts and quick links. Sample data can't add an account. */
@Composable
private fun switcherItems(
    shell: ShellUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenAccount: () -> Unit,
    onAddAccount: () -> Unit,
    onOpenSettings: () -> Unit,
): List<GlassMenuItem> = buildList {
    val haptics = LocalHapticFeedback.current
    shell.accounts.forEach { chip ->
        add(
            GlassMenuItem(
                if (chip.isParent == true) stringResource(R.string.account_role_parent_of, chip.label) else chip.label,
                selected = chip.id == shell.activeAccountId,
                // The label beside it names the account, so the initials would be read out twice.
                leading = { AccountAvatar(chip.initials, chip.picturePath, 28.dp, Modifier.clearAndSetSemantics {}) },
                onClick = {
                    if (chip.id != shell.activeAccountId) {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        onEvent(HomeEvent.SwitchAccount(chip.id))
                    }
                },
            ),
        )
    }
    if (!shell.isSample) add(GlassMenuItem(stringResource(R.string.action_add_account), leading = { SwitcherIcon(R.drawable.ic_add) }, onClick = onAddAccount))
    if (isNotEmpty()) add(GlassMenuItem.Divider)
    add(GlassMenuItem(stringResource(R.string.action_account_page), leading = { SwitcherIcon(R.drawable.ic_person) }, onClick = onOpenAccount))
    add(GlassMenuItem(stringResource(R.string.settings_title), leading = { SwitcherIcon(R.drawable.ic_tune) }, onClick = onOpenSettings))
}

/** An icon in the 28dp leading box the avatars use, so every switcher row's text starts on one line. */
@Composable
private fun SwitcherIcon(@DrawableRes icon: Int) =
    Icon(painterResource(icon), null, Modifier.size(24.dp))

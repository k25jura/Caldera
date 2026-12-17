package io.github.expressivevulcan.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import androidx.compose.foundation.gestures.Orientation
import io.github.expressivevulcan.ui.components.swipeStep
import io.github.expressivevulcan.ui.account.AccountAvatar
import io.github.expressivevulcan.ui.attendance.AttendanceScreen
import io.github.expressivevulcan.ui.components.AvatarButton
import io.github.expressivevulcan.ui.components.FloatingNavPill
import io.github.expressivevulcan.ui.components.GlassCircleButton
import io.github.expressivevulcan.ui.components.GlassMenu
import io.github.expressivevulcan.ui.components.GlassMenuItem
import io.github.expressivevulcan.ui.components.GlassSurface
import io.github.expressivevulcan.ui.components.LocalTabAlpha
import io.github.expressivevulcan.ui.components.LocalTabRise
import io.github.expressivevulcan.ui.components.MoreNavButton
import io.github.expressivevulcan.ui.components.NavPillItem
import io.github.expressivevulcan.ui.components.PageOverlaySlot
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.ScreenMargin
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.components.pageHeaderFade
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
private val TabRise = 18.dp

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
    var moreAnchor by remember { mutableStateOf(Rect.Zero) }
    var switcherOpen by remember { mutableStateOf(false) }
    var switcherAnchor by remember { mutableStateOf(Rect.Zero) }

    val locale = rememberLocale()
    // Today is headed by the date, with the name of a day off under it.
    val onToday = tab == HomeTab.Today
    val title = if (onToday) weekdayDayMonth(state.today.date, locale).replaceFirstChar { it.titlecase(locale) } else stringResource(tab.title)
    val subtitle = state.today.holiday.takeIf { onToday }

    PageScaffold(
        hazeState = hazeState,
        modifier = modifier,
        chrome = {
            HomeTopBar(
                title = title,
                subtitle = subtitle,
                shell = state.shell,
                banner = banner,
                hazeState = hazeState,
                onOpenAccount = onOpenAccount,
                onOpenSwitcher = { bounds ->
                    switcherAnchor = bounds
                    switcherOpen = true
                },
                markAllReadInToolbar = markAllReadInToolbar,
                onToolbarAction = {
                    if (markAllReadInToolbar) onEvent(HomeEvent.MarkAllRead(state.updates))
                    else onEvent(HomeEvent.Refresh)
                },
                onSwipeAccount = { step ->
                    val accounts = state.shell.accounts
                    val current = accounts.indexOfFirst { it.id == state.shell.activeAccountId }
                    if (current >= 0 && accounts.size > 1) {
                        onEvent(HomeEvent.SwitchAccount(accounts[(current + step + accounts.size) % accounts.size].id))
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = ScreenMargin, vertical = 12.dp),
            ) {
                FloatingNavPill(
                    items = pillTabs.map { it.navItem(state) },
                    selectedIndex = pillTabs.indexOf(tab).takeIf { it >= 0 },
                    onSelect = { selectTab(pillTabs[it]) },
                    hazeState = hazeState,
                    modifier = Modifier.weight(1f).testTag("tab_bar").swipeStep(Orientation.Horizontal) {
                        val current = pillTabs.indexOf(tab)
                        val target = if (current != -1) current + it else if (it > 0) 0 else pillTabs.lastIndex
                        pillTabs.getOrNull(target)?.let(selectTab)
                    },
                )
                MoreNavButton(
                    selected = tab.takeIf { it.isExtra }?.navItem(state),
                    contentDescription = stringResource(R.string.action_more_pages),
                    onClick = { bounds ->
                        moreAnchor = bounds
                        moreOpen = true
                    },
                    hazeState = hazeState,
                    unread = mailUnread > 0 || state.updates.tests.isNotEmpty() || state.updates.schoolInfo.isNotEmpty(),
                )
            }
            GlassMenu(
                expanded = switcherOpen,
                anchor = switcherAnchor,
                onDismiss = { switcherOpen = false },
                items = switcherItems(state.shell, onEvent, onOpenAccount, onAddAccount, onOpenSettings),
                // The avatar sits at the start of the page, so the menu grows from there.
                fromStart = true,
            )
            GlassMenu(
                expanded = moreOpen,
                anchor = moreAnchor,
                onDismiss = { moreOpen = false },
                items = buildList {
                    add(GlassMenuItem(stringResource(R.string.journal_mail), R.drawable.ic_mail,
                        unread = mailUnread > 0, onClick = onOpenMail))
                    add(GlassMenuItem(stringResource(R.string.journal_homework), R.drawable.ic_edit, onClick = onHomework))
                    extraTabs.forEach { page ->
                        add(GlassMenuItem(stringResource(page.title), page.icon, selected = page == tab, unread = page.hasUnread(state), onClick = { selectTab(page) }))
                    }
                    add(GlassMenuItem(stringResource(R.string.journal_school), R.drawable.ic_school, onClick = onSchool))
                    add(GlassMenuItem(stringResource(R.string.tab_teachers), R.drawable.ic_person, onClick = onOpenTeachers))
                    // With no rows the page would only be empty.
                    if (state.shell.school.hasInfo) {
                        add(GlassMenuItem(stringResource(R.string.account_school_info), R.drawable.ic_info, unread = state.updates.schoolInfo.isNotEmpty(), onClick = onOpenSchoolInfo))
                    }
                    if (state.updates.keys.isNotEmpty() || state.updates.grades.isNotEmpty()) {
                        add(GlassMenuItem.Divider)
                        add(GlassMenuItem(stringResource(R.string.today_mark_all_read), R.drawable.ic_task_alt,
                            onClick = { onEvent(HomeEvent.MarkAllRead(state.updates)) }))
                    }
                },
            )
        },
    ) {
        val refreshState = rememberPullToRefreshState()
        val padding = pageContentPadding(extraTop = if (banner != null) BannerHeight else 0.dp)
        PullToRefreshBox(
            isRefreshing = state.shell.isSyncing,
            onRefresh = { onEvent(HomeEvent.Refresh) },
            state = refreshState,
            indicator = {
                // In the overlay and raised, because the calendar floats there above the page and would cover it.
                PageOverlaySlot {
                    PullToRefreshDefaults.LoadingIndicator(
                        state = refreshState,
                        isRefreshing = state.shell.isSyncing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .zIndex(1f)
                            .statusBarsPadding()
                            .padding(top = 60.dp)
                            .testTag("refresh_indicator"),
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            // The tab and its floating content share one opacity and position, even if another tab
            // is selected before this one settles.
            AnimatedContent(
                targetState = tab,
                transitionSpec = { EnterTransition.None togetherWith ExitTransition.None },
                label = "tab",
            ) { shown ->
                val progress = transition.animateFloat(transitionSpec = { AppSpring.tab() }, label = "tab") {
                    if (it == EnterExitState.Visible) 1f else 0f
                }
                val rise = with(LocalDensity.current) { TabRise.toPx() }
                val drift = transition.animateFloat(transitionSpec = { AppSpring.tab() }, label = "tab rise") {
                    if (it == EnterExitState.PreEnter) rise else 0f
                }
                val alpha = remember(progress) { { progress.value.coerceIn(0f, 1f) } }
                val offset = remember(drift) { { drift.value } }
                // Keeps each tab's scroll position, open subjects and selected day while it is away.
                tabStates.SaveableStateProvider(shown.name) {
                    CompositionLocalProvider(LocalTabAlpha provides alpha, LocalTabRise provides offset) {
                        Box(Modifier.fillMaxSize().graphicsLayer {
                            this.alpha = alpha()
                            translationY = offset()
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
private fun HomeTab.navItem(state: HomeUiState) = NavPillItem(icon, selectedIcon, stringResource(title), hasUnread(state))

private fun HomeTab.hasUnread(state: HomeUiState) = when (this) {
    HomeTab.Today -> state.today.newGrades.isNotEmpty() || state.today.attendance.isNotEmpty() ||
        state.today.tests.any { it.reviewKey() in state.updates.tests } ||
        state.today.changes.any { it.reviewKey() in state.updates.timetable }
    HomeTab.Grades -> state.updates.grades.isNotEmpty() || state.updates.behaviour.isNotEmpty()
    HomeTab.Attendance -> state.updates.attendance.isNotEmpty()
    HomeTab.Timetable -> state.updates.timetable.isNotEmpty()
    HomeTab.Tests -> state.updates.tests.isNotEmpty()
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
            var avatarBounds by remember { mutableStateOf(Rect.Zero) }
            val active = shell.accounts.firstOrNull { it.id == shell.activeAccountId }
            AvatarButton(
                initials = shell.initials,
                picturePath = active?.picturePath,
                contentDescription = stringResource(R.string.action_open_account),
                onClick = onOpenAccount,
                onLongClick = { onOpenSwitcher(avatarBounds) },
                longClickLabel = stringResource(R.string.action_switch_account),
                modifier = Modifier.testTag("avatar_button")
                    .swipeStep(Orientation.Vertical, enabled = shell.accounts.size > 1, onStep = onSwipeAccount)
                    .onGloballyPositioned { avatarBounds = it.boundsInRoot() },
            )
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
                icon = if (markAllReadInToolbar) R.drawable.ic_task_alt else R.drawable.ic_refresh,
                contentDescription = stringResource(if (markAllReadInToolbar) R.string.today_mark_all_read else R.string.action_refresh),
                onClick = onToolbarAction,
                hazeState = hazeState,
            )
        }
        banner?.let {
            GlassSurface(hazeState, CircleShape) {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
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
    Icon(painterResource(icon), null, Modifier.size(24.dp), MaterialTheme.colorScheme.primary)

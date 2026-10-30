package io.github.expressivevulcan.ui.home

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import io.github.expressivevulcan.R
import io.github.expressivevulcan.ui.attendance.AttendanceScreen
import io.github.expressivevulcan.ui.components.AvatarButton
import io.github.expressivevulcan.ui.components.FloatingNavPill
import io.github.expressivevulcan.ui.components.GlassCircleButton
import io.github.expressivevulcan.ui.components.GlassSurface
import io.github.expressivevulcan.ui.components.NavPillItem
import io.github.expressivevulcan.ui.components.PageScaffold
import io.github.expressivevulcan.ui.components.ScreenMargin
import io.github.expressivevulcan.ui.components.pageContentPadding
import io.github.expressivevulcan.ui.grades.GradesScreen
import io.github.expressivevulcan.ui.shell.ShellUiState
import io.github.expressivevulcan.ui.shell.syncFailureText
import io.github.expressivevulcan.ui.timetable.TimetableScreen
import io.github.expressivevulcan.ui.today.TodayScreen

private enum class HomeTab(@StringRes val title: Int, val icon: Int, val selectedIcon: Int) {
    Today(R.string.tab_today, R.drawable.ic_home, R.drawable.ic_home_fill),
    Grades(R.string.tab_grades, R.drawable.ic_star, R.drawable.ic_star_fill),
    Timetable(R.string.tab_timetable, R.drawable.ic_calendar_month, R.drawable.ic_calendar_month_fill),
    Attendance(R.string.tab_attendance, R.drawable.ic_task_alt, R.drawable.ic_task_alt_fill),
}

private val BannerHeight = 40.dp

@Composable
fun HomeShell(
    state: HomeUiState,
    onEvent: (HomeEvent) -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.Today) }
    val hazeState = rememberHazeState()
    val tabStates = rememberSaveableStateHolder()
    val banner = syncFailureText(state.shell) ?: if (state.shell.isSample) stringResource(R.string.sample_banner) else null
    val motion = MaterialTheme.motionScheme

    PageScaffold(
        hazeState = hazeState,
        modifier = modifier,
        chrome = {
            HomeTopBar(
                title = stringResource(tab.title),
                shell = state.shell,
                banner = banner,
                hazeState = hazeState,
                onOpenAccount = onOpenAccount,
                onRefresh = { onEvent(HomeEvent.Refresh) },
                modifier = Modifier.align(Alignment.TopCenter),
            )
            FloatingNavPill(
                items = HomeTab.entries.map { NavPillItem(it.icon, it.selectedIcon, stringResource(it.title)) },
                selectedIndex = tab.ordinal,
                onSelect = { tab = HomeTab.entries[it] },
                hazeState = hazeState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = ScreenMargin, vertical = 12.dp),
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
                PullToRefreshDefaults.LoadingIndicator(
                    state = refreshState,
                    isRefreshing = state.shell.isSyncing,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 60.dp),
                )
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    (fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), initialScale = 0.96f))
                        .togetherWith(fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec(), targetScale = 0.98f))
                },
                label = "tab",
            ) { shown ->
                // Keeps each tab's scroll position, open subjects and selected day while it is away.
                tabStates.SaveableStateProvider(shown.name) {
                    when (shown) {
                        HomeTab.Today -> TodayScreen(state.today, { tab = HomeTab.Grades }, padding)
                        HomeTab.Grades -> GradesScreen(state.grades, padding)
                        HomeTab.Timetable -> TimetableScreen(state.timetable, padding)
                        HomeTab.Attendance -> AttendanceScreen(state.attendance, padding)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    title: String,
    shell: ShellUiState,
    banner: String?,
    hazeState: HazeState,
    onOpenAccount: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.statusBarsPadding().padding(horizontal = ScreenMargin, vertical = 8.dp).fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            AvatarButton(shell.initials, stringResource(R.string.action_open_account), onOpenAccount)
            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("page_title"))
            }
            GlassCircleButton(
                icon = R.drawable.ic_refresh,
                contentDescription = stringResource(R.string.action_refresh),
                onClick = onRefresh,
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

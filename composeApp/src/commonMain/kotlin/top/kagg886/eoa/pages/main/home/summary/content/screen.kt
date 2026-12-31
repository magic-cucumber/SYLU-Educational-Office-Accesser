package top.kagg886.eoa.pages.main.home.summary.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.Badge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import org.orbitmvi.orbit.compose.collectAsState
import org.orbitmvi.orbit.compose.collectSideEffect
import top.kagg886.backend.config.AppInitializeMMKV
import top.kagg886.backend.config.AppLoginPropertiesMMKV
import top.kagg886.eoa.LocalNavController
import top.kagg886.eoa.LocalNavigationSuiteType
import top.kagg886.eoa.LocalSnackBarHost
import top.kagg886.eoa.component.ErrorPage
import top.kagg886.eoa.component.reveal.ContainerArrow
import top.kagg886.eoa.component.reveal.RevealContainer
import top.kagg886.eoa.component.reveal.revealableAutoMeasured
import top.kagg886.eoa.pages.main.MainRoute
import top.kagg886.eoa.pages.main.home.EOAHomeModule
import top.kagg886.eoa.pages.main.home.HomeScreen
import top.kagg886.eoa.pages.main.home.course.conflict.CourseConflictRoute
import top.kagg886.eoa.pages.main.home.course.export_calender.CourseExportCalenderRoute
import top.kagg886.eoa.pages.main.home.course.export_ics.CourseExportIcsRoute
import top.kagg886.eoa.pages.main.home.course.manage.list.CourseManageListRoute
import top.kagg886.eoa.pages.main.home.exam.detail.ExamDetailRoute
import top.kagg886.eoa.pages.main.home.exam.statistic.ExamStatisticRoute
import top.kagg886.eoa.pages.main.home.summary.content.components.RankedSummaryModule
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryBentoGrid
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryBentoGridPlaceholder
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryKpiCarousel
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryKpiCarouselPlaceholder
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryQuickActions
import top.kagg886.eoa.pages.main.home.summary.exam.SummaryUpcomingExamRoute
import top.kagg886.eoa.pages.main.home.summary.extend.SummaryExperimentRoute
import top.kagg886.eoa.pages.main.home.summary.notice.SystemNoticeRoute
import top.kagg886.eoa.pages.main.home.summary.today.SummaryTodayRemainingRoute
import top.kagg886.eoa.pages.main.home.summary.tomorrow.SummaryTomorrowCourseRoute
import top.kagg886.eoa.pages.main.home.target
import top.kagg886.eoa.pages.main.settings.SettingsRoute
import top.kagg886.eoa.pages.main.settings.sync.SyncSettingsRoute
import top.kagg886.eoa.util.SnackBarType
import top.kagg886.eoa.util.isNavigationBar
import top.kagg886.eoa.util.longshot.miuiLongShotSupport
import top.kagg886.eoa.util.shared.applyIf
import top.kagg886.eoa.util.showSnackBar

@Serializable
data object SummaryContentRoute

@Composable
fun SummaryContentScreen() {
    val currentClient by AppLoginPropertiesMMKV.clientIdFlow.collectAsState()
    val isGraduateClient = currentClient == GRADUATE_CLIENT_ID

    RevealContainer(
        steps = if (isGraduateClient) 2 else 3,
        field = AppInitializeMMKV::tutorialSummary,
    ) {
        val nav = LocalNavController.current
        val snack = LocalSnackBarHost.current
        val suiteType = LocalNavigationSuiteType.current

        val suiteArrow = when (suiteType) {
            NavigationSuiteType.ShortNavigationBarCompact,
            NavigationSuiteType.ShortNavigationBarMedium,
            NavigationSuiteType.NavigationBar -> ContainerArrow.Top

            else -> ContainerArrow.End
        }

        val fabArrow = when (suiteType) {
            NavigationSuiteType.ShortNavigationBarCompact,
            NavigationSuiteType.ShortNavigationBarMedium,
            NavigationSuiteType.NavigationBar -> ContainerArrow.Top

            else -> ContainerArrow.Bottom
        }

        val model = summaryViewModelOrNull() ?: return@RevealContainer
        val state by model.collectAsState()

        model.collectSideEffect { effect ->
            when (effect) {
                is SummarySideEffect.NavigateToOverlay -> {
                    val overlayRoute: Any = when (effect.target) {
                        SummaryOverlayTarget.UPCOMING_EXAMS -> SummaryUpcomingExamRoute
                        SummaryOverlayTarget.TODAY_REMAINING -> SummaryTodayRemainingRoute
                        SummaryOverlayTarget.TOMORROW_COURSES -> SummaryTomorrowCourseRoute
                        SummaryOverlayTarget.EXPERIMENT_CLASSES -> SummaryExperimentRoute
                        SummaryOverlayTarget.SYSTEM_NOTICE -> SystemNoticeRoute
                    }
                    nav.navigate(overlayRoute) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                is SummarySideEffect.NavigateToModule -> {
                    if (effect.module != EOAHomeModule.SUMMARY) {
                        nav.navigate(effect.module.target) {
                            popUpTo(MainRoute)
                            launchSingleTop = true
                        }
                    }
                }

                is SummarySideEffect.NavigateToCourseInfo -> {
                    nav.navigate(effect.route) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                is SummarySideEffect.NavigateToConflictInfo -> {
                    nav.navigate(CourseConflictRoute(effect.startTime, effect.endTime)) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                is SummarySideEffect.NavigateToExamDetail -> {
                    nav.navigate(ExamDetailRoute(effect.examId)) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                is SummarySideEffect.NavigateToExamStatistic -> {
                    nav.navigate(ExamStatisticRoute(year = effect.year, term = effect.term)) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                SummarySideEffect.NavigateToCourseManage -> {
                    nav.navigate(CourseManageListRoute) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                SummarySideEffect.NavigateToExportIcs -> {
                    nav.navigate(CourseExportIcsRoute) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                SummarySideEffect.NavigateToExportCalendar -> {
                    nav.navigate(CourseExportCalenderRoute) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                SummarySideEffect.NavigateToSyncSettings -> {
                    nav.navigate(SyncSettingsRoute) {
                        popUpTo<SummaryContentRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                }

                is SummarySideEffect.Toast -> {
                    snack.showSnackBar(
                        type = effect.type,
                        title = when (effect.type) {
                            SnackBarType.Success -> "成功"
                            SnackBarType.Warning -> "警告"
                            SnackBarType.Error -> "错误"
                            SnackBarType.Info -> "信息"
                        },
                        description = effect.message,
                    )
                }
            }
        }

        val unreadNoticeCount = (state as? SummaryState.Success)?.unreadNoticeCount ?: 0

        val homeFabModifier = Modifier.applyIf(!isGraduateClient) {
            revealableAutoMeasured(2, fabArrow) {
                Text("点这里查看学校通知，重要消息会集中放在这里。")
            }
        }
        val homeNavigationModifier = Modifier.revealableAutoMeasured(0, suiteArrow) {
            Text("这里是主导航。可以在概要、课表、考试等页面之间切换。")
        }

        HomeScreen(
            route = EOAHomeModule.SUMMARY,
            suite = {
                title {
                    Text("概要")
                }
                menu {
                    IconButton(
                        onClick = {
                            nav.navigate(SettingsRoute)
                        },
                        modifier = Modifier.revealableAutoMeasured(1, ContainerArrow.Bottom) {
                            Text("这里可以打开设置，修改账号、同步和显示相关选项。")
                        },
                    ) {
                        Icon(Icons.Default.AccountBox, contentDescription = "设置")
                    }
                }
                navigationModifier(homeNavigationModifier)

                if (!isGraduateClient) {
                    fab(
                        badge = {
                            if (unreadNoticeCount > 0) {
                                Badge(containerColor = MaterialTheme.colorScheme.error) {
                                    Text("$unreadNoticeCount")
                                }
                            }
                        },
                        modifier = homeFabModifier,
                    ) {
                        text { Text("通知") }
                        icon { Icon(Icons.Default.Mail, "mail") }
                        onClick {
                            model.openOverlay(SummaryOverlayTarget.SYSTEM_NOTICE)
                        }
                    }
                }
            },
        ) {
            SummaryDashboardContent(
                state = state,
                onModuleClick = { model.onModuleClicked(it) },
                onExamDetailClick = { model.redirectToExamDetail(it) },
                onExamCourseClick = { model.redirectToExamCourse(it) },
                onQuickAction = { model.redirectToQuickAction(it) },
            )
        }
    }
}

@Composable
private fun SummaryDashboardContent(
    state: SummaryState,
    onModuleClick: (RankedSummaryModule) -> Unit,
    onExamDetailClick: (Long) -> Unit,
    onExamCourseClick: (Long) -> Unit,
    onQuickAction: (SummaryQuickAction) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val suiteType = LocalNavigationSuiteType.current
        val isExpanded = !suiteType.isNavigationBar && maxWidth >= 720.dp
        val horizontalContentPadding = if (isExpanded) 32.dp else 16.dp
        val contentPadding = PaddingValues(
            start = horizontalContentPadding,
            top = if (isExpanded) 16.dp else 8.dp,
            end = horizontalContentPadding,
            bottom = 24.dp,
        )

        val lazyListState = rememberLazyListState()

        LazyColumn(
            state = lazyListState,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize().miuiLongShotSupport(lazyListState),
        ) {
            when (state) {
                is SummaryState.Failed -> item(key = "failed") {
                    ErrorPage(
                        title = {
                            Text("数据同步失败")
                        },
                        message = {
                            Text(state.msg)
                        },
                        modifier = Modifier.fillMaxWidth().fillParentMaxHeight(0.72f),
                    )
                }

                SummaryState.Loading -> {
                    item(key = "kpi-carousel-placeholder") {
                        SummaryKpiCarouselPlaceholder(modifier = Modifier.fillMaxWidth())
                    }
                    item(key = "bento-grid-placeholder") {
                        SummaryBentoGridPlaceholder(modifier = Modifier.fillMaxWidth())
                    }
                }

                is SummaryState.Success -> {
                    if (state.carouselModules.isNotEmpty()) {
                        item(key = "kpi-carousel") {
                            SummaryKpiCarousel(
                                items = state.carouselModules,
                                inProgressCourse = state.inProgressCourse,
                                onItemClick = onModuleClick,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    if (state.bentoModules.isNotEmpty()) {
                        item(key = "bento-grid") {
                            SummaryBentoGrid(
                                state = state,
                                isExpanded = isExpanded,
                                onModuleClick = onModuleClick,
                                onExamDetailClick = onExamDetailClick,
                                onExamCourseClick = onExamCourseClick,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    item(key = "quick-actions") {
                        SummaryQuickActions(
                            isGraduateClient = state.isGraduateClient,
                            onCourseManage = { onQuickAction(SummaryQuickAction.COURSE_MANAGE) },
                            onExportIcs = { onQuickAction(SummaryQuickAction.EXPORT_ICS) },
                            onExportCalendar = { onQuickAction(SummaryQuickAction.EXPORT_CALENDAR) },
                            onExamStatistic = { onQuickAction(SummaryQuickAction.EXAM_STATISTIC) },
                            onNavigateSecondClass = { onQuickAction(SummaryQuickAction.SECOND_CLASS) },
                            onNavigateFitness = { onQuickAction(SummaryQuickAction.FITNESS) },
                            onNavigateLinks = { onQuickAction(SummaryQuickAction.LINKS) },
                            onSyncSettings = { onQuickAction(SummaryQuickAction.SYNC_SETTINGS) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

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
import top.kagg886.eoa.pages.main.home.course.manage.list.CourseManageListRoute
import top.kagg886.eoa.pages.main.home.exam.detail.ExamDetailRoute
import top.kagg886.eoa.pages.main.home.summary.content.components.RankedSummaryModule
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryBentoGrid
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryBentoGridPlaceholder
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryKpiCarousel
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryKpiCarouselPlaceholder
import top.kagg886.eoa.pages.main.home.summary.exam.SummaryUpcomingExamRoute
import top.kagg886.eoa.pages.main.home.summary.extend.SummaryExperimentRoute
import top.kagg886.eoa.pages.main.home.summary.notice.SystemNoticeRoute
import top.kagg886.eoa.pages.main.home.summary.today.SummaryTodayRemainingRoute
import top.kagg886.eoa.pages.main.home.summary.tomorrow.SummaryTomorrowCourseRoute
import top.kagg886.eoa.pages.main.home.target
import top.kagg886.eoa.pages.main.settings.SettingsRoute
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

    val model = summaryViewModelOrNull() ?: return
    val state by model.collectAsState()
    val dashboard = state as? SummaryState.Success
    val carouselSteps = if (dashboard?.carouselModules.isNullOrEmpty()) 0 else 2
    val cardSteps = if (dashboard?.bentoModules.isNullOrEmpty()) 0 else 1
    val fabStep = carouselSteps + cardSteps

    RevealContainer(
        steps = fabStep + if (isGraduateClient || dashboard == null) 0 else 1,
        field = AppInitializeMMKV::tutorialSummary,
    ) {
        val nav = LocalNavController.current
        val snack = LocalSnackBarHost.current
        val fabArrow = if (LocalNavigationSuiteType.current.isNavigationBar) ContainerArrow.Top else ContainerArrow.Bottom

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

                SummarySideEffect.NavigateToCourseManage -> {
                    nav.navigate(CourseManageListRoute) {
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

        val unreadNoticeCount = dashboard?.unreadNoticeCount ?: 0
        val homeFabModifier = Modifier.applyIf(!isGraduateClient && dashboard != null) {
            revealableAutoMeasured(fabStep, fabArrow) {
                Text("点击这里查看学校通知，一般调课放假会在这里发布。")
            }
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
                    ) {
                        Icon(Icons.Default.AccountBox, contentDescription = "设置")
                    }
                }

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
                                modifier = Modifier.fillMaxWidth().revealableAutoMeasured(
                                    step = if (state.carouselModules.isEmpty()) 0 else 2,
                                    arrow = ContainerArrow.Top,
                                ) {
                                    Text("更多教务信息会以卡片形式展示在这里，部分卡片支持点击查看详情。")
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

package top.kagg886.eoa.pages.main.home.course.detail

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Pending
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eygraber.compose.placeholder.PlaceholderHighlight
import com.eygraber.compose.placeholder.material3.placeholder
import com.eygraber.compose.placeholder.material3.shimmer
import kotlinx.coroutines.flow.drop
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import org.orbitmvi.orbit.compose.collectAsState
import org.orbitmvi.orbit.compose.collectSideEffect
import top.kagg886.eoa.component.BackIconButton
import top.kagg886.eoa.component.ErrorPage
import top.kagg886.eoa.LocalNavController
import top.kagg886.eoa.LocalNavigationSuiteType
import top.kagg886.eoa.pages.main.MainRouteViewState.Empty.toViewModelKey
import top.kagg886.eoa.pages.main.home.EOAHomeModule
import top.kagg886.eoa.pages.main.home.HomeScreen
import top.kagg886.eoa.pages.main.home.exam.list.content.ExamNotificationItemBean
import top.kagg886.eoa.pages.main.mainViewModelOrNull
import top.kagg886.eoa.pages.rootViewModel
import top.kagg886.eoa.util.SnackBarType
import top.kagg886.eoa.util.isNavigationBar
import top.kagg886.eoa.util.shared.LocalAnimatedContentScope
import top.kagg886.eoa.util.shared.OverlayClip
import top.kagg886.eoa.util.shared.applyIf
import top.kagg886.eoa.util.shared.rememberSharedContentState
import top.kagg886.eoa.util.shared.shareBoundsComposed
import top.kagg886.util.toFixed

@Serializable
data class CourseDetailRoute(
    val recordId: Long,
    val type: String? = null,
)

fun CourseDetailRoute(
    recordId: Long,
    source: String,
    startTime: LocalDateTime,
    endTime: LocalDateTime,
) = CourseDetailRoute(
    recordId = recordId,
    type = "$source-$startTime-$endTime",
)

val CourseDetailRoute.sharedBoundsKey: String?
    get() = type?.let { "$it-course-to-detail-$recordId" }


@Composable
fun CourseDetailScreen(route: CourseDetailRoute) = HomeScreen(
    route = EOAHomeModule.COURSE,
    suite = {
        title { Text("课程详情") }
        back {
            BackIconButton()
        }
    },
) {
    val rootModel = rootViewModel()
    val rootState by rootModel.collectAsState()

    val mainViewModel = mainViewModelOrNull() ?: return@HomeScreen
    val nav = LocalNavController.current
    val syncState by mainViewModel.collectAsState()
    val model = viewModel<CourseDetailViewModel>(key = syncState.toViewModelKey()) {
        CourseDetailViewModel(route.recordId, syncState, mainViewModel.database,rootState.showHolidayCourse)
    }

    val state by model.collectAsState()

    model.collectSideEffect {
        when (it) {
            is CourseDetailSideEffect.ShowToast -> {
                mainViewModel.toast(type = SnackBarType.Info, it.message)
            }
            CourseDetailSideEffect.NavigateBack -> {
                nav.popBackStack()
            }
        }
    }

    CourseDetailScreenContent(state, route)
}

@Composable
private fun CourseDetailScreenContent(state: CourseDetailState, route: CourseDetailRoute) {
    val sharedBoundsKey = route.sharedBoundsKey
    val rootModifier = Modifier
        .applyIf(sharedBoundsKey) { key ->
            shareBoundsComposed(
                sharedContentState = rememberSharedContentState(
                    key = key
                ),
                animatedVisibilityScope = LocalAnimatedContentScope.current,
                resizeMode = RemeasureToBounds,
                clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(12.dp))
            )
        }

    when (state) {
        is CourseDetailState.Failed -> {
            ErrorPage(
                title = { Text("课程加载失败") },
                message = { Text(state.msg) },
                modifier = rootModifier
            )
        }

        CourseDetailState.Loading -> {
            CourseDetailScreenSuccess(null, rootModifier)
        }

        is CourseDetailState.Success -> {
            CourseDetailScreenSuccess(state, rootModifier)
        }
    }
}

@Composable
private fun CourseDetailScreenSuccess(
    state: CourseDetailState.Success?,
    modifier: Modifier = Modifier
) {
    val design = LocalNavigationSuiteType.current
    when (design) {
        NavigationSuiteType.ShortNavigationBarCompact,
        NavigationSuiteType.ShortNavigationBarMedium,
        NavigationSuiteType.NavigationBar -> {
            CourseDetailPanelPhone(state, modifier)
        }

        NavigationSuiteType.WideNavigationRailCollapsed,
        NavigationSuiteType.NavigationRail -> {
            CourseDetailPanelTablet(state, modifier)
        }

        NavigationSuiteType.WideNavigationRailExpanded,
        NavigationSuiteType.NavigationDrawer -> {
            CourseDetailPanelTablet(state, modifier)
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun CourseDetailPanelPhone(
    state: CourseDetailState.Success?,
    modifier: Modifier = Modifier
) {
    val visible by remember(state) {
        derivedStateOf {
            state == null
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 课程卡片
        CourseCard(
            state = state,
            visible = visible,
            modifier = Modifier
        )

        // 课程详情
        CourseDetails(state, visible)

        // 即将到来的考试
        UpcomingExams(state)

        // 上课时间
        ClassSchedule(state, visible)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun CourseDetailPanelTablet(
    state: CourseDetailState.Success?,
    modifier: Modifier = Modifier
) {
    val visible by remember(state) {
        derivedStateOf {
            state == null
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 课程卡片与课程详情排一行
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 课程卡片
            CourseCard(
                state = state,
                visible = visible,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )

            // 课程详情
            CourseDetails(
                state,
                visible,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        // 即将到来的考试
        UpcomingExams(state)

        // 上课时间
        ClassSchedule(state, visible)
    }
}

@Composable
private fun CourseCard(
    state: CourseDetailState.Success?,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    OutlinedCard(
        modifier = modifier
            .fillMaxWidth()
            .placeholder(
                visible = visible,
                highlight = PlaceholderHighlight.shimmer()
            ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = state?.entity?.name ?: "",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.placeholder(
                    visible = visible,
                    highlight = PlaceholderHighlight.shimmer()
                )
            )

            Spacer(modifier = Modifier.height(8.dp))

            // 课程类型badge
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.placeholder(
                    visible = visible,
                    highlight = PlaceholderHighlight.shimmer()
                )
            ) {
                AssistChip(
                    enabled = state?.entity?.isDegreeRequired == true,
                    onClick = {},
                    shape = RoundedCornerShape(8.dp),
                    label = { Text("学位课") },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        leadingIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        trailingIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                )

                AssistChip(
                    enabled = state?.entity?.isExaminable == true,
                    onClick = {},
                    shape = RoundedCornerShape(8.dp),
                    label = { Text("考试课") },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        leadingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        trailingIconContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))


            AssistChip(
                enabled = false,
                onClick = {},
                shape = RoundedCornerShape(8.dp),
                label = {
                    Text("课程进度： ${((state?.progress ?: 0f) * 100).toFixed(2)}%")
                },
                modifier = Modifier.placeholder(
                    visible = visible,
                    highlight = PlaceholderHighlight.shimmer()
                ),
                colors = AssistChipDefaults.assistChipColors(
                    disabledContainerColor = AssistChipDefaults.assistChipColors().containerColor,
                    disabledLabelColor = AssistChipDefaults.assistChipColors().labelColor,
                    disabledLeadingIconContentColor = AssistChipDefaults.assistChipColors().leadingIconContentColor,
                    disabledTrailingIconContentColor = AssistChipDefaults.assistChipColors().trailingIconContentColor,
                )
            )
        }
    }
}

@Composable
private fun CourseDetails(
    state: CourseDetailState.Success?,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .placeholder(
                visible = visible,
                highlight = PlaceholderHighlight.shimmer()
            ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "课程详情",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.placeholder(
                    visible = visible,
                    highlight = PlaceholderHighlight.shimmer()
                )
            )

            DetailItem("教师", state?.entity?.teacherName ?: "", visible)
            DetailItem("学分", state?.entity?.credits?.toString() ?: "", visible)
            DetailItem(
                "自定义课程",
                if (state?.entity?.isUserAdded == true) "是" else "否",
                visible
            )

        }
    }
}

@Composable
private fun UpcomingExams(
    state: CourseDetailState.Success?,
    modifier: Modifier = Modifier
) {
    val notifications = state?.notifications.orEmpty()
    if (notifications.isEmpty()) {
        return
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "即将到来的考试",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )

            if (!LocalNavigationSuiteType.current.isNavigationBar) {
                for (chunk in notifications.chunked(2)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UpcomingExamUnitData(
                            modifier = Modifier.weight(1f),
                            notification = chunk[0],
                        )

                        if (chunk.size == 1) {
                            return@Row
                        }

                        UpcomingExamUnitData(
                            modifier = Modifier.weight(1f),
                            notification = chunk[1],
                        )
                    }
                }
                return@Column
            }

            for (notification in notifications) {
                UpcomingExamUnitData(
                    notification = notification,
                )
            }
        }
    }
}

@Composable
private fun UpcomingExamUnitData(
    modifier: Modifier = Modifier,
    notification: ExamNotificationItemBean,
) {
    ListItem(
        modifier = modifier,
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = MaterialTheme.colorScheme.onErrorContainer,
            leadingIconColor = MaterialTheme.colorScheme.onErrorContainer,
            supportingColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.78f),
        ),
        leadingContent = {
            Icon(
                imageVector = Icons.Default.Event,
                contentDescription = "",
            )
        },
        content = {
            Text(notification.room)
        },
        supportingContent = {
            Text(notification.examTimeText)
        }
    )
}

@Composable
private fun DetailItem(
    label: String,
    value: String,
    visible: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.placeholder(
                visible = visible,
                highlight = PlaceholderHighlight.shimmer()
            )
        )

        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.placeholder(
                visible = visible,
                highlight = PlaceholderHighlight.shimmer()
            )
        )
    }
}

@Composable
private fun ClassSchedule(
    state: CourseDetailState.Success?,
    visible: Boolean,
    modifier: Modifier = Modifier
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "上课时间",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.placeholder(
                visible = visible,
                highlight = PlaceholderHighlight.shimmer()
            )
        )

        if (!LocalNavigationSuiteType.current.isNavigationBar) {
            for (record in (state?.records ?: List(6) { null }).chunked(2)) {
                Row(
                    modifier,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ClassUnitData(
                        modifier = Modifier.weight(1f),
                        record = record[0],
                        visible = visible
                    )

                    if (record.size == 1) {
                        return@Row
                    }

                    ClassUnitData(
                        modifier = Modifier.weight(1f),
                        record = record[1],
                        visible = visible
                    )
                }
            }
            return@Column
        }

        for (record in state?.records ?: List(3) { null }) {
            ClassUnitData(
                modifier, record, visible
            )
        }
    }
}

@Composable
private fun ClassUnitData(
    modifier: Modifier = Modifier,
    record: CourseRecordAndProgress?,
    visible: Boolean
) {
    ListItem(
        modifier = modifier,
        leadingContent = {
            record?.progressStatus?.let {
                Icon(
                    imageVector = when (it) {
                        CourseRecordAndProgress.ProgressStatus.NotStarted -> Icons.Default.Pending
                        CourseRecordAndProgress.ProgressStatus.InProgress -> Icons.Default.Route
                        CourseRecordAndProgress.ProgressStatus.Completed -> Icons.Default.TaskAlt
                    },
                    contentDescription = ""
                )
            }
        },
        content = {
            Text(
                record?.start?.date.toString(),
                modifier = Modifier.placeholder(
                    visible = visible,
                    highlight = PlaceholderHighlight.shimmer()
                )
            )
        },
        supportingContent = {
            Text(
                "${record?.start?.time.toString()} - ${record?.end?.time.toString()}",
                modifier = Modifier.placeholder(
                    visible = visible,
                    highlight = PlaceholderHighlight.shimmer()
                )
            )
        }
    )
}

package top.kagg886.eoa.pages.main.home.exam.list.content

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eygraber.compose.placeholder.PlaceholderHighlight
import com.eygraber.compose.placeholder.material3.placeholder
import com.eygraber.compose.placeholder.material3.shimmer
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.orbitmvi.orbit.compose.collectAsState
import top.kagg886.backend.config.AppInitializeMMKV
import top.kagg886.backend.database.dao.ExamEntity
import top.kagg886.eoa.LocalNavigationSuiteType
import top.kagg886.eoa.component.ErrorPage
import top.kagg886.eoa.component.reveal.ContainerArrow
import top.kagg886.eoa.component.reveal.RevealContainer
import top.kagg886.eoa.component.reveal.revealableAutoMeasured
import top.kagg886.eoa.pages.main.home.EOAHomeModule
import top.kagg886.eoa.pages.main.home.HomeScreen
import top.kagg886.eoa.pages.main.home.exam.list.ExamListScreen
import top.kagg886.eoa.pages.main.home.exam.list.ExamListState
import top.kagg886.eoa.pages.main.home.exam.list.examListViewModelOrNull
import top.kagg886.eoa.util.createMenuButtonAnim
import top.kagg886.eoa.util.isNavigationBar
import top.kagg886.eoa.util.longshot.miuiLongShotSupport
import top.kagg886.eoa.util.shared.LocalAnimatedContentScope
import top.kagg886.eoa.util.shared.OverlayClip
import top.kagg886.eoa.util.shared.applyIf
import top.kagg886.eoa.util.shared.rememberSharedContentState
import top.kagg886.eoa.util.shared.shareBoundsComposed
import top.kagg886.eoa.util.shared.shareElementComposed
import top.kagg886.sylu_eoa.api.v2.bean.ExamStatus
import top.kagg886.util.toFixed

@Serializable
data object ExamListContentRoute

@OptIn(ExperimentalAnimationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
fun ExamListContentScreen() = RevealContainer(3, AppInitializeMMKV::tutorialExamList) {
    ExamListScreen {
        val model = examListViewModelOrNull()
        val state = model?.collectAsState()
        val fabArrow = when (LocalNavigationSuiteType.current) {
            NavigationSuiteType.ShortNavigationBarCompact,
            NavigationSuiteType.ShortNavigationBarMedium,
            NavigationSuiteType.NavigationBar -> ContainerArrow.Top

            else -> ContainerArrow.Bottom
        }

        val homeFabModifier = Modifier.revealableAutoMeasured(2, fabArrow) {
            Text("点这里查看本地统计的总绩点。")
        }

        HomeScreen(
            route = EOAHomeModule.EXAM,
            suite = {
                title {
                    Text("考试列表")
                }
                menu {
                    var expanded by remember { mutableStateOf(false) }
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.revealableAutoMeasured(0, ContainerArrow.Bottom) {
                            Text("点这里可以打开筛选抽屉，也可以导出当前考试数据。")
                        }
                    ) {
                        AnimatedContent(
                            targetState = expanded,
                            transitionSpec = createMenuButtonAnim { expanded }
                        ) {
                            when (it) {
                                true -> Icon(
                                    Icons.Default.Close,
                                    contentDescription = "菜单"
                                )

                                false -> Icon(
                                    Icons.Default.Menu,
                                    contentDescription = "关闭"
                                )
                            }
                        }
                    }

                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        DropdownMenuItem(
                            onClick = {
                                model?.navigateToFilter()
                                expanded = false
                            },
                            text = {
                                Text("开启筛选")
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = "open",
                                )
                            },
                            enabled = state?.value is ExamListState.Success
                        )

                        DropdownMenuItem(
                            onClick = {
                                model?.navigateToExport()
                                expanded = false
                            },
                            text = {
                                Text("导出")
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.FileDownload,
                                    contentDescription = "export"
                                )
                            },
                            enabled = state?.value is ExamListState.Success
                        )
                    }
                }
                fab(modifier = homeFabModifier) {
                    text {
                        Text("绩点统计")
                    }
                    icon {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null
                        )
                    }
                    onClick { model?.navigateToStatistic() }
                }
            },
        ) {
            ExamListScreenContent(
                state?.value ?: ExamListState.Loading,
                modifier = Modifier.revealableAutoMeasured(1, ContainerArrow.Top) {
                    Text("这里是考试列表。点击考试可以查看更多信息。例如历史挂科，得分组成等。")
                },
                onExamItemClicked = {
                    model?.navigateToDetail(it)
                },
            )
        }
    }
}


@Composable
fun ExamListScreenContent(
    state: ExamListState,
    modifier: Modifier = Modifier,
    onExamItemClicked: (ExamEntity) -> Unit = {},
) {
    when (state) {
        is ExamListState.Failed -> {
            ErrorPage(
                title = { Text("考试列表加载失败") },
                message = { Text(state.msg) },
                modifier = modifier.fillMaxSize()
            )
        }

        is ExamListState.Loading -> {
            ExamListContent(
                null,
                modifier,
                onExamItemClicked
            )
        }

        is ExamListState.Success -> {
            ExamListContent(
                state,
                modifier,
                onExamItemClicked,
            )
        }
    }
}

@Composable
fun ExamListContent(
    state: ExamListState.Success?,
    modifier: Modifier = Modifier,
    onExamItemClicked: (ExamEntity) -> Unit,
) {
    val notifications = state?.notifications.orEmpty()
    if (state != null && state.entity.isEmpty() && notifications.isEmpty()) {
        ExamEmptySection(modifier = modifier.fillMaxSize())
        return
    }
    val layoutType = LocalNavigationSuiteType.current

    val lazyListState = remember(state) {
        state?.lazyListState ?: LazyListState()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val expandedWithNotifications = !layoutType.isNavigationBar && maxWidth >= 720.dp && notifications.isNotEmpty()
        if (expandedWithNotifications) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                BoxWithConstraints(Modifier.weight(1.65f).fillMaxHeight()) {
                    val twoColumns = maxWidth >= 680.dp
                    if (state?.entity?.isEmpty() == true) {
                        ExamEmptySection(
                            modifier = Modifier.fillMaxSize().padding(16.dp)
                        )
                    } else {
                        ExamEntityList(
                            entities = state?.entity ?: List(6) { null },
                            twoColumns = twoColumns,
                            lazyListState = lazyListState,
                            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 16.dp),
                            onExamItemClicked = onExamItemClicked,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(start = 8.dp, top = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    items(notifications, key = { it.id }) { notification ->
                        ExamNotificationItem(
                            notification = notification,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
            return@BoxWithConstraints
        }

        LazyColumn(
            state = lazyListState,
            modifier = Modifier.fillMaxSize().miuiLongShotSupport(lazyListState),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            if (notifications.isNotEmpty()) {
                item(key = "exam-notifications-section") {
                    ExamNotificationSection(
                        notifications = notifications,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (state?.entity?.isEmpty() == true) {
                item(key = "exam-empty-section") {
                    ExamEmptySection(
                        modifier = Modifier.fillMaxWidth().fillParentMaxHeight(0.72f)
                    )
                }
                return@LazyColumn
            }

            val entities = state?.entity ?: List(6) { null }
            if (layoutType.isNavigationBar) {
                items(entities) { exam ->
                    ExamItem(
                        exam = exam,
                        modifier = Modifier.fillMaxWidth(),
                        onExamItemClicked = onExamItemClicked
                    )
                }
                return@LazyColumn
            }

            items(entities.chunked(2)) { exam ->
                ExamTwoColumnRow(
                    exams = exam,
                    onExamItemClicked = onExamItemClicked
                )
            }
        }
    }
}

@Composable
private fun ExamEntityList(
    entities: List<ExamEntity?>,
    twoColumns: Boolean,
    lazyListState: LazyListState,
    contentPadding: PaddingValues,
    onExamItemClicked: (ExamEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        state = lazyListState,
        modifier = modifier.miuiLongShotSupport(lazyListState),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = contentPadding
    ) {
        if (!twoColumns) {
            items(entities) { exam ->
                ExamItem(
                    exam = exam,
                    modifier = Modifier.fillMaxWidth(),
                    onExamItemClicked = onExamItemClicked
                )
            }
            return@LazyColumn
        }

        items(entities.chunked(2)) { exam ->
            ExamTwoColumnRow(
                exams = exam,
                onExamItemClicked = onExamItemClicked
            )
        }
    }
}

@Composable
private fun ExamTwoColumnRow(
    exams: List<ExamEntity?>,
    onExamItemClicked: (ExamEntity) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ExamItem(
            exam = exams[0],
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onExamItemClicked = onExamItemClicked
        )

        if (exams.size == 1) {
            Spacer(Modifier.width(12.dp))
            Spacer(Modifier.weight(1f))
            return@Row
        }
        Spacer(Modifier.width(12.dp))

        ExamItem(
            exam = exams[1],
            modifier = Modifier.weight(1f).fillMaxHeight(),
            onExamItemClicked = onExamItemClicked
        )
    }
}

@Composable
private fun ExamEmptySection(
    modifier: Modifier = Modifier,
) {
    ErrorPage(
        icon = {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = "Info",
                modifier = Modifier.size(80.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("没有考试") },
        message = { Text("点击菜单按钮以弹出筛选框") },
        modifier = modifier,
    )
}

@Composable
private fun ExamNotificationSection(
    notifications: List<ExamNotificationItemBean>,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = modifier
    ) {
        items(notifications, key = { it.id }) { notification ->
            ExamNotificationItem(
                notification = notification,
                modifier = Modifier.width(240.dp)
            )
        }
    }
}

@Composable
private fun ExamNotificationItem(
    notification: ExamNotificationItemBean,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(36.dp),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Event,
                        contentDescription = "考试提醒",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = notification.courseName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = notification.room,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = "考试时间",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = notification.examTimeText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun ExamItem(
    exam: ExamEntity?,
    modifier: Modifier = Modifier,
    onExamItemClicked: (ExamEntity) -> Unit,
) {
    val showPlaceHolder by remember(exam) {
        derivedStateOf {
            exam == null
        }
    }

    val cardShape = RoundedCornerShape(16.dp)

    OutlinedCard(
        modifier = modifier
            .applyIf(exam != null) {
                shareBoundsComposed(
                    sharedContentState = rememberSharedContentState(
                        key = "exam-card-to-detail-${exam?.id}"
                    ),
                    animatedVisibilityScope = LocalAnimatedContentScope.current,
                    resizeMode = RemeasureToBounds,
                    clipInOverlayDuringTransition = OverlayClip(cardShape)
                )
            }
            .clip(cardShape)
            .clickable(enabled = !showPlaceHolder) {
                exam?.let { onExamItemClicked(it) }
            },
        shape = cardShape,
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = androidx.compose.ui.graphics.SolidColor(
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ExamStatusScoreBlock(
                exam = exam,
                showPlaceHolder = showPlaceHolder
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 第一行：课程名称 + 学位课标识
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = exam?.name ?: "课程名称占位符",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .placeholder(
                                visible = showPlaceHolder,
                                highlight = PlaceholderHighlight.shimmer()
                            )
                            .applyIf(exam != null) {
                                shareElementComposed(
                                    sharedContentState = rememberSharedContentState(
                                        key = "exam-name-to-detail-${exam?.id}"
                                    ),
                                    animatedVisibilityScope = LocalAnimatedContentScope.current
                                )
                            },
                    )

                    if (showPlaceHolder || exam?.degree == true) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .placeholder(
                                    visible = showPlaceHolder,
                                    highlight = PlaceholderHighlight.shimmer()
                                )
                                .applyIf(exam?.degree == true) {
                                    shareElementComposed(
                                        sharedContentState = rememberSharedContentState(
                                            key = "exam-degree-to-detail-${exam?.id}"
                                        ),
                                        animatedVisibilityScope = LocalAnimatedContentScope.current
                                    )
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = "学位课程",
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "学位",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 第二行：教师信息
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.placeholder(
                        visible = showPlaceHolder,
                        highlight = PlaceholderHighlight.shimmer()
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "教师",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = exam?.teacherName?.ifBlank { "未知教师" } ?: "未知教师",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // 第三行：学分、绩点、学分绩点（含气泡解释图标）
                ExamCreditGpaRow(
                    exam = exam,
                    showPlaceHolder = showPlaceHolder
                )
            }
        }
    }
}

@Composable
private fun ExamStatusScoreBlock(
    exam: ExamEntity?,
    showPlaceHolder: Boolean,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val (containerColor, contentColor, statusLabel, statusIcon) = when (exam?.status) {
        ExamStatus.SUCCESS, null -> Quadruple(
            colorScheme.primaryContainer,
            colorScheme.onPrimaryContainer,
            "通过",
            Icons.Default.Check
        )
        ExamStatus.RE_SUCCESS -> Quadruple(
            colorScheme.tertiaryContainer,
            colorScheme.onTertiaryContainer,
            "重修",
            Icons.Default.Refresh
        )
        ExamStatus.FAILED -> Quadruple(
            colorScheme.errorContainer,
            colorScheme.onErrorContainer,
            "挂科",
            Icons.Default.Close
        )
    }

    val showNumericScore = exam != null &&
        exam.absoluteScore.isNotBlank() &&
        exam.absoluteScore == exam.relateScore

    Surface(
        modifier = modifier
            .size(68.dp)
            .placeholder(
                visible = showPlaceHolder,
                highlight = PlaceholderHighlight.shimmer()
            ),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        contentColor = contentColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (showNumericScore) {
                Text(
                    text = exam.absoluteScore,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.8f),
                    maxLines = 1
                )
            } else {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = statusLabel,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExamCreditGpaRow(
    exam: ExamEntity?,
    showPlaceHolder: Boolean,
    modifier: Modifier = Modifier
) {
    val creditText = exam?.credit?.toFixed(1) ?: "0.0"
    val gpaText = exam?.gradePoint?.toFixed(2) ?: "0.00"
    val crTimesGpText = exam?.let { (it.credit * it.gradePoint).toFixed(2) } ?: "0.00"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .placeholder(
                visible = showPlaceHolder,
                highlight = PlaceholderHighlight.shimmer()
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MetricPill(label = "学分", value = creditText)
        MetricPill(label = "绩点", value = gpaText)

        val tooltipState = rememberTooltipState(isPersistent = true)
        val scope = rememberCoroutineScope()

        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
                TooltipAnchorPosition.Above
            ),
            tooltip = {
                PlainTooltip(
                    shape = RoundedCornerShape(8.dp),
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface
                ) {
                    Text(
                        text = if (exam != null) {
                            "学分绩点 = 学分 × 绩点 (${exam.credit} × ${exam.gradePoint} = $crTimesGpText)"
                        } else {
                            "学分绩点 = 学分 × 绩点"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            state = tooltipState
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !showPlaceHolder) {
                        scope.launch {
                            tooltipState.show()
                        }
                    }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "学分绩点说明",
                        modifier = Modifier
                            .size(13.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = "学分绩点 $crTimesGpText",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    ) {
        Text(
            text = "$label $value",
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)


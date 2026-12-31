package top.kagg886.eoa.pages.main.home.summary.content.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eygraber.compose.placeholder.PlaceholderHighlight
import com.eygraber.compose.placeholder.material3.placeholder
import com.eygraber.compose.placeholder.material3.shimmer
import top.kagg886.backend.database.dao.ExamEntity
import top.kagg886.eoa.pages.main.home.course.detail.CourseDetailRoute
import top.kagg886.eoa.pages.main.home.course.detail.sharedBoundsKey
import top.kagg886.eoa.pages.main.home.summary.TodayClass
import top.kagg886.eoa.pages.main.home.summary.content.SummaryState
import top.kagg886.eoa.pages.main.home.summary.content.UpcomingExamItem
import top.kagg886.eoa.pages.main.home.summary.formatCourseFocusTitle
import top.kagg886.eoa.pages.main.home.summary.formatTimeHm
import top.kagg886.eoa.util.shared.LocalAnimatedContentScope
import top.kagg886.eoa.util.shared.OverlayClip
import top.kagg886.eoa.util.shared.applyIf
import top.kagg886.eoa.util.shared.rememberSharedContentState
import top.kagg886.eoa.util.shared.shareBoundsComposed

private val BentoCardShape = RoundedCornerShape(24.dp)
private val BentoRowSpacing = 10.dp
private val BentoExpandedRowSpacing = 12.dp
private val BentoCardHeight = 124.dp

data class BentoRowItem(
    val module: RankedSummaryModule,
    val span: Int,
)

fun SummaryModuleId.bentoSpan(): Int = if (isFullWidthBento) 2 else 1

fun packBentoRows(
    modules: List<RankedSummaryModule>,
    columns: Int,
): List<List<BentoRowItem>> {
    require(columns >= 2) { "columns must be at least 2" }
    val rows = mutableListOf<MutableList<BentoRowItem>>()
    val remaining = mutableListOf<Int>()

    for (module in modules) {
        val span = module.id.bentoSpan().coerceAtMost(columns)
        val targetRowIndex = remaining.indexOfFirst { it >= span }
        if (targetRowIndex >= 0) {
            rows[targetRowIndex].add(BentoRowItem(module, span))
            remaining[targetRowIndex] -= span
        } else {
            rows.add(mutableListOf(BentoRowItem(module, span)))
            remaining.add(columns - span)
        }
    }

    return rows
}

@Composable
fun SummaryBentoGrid(
    state: SummaryState.Success,
    isTablet: Boolean,
    onModuleClick: (RankedSummaryModule) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.bentoModules.isEmpty()) return

    val columns = if (isTablet) 4 else 2
    val gridSpacing = if (isTablet) BentoExpandedRowSpacing else BentoRowSpacing
    val rows = packBentoRows(state.bentoModules, columns = columns)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val totalWidthPx = constraints.maxWidth
        val spacingPx = with(density) { gridSpacing.roundToPx() }
        val spacingDp = with(density) { spacingPx.toDp() }
        val stride = totalWidthPx + spacingPx

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacingDp),
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(spacingDp),
                ) {
                    var currentCol = 0
                    rowItems.forEach { item ->
                        val effectiveSpan = if (!isTablet && rowItems.size == 1) columns else item.span
                        val startPx = (stride * currentCol) / columns
                        val endPx = (stride * (currentCol + effectiveSpan)) / columns - spacingPx
                        val cardWidth = with(density) { (endPx - startPx).coerceAtLeast(0).toDp() }
                        currentCol += effectiveSpan

                        BentoModuleCard(
                            module = item.module,
                            state = state,
                            onModuleClick = onModuleClick,
                            modifier = Modifier.width(cardWidth).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SummaryBentoGridPlaceholder(
    isTablet: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val columns = if (isTablet) 4 else 2
    val gridSpacing = if (isTablet) BentoExpandedRowSpacing else BentoRowSpacing
    val placeholderRows = if (isTablet) {
        listOf(listOf(1, 1, 2))
    } else {
        listOf(listOf(1, 1), listOf(2))
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val totalWidthPx = constraints.maxWidth
        val spacingPx = with(density) { gridSpacing.roundToPx() }
        val spacingDp = with(density) { spacingPx.toDp() }
        val stride = totalWidthPx + spacingPx

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacingDp),
        ) {
            placeholderRows.forEach { rowSpans ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(BentoCardHeight),
                    horizontalArrangement = Arrangement.spacedBy(spacingDp),
                ) {
                    var currentCol = 0
                    rowSpans.forEach { span ->
                        val startPx = (stride * currentCol) / columns
                        val endPx = (stride * (currentCol + span)) / columns - spacingPx
                        val cardWidth = with(density) { (endPx - startPx).coerceAtLeast(0).toDp() }
                        currentCol += span

                        Surface(
                            modifier = Modifier
                                .width(cardWidth)
                                .fillMaxHeight()
                                .placeholder(
                                    visible = true,
                                    shape = BentoCardShape,
                                    highlight = PlaceholderHighlight.shimmer(),
                                ),
                            shape = BentoCardShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoCardSurface(
    interactive: Boolean,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (interactive) {
        Surface(
            onClick = onClick,
            modifier = modifier,
            shape = BentoCardShape,
            color = containerColor,
            contentColor = contentColor,
            content = content,
        )
    } else {
        Surface(
            modifier = modifier,
            shape = BentoCardShape,
            color = containerColor,
            contentColor = contentColor,
            content = content,
        )
    }
}

@Composable
private fun BentoModuleCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onModuleClick: (RankedSummaryModule) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (module.isUnavailable) {
        CompactBentoMetricCard(
            icon = module.id.resolveIcon(),
            title = module.category,
            metricText = module.metricText,
            subtitle = module.headline,
            interactive = false,
            onClick = {},
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    when (module.id) {
        SummaryModuleId.IN_PROGRESS_COURSE -> InProgressBentoCard(
            module = module,
            state = state,
            onClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.TODAY_REMAINING -> TodayRemainingBentoCard(
            module = module,
            state = state,
            onClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.TOMORROW_COURSES -> TomorrowCoursesBentoCard(
            module = module,
            state = state,
            onClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.EXPERIMENT_CLASSES -> ExperimentClassesBentoCard(
            module = module,
            state = state,
            onClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.TERM_PROGRESS -> TermProgressBentoCard(
            module = module,
            state = state,
            modifier = modifier,
        )

        SummaryModuleId.WEEKLY_LOAD -> WeeklyLoadBentoCard(
            module = module,
            onClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.UNREAD_NOTICES -> UnreadNoticesBentoCard(
            module = module,
            state = state,
            onClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.UPCOMING_EXAMS -> UpcomingExamsBentoCard(
            module = module,
            exams = state.upcomingExams,
            onCardClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.COMPLETED_EXAMS -> CompletedExamsBentoCard(
            module = module,
            exams = state.recentExams,
            onCardClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.SEMESTER_COURSES -> SemesterCoursesBentoCard(
            module = module,
            state = state,
            onCardClick = { onModuleClick(module) },
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun InProgressBentoCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val highlight = state.inProgressCourse
    val sharedBoundsKey = (highlight?.course as? TodayClass.Single)?.let { single ->
        CourseDetailRoute(
            recordId = single.recordId,
            source = "summary",
            startTime = single.date.first,
            endTime = single.date.second,
        ).sharedBoundsKey
    }
    val badges = highlight?.badges ?: module.badges
    val location = (highlight?.course as? TodayClass.Single)?.location?.takeIf { it.isNotBlank() }
    val remainingText = if (highlight == null) module.metricText else buildString {
        append("距下课 ")
        append(highlight.remainingMinutesToEnd)
        append(" 分钟")
        if (location != null) {
            append(" · ")
            append(location)
        }
    }

    BentoCardSurface(
        interactive = module.isInteractive,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .heightIn(min = BentoCardHeight)
            .applyIf(sharedBoundsKey) { key ->
                shareBoundsComposed(
                    sharedContentState = rememberSharedContentState(key = key),
                    animatedVisibilityScope = LocalAnimatedContentScope.current,
                    resizeMode = RemeasureToBounds,
                    clipInOverlayDuringTransition = OverlayClip(BentoCardShape),
                )
            },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BentoCardHeader(
                icon = module.id.resolveIcon(),
                title = module.category,
                showChevron = module.isInteractive,
                iconTint = LocalContentColor.current,
                labelColor = LocalContentColor.current.copy(alpha = 0.82f),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = module.headline,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    badges.forEach { badge ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = LocalContentColor.current.copy(alpha = 0.14f),
                            contentColor = LocalContentColor.current,
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = remainingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TodayRemainingBentoCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitle = state.todayRemainingPlan.firstOrNull()?.let { next ->
        val time = formatTimeHm(next.date.first.time)
        when (next) {
            is TodayClass.Single -> "$time ${next.name}" +
                if (next.location.isNotBlank()) " · ${next.location}" else ""

            is TodayClass.Conflict -> "$time · ${formatCourseFocusTitle(next)}"
        }
    } ?: module.headline

    CompactBentoMetricCard(
        icon = module.id.resolveIcon(),
        title = module.category,
        metricText = module.metricText,
        subtitle = subtitle,
        interactive = module.isInteractive,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        iconTint = if (module.isInteractive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier,
    )
}

@Composable
private fun TomorrowCoursesBentoCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitle = state.tomorrowPlan.firstOrNull()?.let { first ->
        val time = formatTimeHm(first.date.first.time)
        when (first) {
            is TodayClass.Single -> "$time ${first.name}" +
                if (first.location.isNotBlank()) " · ${first.location}" else ""

            is TodayClass.Conflict -> "$time · ${formatCourseFocusTitle(first)}"
        }
    } ?: module.headline

    CompactBentoMetricCard(
        icon = module.id.resolveIcon(),
        title = module.category,
        metricText = module.metricText,
        subtitle = subtitle,
        interactive = module.isInteractive,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        iconTint = if (module.isInteractive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = modifier,
    )
}

@Composable
private fun ExperimentClassesBentoCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitle = state.extendClass.firstOrNull()?.name?.ifBlank { module.headline } ?: module.headline

    CompactBentoMetricCard(
        icon = module.id.resolveIcon(),
        title = module.category,
        metricText = module.metricText,
        subtitle = subtitle,
        interactive = module.isInteractive,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
        labelColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
        subtitleColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.84f),
        modifier = modifier,
    )
}

@Composable
private fun TermProgressBentoCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    modifier: Modifier = Modifier,
) {
    val daysToNextHoliday = state.termMeta.daysToNextHoliday

    BentoCardSurface(
        interactive = false,
        onClick = {},
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.heightIn(min = BentoCardHeight),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BentoCardHeader(
                icon = module.id.resolveIcon(),
                title = module.category,
                showChevron = false,
                iconTint = MaterialTheme.colorScheme.primary,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    progress = { state.termMeta.progress.coerceIn(0f, 1f) },
                    modifier = Modifier.size(38.dp),
                    strokeWidth = 4.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = module.metricText,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = module.headline,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (daysToNextHoliday != null && daysToNextHoliday > 0) {
                Text(
                    text = "距下个假日 $daysToNextHoliday 天",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun WeeklyLoadBentoCard(
    module: RankedSummaryModule,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompactBentoMetricCard(
        icon = module.id.resolveIcon(),
        title = module.category,
        metricText = module.metricText,
        subtitle = module.headline,
        interactive = module.isInteractive,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        iconTint = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

@Composable
private fun UnreadNoticesBentoCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasUnread = state.unreadNoticeCount > 0
    val containerColor = if (hasUnread) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (hasUnread) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryTextColor = if (hasUnread) {
        contentColor.copy(alpha = 0.84f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    CompactBentoMetricCard(
        icon = module.id.resolveIcon(),
        title = module.category,
        metricText = module.metricText,
        subtitle = state.latestUnreadNoticeTitle.ifBlank { module.headline },
        interactive = module.isInteractive,
        onClick = onClick,
        containerColor = containerColor,
        contentColor = contentColor,
        iconTint = if (hasUnread) contentColor else MaterialTheme.colorScheme.primary,
        labelColor = secondaryTextColor,
        subtitleColor = secondaryTextColor,
        modifier = modifier,
    )
}

@Composable
private fun UpcomingExamsBentoCard(
    module: RankedSummaryModule,
    exams: List<UpcomingExamItem>,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val nearest = exams.firstOrNull()
    val isUrgent = nearest?.isUrgent == true
    val containerColor = if (isUrgent) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val contentColor = if (isUrgent) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryTextColor = if (isUrgent) {
        contentColor.copy(alpha = 0.84f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val subtitle = nearest?.let { exam ->
        buildString {
            append(exam.displayTitle)
            append(" · ")
            append(exam.countdownText)
            if (exam.room.isNotBlank() && exam.room != "待定") {
                append(" · ")
                append(exam.room)
            }
        }
    } ?: "未来 30 天暂无考试"

    CompactBentoMetricCard(
        icon = module.id.resolveIcon(),
        title = module.category,
        metricText = "${exams.size} 场",
        subtitle = subtitle,
        interactive = module.isInteractive,
        onClick = onCardClick,
        containerColor = containerColor,
        contentColor = contentColor,
        iconTint = if (isUrgent) contentColor else MaterialTheme.colorScheme.primary,
        labelColor = secondaryTextColor,
        subtitleColor = secondaryTextColor,
        modifier = modifier,
    )
}

@Composable
private fun CompletedExamsBentoCard(
    module: RankedSummaryModule,
    exams: List<ExamEntity>,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = exams.firstOrNull()
    val subtitle = latest?.let { exam ->
        "${exam.name} · ${formatExamScore(exam)}"
    } ?: "本学期暂无成绩"

    CompactBentoMetricCard(
        icon = module.id.resolveIcon(),
        title = module.category,
        metricText = "${exams.size} 科",
        subtitle = subtitle,
        interactive = module.isInteractive,
        onClick = onCardClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        iconTint = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

@Composable
private fun SemesterCoursesBentoCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = state.semesterCoursesSummary
    val subtitle = if (summary.totalCount <= 0) {
        "暂无课程"
    } else {
        buildString {
            append("共 ${formatSemesterCredits(summary.totalCredits)} 学分")
            if (summary.degreeCourseCount > 0) {
                append(" · 学位课 ${summary.degreeCourseCount} 门")
            }
        }
    }

    CompactBentoMetricCard(
        icon = module.id.resolveIcon(),
        title = module.category,
        metricText = "${summary.totalCount} 门",
        subtitle = subtitle,
        interactive = module.isInteractive,
        onClick = onCardClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        iconTint = MaterialTheme.colorScheme.primary,
        modifier = modifier,
    )
}

@Composable
private fun CompactBentoMetricCard(
    icon: ImageVector,
    title: String,
    metricText: String,
    subtitle: String,
    interactive: Boolean,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    iconTint: Color,
    labelColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier: Modifier = Modifier,
) {
    BentoCardSurface(
        interactive = interactive,
        onClick = onClick,
        containerColor = containerColor,
        contentColor = contentColor,
        modifier = modifier.heightIn(min = BentoCardHeight),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BentoCardHeader(
                icon = icon,
                title = title,
                showChevron = interactive,
                iconTint = iconTint,
                labelColor = labelColor,
            )
            Text(
                text = metricText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun BentoCardHeader(
    icon: ImageVector,
    title: String,
    showChevron: Boolean,
    iconTint: Color,
    labelColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = labelColor,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun formatExamScore(exam: ExamEntity): String = when {
    exam.absoluteScore.isNotBlank() &&
        exam.relateScore.isNotBlank() &&
        exam.absoluteScore != exam.relateScore -> "${exam.absoluteScore} · ${exam.relateScore}"

    exam.absoluteScore.isNotBlank() -> exam.absoluteScore
    exam.relateScore.isNotBlank() -> exam.relateScore
    else -> "--"
}

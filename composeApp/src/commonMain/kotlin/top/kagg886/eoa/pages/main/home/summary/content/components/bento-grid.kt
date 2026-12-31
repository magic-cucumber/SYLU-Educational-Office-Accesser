package top.kagg886.eoa.pages.main.home.summary.content.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import top.kagg886.sylu_eoa.api.v2.bean.ExamStatus

private val BentoCardShape = RoundedCornerShape(24.dp)
private val BentoInnerRowShape = RoundedCornerShape(14.dp)
private val BentoRowSpacing = 10.dp
private val HalfBentoMinHeight = 124.dp

@Composable
fun SummaryBentoGrid(
    state: SummaryState.Success,
    isExpanded: Boolean,
    onModuleClick: (RankedSummaryModule) -> Unit,
    onExamDetailClick: (Long) -> Unit,
    onExamCourseClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.bentoModules.isEmpty()) return

    val (fullWidthModules, halfWidthModules) = state.bentoModules.partition { it.id.isFullWidthBento }
    val gridSpacing = if (isExpanded) 12.dp else BentoRowSpacing

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(gridSpacing),
    ) {
        halfWidthModules.chunked(2).forEach { pair ->
            if (pair.size == 2) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                ) {
                    pair.forEach { module ->
                        HalfWidthBentoModuleCard(
                            module = module,
                            state = state,
                            onModuleClick = onModuleClick,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            } else {
                HalfWidthBentoModuleCard(
                    module = pair.first(),
                    state = state,
                    onModuleClick = onModuleClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        val fullRows = if (isExpanded) {
            fullWidthModules.chunked(2)
        } else {
            fullWidthModules.map { listOf(it) }
        }

        fullRows.forEach { rowModules ->
            if (rowModules.size == 2) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(gridSpacing),
                ) {
                    rowModules.forEach { module ->
                        FullWidthBentoModuleCard(
                            module = module,
                            state = state,
                            onModuleClick = onModuleClick,
                            onExamDetailClick = onExamDetailClick,
                            onExamCourseClick = onExamCourseClick,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            } else {
                FullWidthBentoModuleCard(
                    module = rowModules.first(),
                    state = state,
                    onModuleClick = onModuleClick,
                    onExamDetailClick = onExamDetailClick,
                    onExamCourseClick = onExamCourseClick,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun SummaryBentoGridPlaceholder(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(BentoRowSpacing),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(HalfBentoMinHeight),
            horizontalArrangement = Arrangement.spacedBy(BentoRowSpacing),
        ) {
            repeat(2) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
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
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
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
private fun HalfWidthBentoModuleCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onModuleClick: (RankedSummaryModule) -> Unit,
    modifier: Modifier = Modifier,
) {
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
            state = state,
            onClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.UNREAD_NOTICES -> UnreadNoticesBentoCard(
            module = module,
            state = state,
            onClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.UPCOMING_EXAMS,
        SummaryModuleId.COMPLETED_EXAMS,
        SummaryModuleId.SEMESTER_COURSES -> Unit
    }
}

@Composable
private fun FullWidthBentoModuleCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onModuleClick: (RankedSummaryModule) -> Unit,
    onExamDetailClick: (Long) -> Unit,
    onExamCourseClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (module.id) {
        SummaryModuleId.UPCOMING_EXAMS -> UpcomingExamsBentoCard(
            module = module,
            exams = state.upcomingExams,
            onCardClick = { onModuleClick(module) },
            onExamCourseClick = onExamCourseClick,
            modifier = modifier,
        )

        SummaryModuleId.COMPLETED_EXAMS -> CompletedExamsBentoCard(
            module = module,
            exams = state.recentExams,
            onCardClick = { onModuleClick(module) },
            onExamDetailClick = onExamDetailClick,
            modifier = modifier,
        )

        SummaryModuleId.SEMESTER_COURSES -> SemesterCoursesBentoCard(
            module = module,
            state = state,
            onCardClick = { onModuleClick(module) },
            modifier = modifier,
        )

        SummaryModuleId.IN_PROGRESS_COURSE,
        SummaryModuleId.TODAY_REMAINING,
        SummaryModuleId.TOMORROW_COURSES,
        SummaryModuleId.EXPERIMENT_CLASSES,
        SummaryModuleId.TERM_PROGRESS,
        SummaryModuleId.WEEKLY_LOAD,
        SummaryModuleId.UNREAD_NOTICES -> Unit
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
    val remainingText = buildString {
        append("距下课 ")
        append(highlight?.remainingMinutesToEnd ?: 1)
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
            .heightIn(min = HalfBentoMinHeight)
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
            BentoHalfHeader(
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

    CompactHalfMetricBentoCard(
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

    CompactHalfMetricBentoCard(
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

    CompactHalfMetricBentoCard(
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
        modifier = modifier.heightIn(min = HalfBentoMinHeight),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BentoHalfHeader(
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
    state: SummaryState.Success,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val completed = (state.weeklyTotalCount - state.weeklyRemainingCount).coerceAtLeast(0)
    val progress = if (state.weeklyTotalCount > 0) {
        (completed.toFloat() / state.weeklyTotalCount.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    BentoCardSurface(
        interactive = module.isInteractive,
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.heightIn(min = HalfBentoMinHeight),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BentoHalfHeader(
                icon = module.id.resolveIcon(),
                title = module.category,
                showChevron = module.isInteractive,
                iconTint = MaterialTheme.colorScheme.primary,
                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                text = module.metricText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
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
    }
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

    CompactHalfMetricBentoCard(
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
private fun CompactHalfMetricBentoCard(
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
        modifier = modifier.heightIn(min = HalfBentoMinHeight),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            BentoHalfHeader(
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
private fun UpcomingExamsBentoCard(
    module: RankedSummaryModule,
    exams: List<UpcomingExamItem>,
    onCardClick: () -> Unit,
    onExamCourseClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val preview = exams.take(2)
    BentoCardSurface(
        interactive = module.isInteractive,
        onClick = onCardClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BentoSummaryHeader(
                icon = module.id.resolveIcon(),
                title = module.category,
                trailingText = "${exams.size} 场",
                showChevron = module.isInteractive,
            )
            if (preview.isEmpty()) {
                Text(
                    text = "未来 30 天暂无考试",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    preview.forEach { exam ->
                        val countdownColor = when {
                            exam.isUrgent -> MaterialTheme.colorScheme.error
                            exam.isWithinWeek -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            onClick = { onExamCourseClick(exam.courseId) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = BentoInnerRowShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = exam.displayTitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = exam.room,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = exam.countdownText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (exam.isUrgent || exam.isWithinWeek) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                    color = countdownColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedExamsBentoCard(
    module: RankedSummaryModule,
    exams: List<ExamEntity>,
    onCardClick: () -> Unit,
    onExamDetailClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val preview = exams.take(3)
    BentoCardSurface(
        interactive = module.isInteractive,
        onClick = onCardClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BentoSummaryHeader(
                icon = module.id.resolveIcon(),
                title = module.category,
                trailingText = "${exams.size} 科",
                showChevron = module.isInteractive,
            )
            if (preview.isEmpty()) {
                Text(
                    text = "暂无成绩",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    preview.forEach { exam ->
                        val scoreText = formatExamScore(exam)
                        val scoreColor = when (exam.status) {
                            ExamStatus.FAILED -> MaterialTheme.colorScheme.error
                            ExamStatus.RE_SUCCESS -> MaterialTheme.colorScheme.tertiary
                            ExamStatus.SUCCESS -> MaterialTheme.colorScheme.primary
                        }
                        val examId = exam.id
                        if (examId != null) {
                            Surface(
                                onClick = { onExamDetailClick(examId) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = BentoInnerRowShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ) {
                                CompletedExamRowContent(
                                    name = exam.name,
                                    scoreText = scoreText,
                                    scoreColor = scoreColor,
                                )
                            }
                        } else {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = BentoInnerRowShape,
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                            ) {
                                CompletedExamRowContent(
                                    name = exam.name,
                                    scoreText = scoreText,
                                    scoreColor = scoreColor,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompletedExamRowContent(
    name: String,
    scoreText: String,
    scoreColor: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = scoreText,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = scoreColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun SemesterCoursesBentoCard(
    module: RankedSummaryModule,
    state: SummaryState.Success,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = state.semesterCoursesSummary
    val preview = summary.previewCourses.take(2)
    BentoCardSurface(
        interactive = module.isInteractive,
        onClick = onCardClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BentoSummaryHeader(
                icon = module.id.resolveIcon(),
                title = module.category,
                trailingText = "共 ${summary.totalCount} 门 · ${formatSemesterCredits(summary.totalCredits)} 学分",
                showChevron = module.isInteractive,
            )
            if (preview.isEmpty()) {
                Text(
                    text = "暂无课程",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    preview.forEach { course ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = BentoInnerRowShape,
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = course.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (course.isDegreeRequired) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    ) {
                                        Text(
                                            text = "学位",
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "${formatSemesterCredits(course.credits.toDouble())} 学分",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoHalfHeader(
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

@Composable
private fun BentoSummaryHeader(
    icon: ImageVector,
    title: String,
    trailingText: String,
    showChevron: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = trailingText,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

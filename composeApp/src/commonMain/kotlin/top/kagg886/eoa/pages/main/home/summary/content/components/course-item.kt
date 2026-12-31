package top.kagg886.eoa.pages.main.home.summary.content.components

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.More
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.Badge
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format
import top.kagg886.backend.database.dao.CourseExtendEntity
import top.kagg886.eoa.pages.main.home.course.detail.CourseDetailRoute
import top.kagg886.eoa.pages.main.home.course.detail.sharedBoundsKey
import top.kagg886.eoa.pages.main.home.summary.TodayClass
import top.kagg886.eoa.util.shared.LocalAnimatedContentScope
import top.kagg886.eoa.util.shared.OverlayClip
import top.kagg886.eoa.util.shared.applyIf
import top.kagg886.eoa.util.shared.rememberSharedContentState
import top.kagg886.eoa.util.shared.shareBoundsComposed
import top.kagg886.eoa.util.shared.shareElementComposed

private val CourseTimeFormat = LocalTime.Format {
    hour()
    chars(":")
    minute()
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun CourseItem(
    course: TodayClass,
    enableSharedTransition: Boolean = false,
    modifier: Modifier = Modifier,
    onCourseItemClicked: (TodayClass) -> Unit = {},
) {
    val startTime = course.date.first.time.format(CourseTimeFormat)
    val endTime = course.date.second.time.format(CourseTimeFormat)

    val courseName = when (course) {
        is TodayClass.Conflict -> "冲突课程 (${course.data.size}门)"
        is TodayClass.Single -> course.name
    }

    val cardShape = RoundedCornerShape(16.dp)
    val sharedBoundsKey = if (enableSharedTransition) {
        (course as? TodayClass.Single)?.let {
            CourseDetailRoute(
                recordId = it.recordId,
                source = "summary",
                startTime = it.date.first,
                endTime = it.date.second,
            ).sharedBoundsKey
        }
    } else {
        null
    }

    val sharedNameKey = if (enableSharedTransition && course is TodayClass.Single) {
        "summary-course-name-to-detail-${course.recordId}"
    } else {
        null
    }

    val cardModifier = modifier
        .fillMaxWidth()
        .applyIf(sharedBoundsKey) { key ->
            shareBoundsComposed(
                sharedContentState = rememberSharedContentState(key = key),
                animatedVisibilityScope = LocalAnimatedContentScope.current,
                resizeMode = RemeasureToBounds,
                clipInOverlayDuringTransition = OverlayClip(cardShape),
            )
        }
        .clip(cardShape)

    ElevatedCard(
        onClick = { onCourseItemClicked(course) },
        modifier = cardModifier,
        shape = cardShape,
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CourseTimeBlock(
                startTime = startTime,
                endTime = endTime,
                containerColor = if (course is TodayClass.Conflict) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (course is TodayClass.Conflict) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onPrimaryContainer
                },
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = courseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.applyIf(sharedNameKey) { key ->
                        shareElementComposed(
                            sharedContentState = rememberSharedContentState(key = key),
                            animatedVisibilityScope = LocalAnimatedContentScope.current,
                        )
                    },
                )

                when (course) {
                    is TodayClass.Single -> {
                        if (course.location.isNotBlank()) {
                            InfoLine(
                                icon = Icons.Default.Place,
                                text = course.location,
                                contentDescription = "上课地点",
                            )
                        }
                        if (course.teacher.isNotBlank()) {
                            InfoLine(
                                icon = Icons.Default.Person,
                                text = course.teacher,
                                contentDescription = "授课教师",
                            )
                        }
                    }

                    is TodayClass.Conflict -> {
                        when {
                            course.data.size == 2 -> {
                                course.data.forEach { conflictCourse ->
                                    InfoLine(
                                        icon = Icons.Default.CalendarToday,
                                        text = conflictCourse.name,
                                        contentDescription = "课程名称",
                                    )
                                }
                            }

                            course.data.size >= 3 -> {
                                InfoLine(
                                    icon = Icons.Default.CalendarToday,
                                    text = course.data.first().name,
                                    contentDescription = "课程名称",
                                )
                                InfoLine(
                                    icon = Icons.AutoMirrored.Filled.More,
                                    text = "+ 其余 ${course.data.size - 1} 门课程",
                                    contentDescription = "更多",
                                    iconTint = MaterialTheme.colorScheme.error,
                                    textColor = MaterialTheme.colorScheme.error,
                                )
                            }

                            course.data.size == 1 -> {
                                InfoLine(
                                    icon = Icons.Default.CalendarToday,
                                    text = course.data.first().name,
                                    contentDescription = "课程名称",
                                )
                            }
                        }
                    }
                }

                val hasBadges = course.progress != null ||
                    (course as? TodayClass.Single)?.let { it.isDegreeProgram || it.isExamine } == true
                if (hasBadges) {
                    CourseBadges(course = course)
                }
            }
        }
    }
}

@Composable
fun CourseTimeBlock(
    startTime: String,
    endTime: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
) {
    Surface(
        modifier = modifier.width(72.dp).heightIn(min = 72.dp),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = startTime,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                color = contentColor.copy(alpha = 0.28f),
            )
            Text(
                text = endTime,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun InfoLine(
    icon: ImageVector,
    text: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun CourseBadges(
    course: TodayClass,
    modifier: Modifier = Modifier,
) {
    val isInProgress = course.progress != null
    val isDegreeProgram = (course as? TodayClass.Single)?.isDegreeProgram == true
    val isExamine = (course as? TodayClass.Single)?.isExamine == true

    if (!isInProgress && !isDegreeProgram && !isExamine) return

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isInProgress) {
            Badge(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Text(
                    text = "进行中",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }

        if (isDegreeProgram) {
            Badge(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ) {
                Text(
                    text = "学位",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }

        if (isExamine) {
            Badge(
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
            ) {
                Text(
                    text = "考试",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
        }
    }
}

@Composable
fun TodayEmptyCard(
    modifier: Modifier = Modifier,
    title: String = "今日无课",
) {
    Surface(
        modifier = modifier.heightIn(min = 148.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        ) {
            Icon(
                imageVector = Icons.Default.EventAvailable,
                contentDescription = title,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun ExperimentClassItem(
    item: CourseExtendEntity,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Science,
                        contentDescription = "实验课",
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = item.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.teacherName.isNotBlank()) {
                    Text(
                        text = item.teacherName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

package top.kagg886.eoa.pages.main.home.summary.exam

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import org.orbitmvi.orbit.compose.collectAsState
import top.kagg886.eoa.component.ErrorPage
import top.kagg886.eoa.pages.main.home.summary.components.AdaptiveOverlayPageScaffold
import top.kagg886.eoa.pages.main.home.summary.content.SummaryState
import top.kagg886.eoa.pages.main.home.summary.content.UpcomingExamItem
import top.kagg886.eoa.pages.main.home.summary.content.summaryViewModelOrNull

@Serializable
data object SummaryUpcomingExamRoute

@Composable
fun SummaryUpcomingExamScreen() {
    val model = summaryViewModelOrNull() ?: return
    val state by model.collectAsState()
    val successState = state as? SummaryState.Success

    AdaptiveOverlayPageScaffold(
        title = { Text("近期考试") },
        actions = {
            if (successState != null) {
                Surface(
                    modifier = Modifier.padding(end = 12.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = "${successState.upcomingExams.size} 场",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        },
    ) {
        when (val current = state) {
            SummaryState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }

            is SummaryState.Failed -> {
                ErrorPage(
                    title = { Text("数据同步失败") },
                    message = { Text(current.msg) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 24.dp),
                )
            }

            is SummaryState.Success -> {
                if (current.upcomingExams.isEmpty()) {
                    ErrorPage(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 24.dp),
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                modifier = Modifier.size(80.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        title = { Text("提示") },
                        message = { Text("近期暂无考试") },
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(
                            items = current.upcomingExams,
                            key = { it.id },
                        ) { exam ->
                            UpcomingExamCard(
                                exam = exam,
                                onClick = { model.redirectToExamCourse(exam.courseId) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpcomingExamCard(
    exam: UpcomingExamItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (exam.isUrgent) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val titleColor = if (exam.isUrgent) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val roomColor = if (exam.isUrgent) {
        MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val countdownColor = when {
        exam.isUrgent -> MaterialTheme.colorScheme.error
        exam.isWithinWeek -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = if (exam.isUrgent) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
        } else {
            null
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = exam.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (exam.room.isNotBlank()) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = exam.room,
                        style = MaterialTheme.typography.bodySmall,
                        color = roomColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Text(
                text = exam.countdownText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (exam.isUrgent || exam.isWithinWeek) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Normal
                },
                color = countdownColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

package top.kagg886.eoa.pages.main.home.summary.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable
import org.orbitmvi.orbit.compose.collectAsState
import top.kagg886.eoa.component.ErrorPage
import top.kagg886.eoa.pages.main.home.summary.components.AdaptiveOverlayPageScaffold
import top.kagg886.eoa.pages.main.home.summary.content.SummaryState
import top.kagg886.eoa.pages.main.home.summary.content.components.CourseItem
import top.kagg886.eoa.pages.main.home.summary.content.components.TodayEmptyCard
import top.kagg886.eoa.pages.main.home.summary.content.summaryViewModelOrNull

@Serializable
data object SummaryTodayRemainingRoute

@Composable
fun SummaryTodayRemainingScreen() {
    val model = summaryViewModelOrNull() ?: return
    val state by model.collectAsState()
    val successState = state as? SummaryState.Success

    AdaptiveOverlayPageScaffold(
        title = { Text("今日剩余") },
        actions = {
            if (successState != null) {
                Surface(
                    modifier = Modifier.padding(end = 12.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = "${successState.todayRemainingPlan.size} 节",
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
                if (current.todayRemainingPlan.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(16.dp),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        TodayEmptyCard(
                            modifier = Modifier.fillMaxWidth(),
                            title = when {
                                current.inProgressCourse != null -> "暂无后续课程"
                                current.todayTotalCount > 0 -> "已结课"
                                else -> "今日无课"
                            },
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(current.todayRemainingPlan) { course ->
                            CourseItem(
                                course = course,
                                enableSharedTransition = false,
                                onCourseItemClicked = {
                                    model.redirectToCourse(it, fromOverlay = true)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

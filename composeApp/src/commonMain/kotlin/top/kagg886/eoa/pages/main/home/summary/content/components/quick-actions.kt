package top.kagg886.eoa.pages.main.home.summary.content.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import top.kagg886.util.Platform
import top.kagg886.util.current

private data class QuickActionItem(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
fun SummaryQuickActions(
    isGraduateClient: Boolean,
    onCourseManage: () -> Unit,
    onExportIcs: () -> Unit,
    onExportCalendar: () -> Unit,
    onExamStatistic: () -> Unit,
    onNavigateSecondClass: () -> Unit,
    onNavigateFitness: () -> Unit,
    onNavigateLinks: () -> Unit,
    onSyncSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val showCalendarExport = Platform.current !is Platform.Desktop
    val actions = buildList {
        add(QuickActionItem("管理课表", Icons.AutoMirrored.Filled.ViewList, onCourseManage))
        add(QuickActionItem("导出 ICS", Icons.Default.FileDownload, onExportIcs))
        if (showCalendarExport) {
            add(QuickActionItem("写入日历", Icons.Default.CalendarMonth, onExportCalendar))
        }
        if (!isGraduateClient) {
            add(QuickActionItem("成绩统计", Icons.Default.Star, onExamStatistic))
            add(QuickActionItem("第二课堂", Icons.Default.Accessibility, onNavigateSecondClass))
            add(QuickActionItem("体测查询", Icons.Default.FitnessCenter, onNavigateFitness))
        }
        add(QuickActionItem("常用链接", Icons.Default.Link, onNavigateLinks))
        add(QuickActionItem("同步设置", Icons.Default.Sync, onSyncSettings))
    }.take(6)

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        actions.forEach { action ->
            AssistChip(
                onClick = action.onClick,
                label = { Text(action.label) },
                leadingIcon = {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        modifier = Modifier.size(AssistChipDefaults.IconSize),
                    )
                },
            )
        }
    }
}

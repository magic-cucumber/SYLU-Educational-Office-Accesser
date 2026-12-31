package top.kagg886.eoa.pages.main.settings.advanced

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlexBox
import androidx.compose.foundation.layout.FlexWrap
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PrivateConnectivity
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eygraber.compose.placeholder.PlaceholderHighlight
import com.eygraber.compose.placeholder.material3.placeholder
import com.eygraber.compose.placeholder.material3.shimmer
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.orbitmvi.orbit.compose.collectAsState
import top.kagg886.eoa.LocalNavController
import top.kagg886.eoa.component.BackIconButton
import top.kagg886.eoa.component.CollapseListItem
import top.kagg886.eoa.component.Slider
import top.kagg886.eoa.pages.logcat.LogcatRoute
import top.kagg886.eoa.pages.main.MainScreen
import top.kagg886.eoa.pages.rootViewModel
import top.kagg886.util.toFixed
import kotlin.math.roundToInt

@Serializable
data object AdvancedSettingsRoute

@Composable
fun AdvancedSettingsScreen() = MainScreen {
    val nav = LocalNavController.current
    val scope = rememberCoroutineScope()

    val rootModel = rootViewModel()
    val rootState by rootModel.collectAsState()
    val showAllSummaryCards by rootState.showAllSummaryCards.collectAsState()
    val enableCrashReport by rootState.enableCrashReport.collectAsState()
    val animationSpeed by rootState.animationSpeed.collectAsState()
    val sensitive by rootState.sensitive.collectAsState()


    var crash by remember {
        mutableStateOf(false)
    }
    LaunchedEffect(crash) {
        if (crash) {
            throw IllegalStateException("高级设置手动触发主线程异常")
        }
    }
    AdvancedSettingsScreenContent(
        sensitive = sensitive,
        showAllSummaryCards = showAllSummaryCards,
        onShowAllSummaryCardsChanged = rootModel::postShowAllSummaryCards,
        enableCrashReport = enableCrashReport,
        onEnableCrashReportChanged = rootModel::postEnableCrashReportSetting,
        animationSpeed = animationSpeed,
        onAnimationSpeedChanged = {
            rootModel.postAnimationSpeed(it)
        },
        onLogcatClicked = {
            nav.navigate(LogcatRoute)
        },
        onMainThreadExceptionClicked = {
            crash = true
        },
        onCoroutineExceptionClicked = {
            scope.launch {
                throw IllegalStateException("高级设置手动触发协程异常")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdvancedSettingsScreenContent(
    sensitive: List<String>,
    showAllSummaryCards: Boolean,
    onShowAllSummaryCardsChanged: (Boolean) -> Unit,
    enableCrashReport: Boolean,
    onEnableCrashReportChanged: (Boolean) -> Unit,
    animationSpeed: Float,
    onAnimationSpeedChanged: (Float) -> Unit,
    onLogcatClicked: () -> Unit,
    onMainThreadExceptionClicked: () -> Unit,
    onCoroutineExceptionClicked: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("高级") },
                navigationIcon = { BackIconButton() }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
        ) {
            var animationSpeedDialog by remember { mutableStateOf(false) }
            if (animationSpeedDialog) {
                AlertDialog(
                    onDismissRequest = { animationSpeedDialog = false; },
                    confirmButton = {
                        TextButton(
                            onClick = { animationSpeedDialog = false; }
                        ) {
                            Text("确定")
                        }
                    },
                    title = { Text("当前速率: ${animationSpeed.displaySpeed()}") },
                    text = {
                        Column {
                            Slider(
                                value = animationSpeed,
                                valueRange = 0.1f..1.2f,
                                steps = 10,
                                onValueChange = { onAnimationSpeedChanged(it) },
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("0.1x")
                                Text("1x")
                            }
                        }
                    }
                )
            }

            ListItem(
                content = { Text("全局动画速率") },
                supportingContent = { Text("开发用，如非必要请勿更改。") },
                leadingContent = {
                    Icon(
                        Icons.Default.Animation,
                        contentDescription = "动画速率",
                    )
                },
                modifier = Modifier.clickable { animationSpeedDialog = true }
            )

            ListItem(
                content = { Text("启用崩溃上传功能") },
                supportingContent = { Text("应用崩溃时自动收集并加密上传崩溃信息") },
                leadingContent = {
                    Icon(
                        Icons.Default.BugReport,
                        contentDescription = "启用崩溃上传功能",
                    )
                },
                trailingContent = {
                    Switch(
                        checked = enableCrashReport,
                        onCheckedChange = onEnableCrashReportChanged,
                    )
                },
            )

            ListItem(
                content = { Text("强制显示全部概要卡片") },
                supportingContent = { Text("轮播和网格均显示所有卡片，无数据时显示空状态") },
                leadingContent = { Icon(Icons.Default.BugReport, contentDescription = null) },
                trailingContent = {
                    Switch(
                        checked = showAllSummaryCards,
                        onCheckedChange = onShowAllSummaryCardsChanged,
                    )
                },
            )

            var expand by remember { mutableStateOf(false) }
            CollapseListItem(
                expanded = expand,
                onExpandedChange = { expand = it },
                title = {
                    ListItem(
                        content = {
                            Text("敏感词列表")
                        },
                        supportingContent = {
                            Text(
                                text = if (expand) "点击条目以显示具体的敏感词" else "这些词汇不会进入日志，仅供调试用"
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Default.PrivateConnectivity, contentDescription = "privacy words")
                        }
                    )
                }
            ) {
                FlexBox(
                    modifier = Modifier.fillMaxWidth(),
                    config = { wrap(FlexWrap.Wrap) }
                ) {
                    for (i in sensitive) {
                        var show by remember { mutableStateOf(false) }
                        AssistChip(
                            modifier = Modifier.padding(start = 8.dp),
                            onClick = { show = !show },
                            shape = RoundedCornerShape(8.dp),
                            label = {
                                Text(
                                    text = when {
                                        show -> i
                                        i.length <= 6 -> "******"
                                        else -> "${i.take(3)}***${i.takeLast(3)}"
                                    }
                                )
                            },
                        )
                    }
                }

            }

            ListItem(
                content = { Text("系统日志") },
                leadingContent = {
                    Icon(
                        Icons.AutoMirrored.Filled.Notes,
                        contentDescription = "系统日志",
                    )
                },
                trailingContent = {
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "进入",
                    )
                },
                modifier = Modifier.clickable(onClick = onLogcatClicked)
            )

            ListItem(
                content = { Text("主线程抛出异常") },
                supportingContent = { Text("没事别点") },
                leadingContent = {
                    Icon(
                        Icons.Default.Error,
                        contentDescription = "主线程抛出异常",
                    )
                },
                modifier = Modifier.clickable(onClick = onMainThreadExceptionClicked)
            )

            ListItem(
                content = { Text("协程抛出异常") },
                supportingContent = { Text("没事别点") },
                leadingContent = {
                    Icon(
                        Icons.Default.Error,
                        contentDescription = "协程抛出异常",
                    )
                },
                modifier = Modifier.clickable(onClick = onCoroutineExceptionClicked)
            )
        }
    }
}

private fun Float.displaySpeed(): String =
    (this * 10).roundToInt().let { value ->
        if (value == 10) "1x" else "${value / 10}.${value % 10}x"
    }

package top.kagg886.eoa.pages.main.home.summary.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.currentBackStackEntryAsState
import com.dokar.sonner.ToasterState
import com.dokar.sonner.rememberToasterState
import top.kagg886.eoa.LocalNavController
import top.kagg886.eoa.LocalNavigationSuiteType
import top.kagg886.eoa.component.BackIconButton
import top.kagg886.eoa.component.bottomsheet.BottomSheetPageScaffold
import top.kagg886.eoa.component.drawer.DrawerSheetPageScaffold
import top.kagg886.eoa.component.drawer.DrawerSheetPopupDirection
import top.kagg886.eoa.util.isNavigationBar

@Composable
fun AdaptiveOverlayPageScaffold(
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    snack: ToasterState = rememberToasterState(),
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val suiteType = LocalNavigationSuiteType.current
    val nav = LocalNavController.current
    val entry = LocalLifecycleOwner.current as? NavBackStackEntry
    val currentEntry by nav.currentBackStackEntryAsState()
    val isExiting = entry != null && currentEntry != null && currentEntry != entry

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 单次打开锁定呈现形态，避免桌面缩放跨 720.dp 重放动画、卡黑遮罩或丢滚动位置
        val useDrawer = remember { !suiteType.isNavigationBar && maxWidth >= 720.dp }
        val overlayModifier = if (isExiting) {
            modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
        } else {
            modifier
        }

        if (useDrawer) {
            val drawerMaxWidth = minOf(400.dp, maxWidth * 0.45f).coerceAtLeast(360.dp)
            DrawerSheetPageScaffold(
                modifier = overlayModifier,
                snack = snack,
                maxWidth = drawerMaxWidth,
                direction = DrawerSheetPopupDirection.RIGHT,
            ) {
                Column(Modifier.fillMaxSize()) {
                    OverlayTopBar(title = title, actions = actions, onClose = { close() })
                    content()
                }
            }
        } else {
            val sheetMaxHeight = if (maxHeight > 0.dp) maxHeight * 0.82f else Dp.Unspecified
            BottomSheetPageScaffold(
                modifier = overlayModifier,
                snack = snack,
                maxExpandedHeight = sheetMaxHeight,
            ) {
                Column(Modifier.fillMaxWidth().matchContent()) {
                    OverlayTopBar(title = title, actions = actions, onClose = { dismiss() })
                    content()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OverlayTopBar(
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
    onClose: () -> Unit,
) {
    TopAppBar(
        windowInsets = WindowInsets(),
        title = title,
        navigationIcon = {
            BackIconButton(
                icon = { Icon(Icons.Default.Close, contentDescription = "Close") },
                onBackPressed = { onClose() },
            )
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    )
}

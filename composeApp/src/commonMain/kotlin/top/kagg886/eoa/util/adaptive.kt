package top.kagg886.eoa.util

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import top.kagg886.util.asTaggedLogger

data class LayoutInfo(
    val size: DpSize,
    val type: NavigationSuiteType
)

@Composable
fun rememberCurrentLayoutInfo(): LayoutInfo {
    val info = currentWindowAdaptiveInfoV2()
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val data = remember(size,density,info) {
        val dpSize = with(density) {
            DpSize(size.width.toDp(),size.height.toDp())
        }
        LayoutInfo(
            size = dpSize,
            type = if (dpSize.width >= 1200.dp) NavigationSuiteType.NavigationDrawer else NavigationSuiteScaffoldDefaults.navigationSuiteType(info)
        )
    }

    return data
}

/** Whether navigation is placed along the bottom rather than the side. */
val NavigationSuiteType.isNavigationBar: Boolean
    get() = this == NavigationSuiteType.ShortNavigationBarCompact ||
            this == NavigationSuiteType.ShortNavigationBarMedium ||
            this == NavigationSuiteType.NavigationBar

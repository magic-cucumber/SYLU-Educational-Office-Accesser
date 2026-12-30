package top.kagg886.eoa.pages.main.home.summary

import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.dialog
import androidx.navigation.navDeepLink
import kotlinx.serialization.Serializable
import top.kagg886.eoa.component.nav.transition
import top.kagg886.eoa.pages.main.home.summary.content.SummaryContentRoute
import top.kagg886.eoa.pages.main.home.summary.content.SummaryContentScreen
import top.kagg886.eoa.pages.main.home.summary.notice.SystemNoticeRoute
import top.kagg886.eoa.pages.main.home.summary.notice.SystemNoticeScreen

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/30 10:30
 * ================================================
 */

@Serializable
data object SummaryRoute

val installSummaryRoute: NavGraphBuilder.() -> Unit = {
    transition<SummaryContentRoute>(
        deepLinks = listOf(navDeepLink<SummaryContentRoute>(basePath = "eoa://home/summary"))
    ) { SummaryContentScreen() }
    dialog<SystemNoticeRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) { SystemNoticeScreen() }
}

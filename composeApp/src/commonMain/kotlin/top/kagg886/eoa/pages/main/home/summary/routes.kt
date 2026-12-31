package top.kagg886.eoa.pages.main.home.summary

import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.dialog
import androidx.navigation.navDeepLink
import kotlinx.serialization.Serializable
import top.kagg886.eoa.component.nav.transition
import top.kagg886.eoa.pages.main.home.summary.content.SummaryContentRoute
import top.kagg886.eoa.pages.main.home.summary.content.SummaryContentScreen
import top.kagg886.eoa.pages.main.home.summary.exam.SummaryUpcomingExamRoute
import top.kagg886.eoa.pages.main.home.summary.exam.SummaryUpcomingExamScreen
import top.kagg886.eoa.pages.main.home.summary.extend.SummaryExperimentRoute
import top.kagg886.eoa.pages.main.home.summary.extend.SummaryExperimentScreen
import top.kagg886.eoa.pages.main.home.summary.notice.SystemNoticeRoute
import top.kagg886.eoa.pages.main.home.summary.notice.SystemNoticeScreen
import top.kagg886.eoa.pages.main.home.summary.today.SummaryTodayRemainingRoute
import top.kagg886.eoa.pages.main.home.summary.today.SummaryTodayRemainingScreen
import top.kagg886.eoa.pages.main.home.summary.tomorrow.SummaryTomorrowCourseRoute
import top.kagg886.eoa.pages.main.home.summary.tomorrow.SummaryTomorrowCourseScreen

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
    dialog<SystemNoticeRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
        SystemNoticeScreen()
    }
    dialog<SummaryUpcomingExamRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
        SummaryUpcomingExamScreen()
    }
    dialog<SummaryTodayRemainingRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
        SummaryTodayRemainingScreen()
    }
    dialog<SummaryTomorrowCourseRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
        SummaryTomorrowCourseScreen()
    }
    dialog<SummaryExperimentRoute>(dialogProperties = DialogProperties(usePlatformDefaultWidth = false)) {
        SummaryExperimentScreen()
    }
}

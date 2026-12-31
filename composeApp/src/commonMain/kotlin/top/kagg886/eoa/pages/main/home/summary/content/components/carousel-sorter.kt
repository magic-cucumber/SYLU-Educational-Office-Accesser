package top.kagg886.eoa.pages.main.home.summary.content.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.kagg886.util.toFixed

enum class SummaryModuleId(
    val requiresUndergrad: Boolean,
    val defaultOrder: Int,
    val baseWeight: Int,
    val isFullWidthBento: Boolean = false,
) {
    IN_PROGRESS_COURSE(requiresUndergrad = false, defaultOrder = 0, baseWeight = 60, isFullWidthBento = false),
    UPCOMING_EXAMS(requiresUndergrad = true, defaultOrder = 1, baseWeight = 55, isFullWidthBento = true),
    TODAY_REMAINING(requiresUndergrad = false, defaultOrder = 2, baseWeight = 48, isFullWidthBento = false),
    TOMORROW_COURSES(requiresUndergrad = false, defaultOrder = 3, baseWeight = 45, isFullWidthBento = false),
    TERM_PROGRESS(requiresUndergrad = false, defaultOrder = 4, baseWeight = 42, isFullWidthBento = false),
    UNREAD_NOTICES(requiresUndergrad = true, defaultOrder = 5, baseWeight = 40, isFullWidthBento = false),
    COMPLETED_EXAMS(requiresUndergrad = true, defaultOrder = 6, baseWeight = 35, isFullWidthBento = true),
    EXPERIMENT_CLASSES(requiresUndergrad = true, defaultOrder = 7, baseWeight = 32, isFullWidthBento = false),
    WEEKLY_LOAD(requiresUndergrad = false, defaultOrder = 8, baseWeight = 25, isFullWidthBento = false),
    SEMESTER_COURSES(requiresUndergrad = false, defaultOrder = 9, baseWeight = 18, isFullWidthBento = true),
}

enum class CarouselPriorityTier(val rank: Int) {
    P0_CRITICAL(0),
    P1_ACTIVE(1),
    P2_UPCOMING(2),
    P3_PASSIVE(3),
    P4_EMPTY(4),
}

enum class CarouselCardTone {
    PRIMARY_CONTAINER,
    SECONDARY_CONTAINER,
    TERTIARY_CONTAINER,
    ERROR_CONTAINER,
    SURFACE_CONTAINER_HIGH,
}

data class SummaryModuleSortInput(
    val hour: Int = 12,
    val isHoliday: Boolean = false,
    val isBeforeTerm: Boolean = false,
    val showExperimentClass: Boolean = true,
    // IN_PROGRESS_COURSE
    val hasInProgressCourse: Boolean = false,
    val inProgressHeadline: String = "",
    val inProgressRemainingMinutes: Int = 0,
    val inProgressBadges: List<String> = emptyList(),
    // UPCOMING_EXAMS
    val examCount30d: Int = 0,
    val nearestExamMinutes: Int? = null,
    val nearestExamTitle: String = "",
    // TODAY_REMAINING
    val todayTotalCount: Int = 0,
    val todayRemainingCount: Int = 0,
    val minutesToNextClass: Int? = null,
    val nextTodayClassHeadline: String = "",
    // TOMORROW_COURSES
    val tomorrowCount: Int = 0,
    val hasTomorrowEarlyClassBefore9: Boolean = false,
    val firstTomorrowClassHeadline: String = "",
    // TERM_PROGRESS
    val weekNumber: Int = 0,
    val totalWeeks: Int = 0,
    val termProgressPercent: Float = 0f,
    val daysToNextHoliday: Int? = null,
    // UNREAD_NOTICES
    val unreadNoticeCount: Int = 0,
    val latestUnreadNoticeTitle: String = "",
    // COMPLETED_EXAMS
    val termExamCount: Int = 0,
    val hasRecentGradeWithin7d: Boolean = false,
    val hasFailedExam: Boolean = false,
    val latestExamName: String = "",
    // EXPERIMENT_CLASSES
    val extendCount: Int = 0,
    val firstExtendName: String = "",
    // WEEKLY_LOAD
    val weekTotalCount: Int = 0,
    val weekRemainingCount: Int = 0,
    // SEMESTER_COURSES
    val semesterCourseCount: Int = 0,
    val semesterTotalCredits: Double = 0.0,
)

data class RankedSummaryModule(
    val id: SummaryModuleId,
    val tier: CarouselPriorityTier,
    val score: Int,
    val tone: CarouselCardTone,
    val category: String,
    val headline: String,
    val metricText: String,
    val isInteractive: Boolean,
    val isUnavailable: Boolean = false,
    val badges: List<String> = emptyList(),
)

data class SummaryModulePartition(
    val carouselModules: List<RankedSummaryModule>,
    val bentoModules: List<RankedSummaryModule>,
)

private val SummaryModuleComparator = compareBy<RankedSummaryModule> { it.tier.rank }
    .thenByDescending { it.score }
    .thenBy { it.id.defaultOrder }

fun scoreSummaryModule(
    id: SummaryModuleId,
    input: SummaryModuleSortInput,
): RankedSummaryModule = when (id) {
    SummaryModuleId.IN_PROGRESS_COURSE -> scoreInProgressCourse(input)
    SummaryModuleId.UPCOMING_EXAMS -> scoreUpcomingExams(input)
    SummaryModuleId.TODAY_REMAINING -> scoreTodayRemaining(input)
    SummaryModuleId.TOMORROW_COURSES -> scoreTomorrowCourses(input)
    SummaryModuleId.TERM_PROGRESS -> scoreTermProgress(input)
    SummaryModuleId.UNREAD_NOTICES -> scoreUnreadNotices(input)
    SummaryModuleId.COMPLETED_EXAMS -> scoreCompletedExams(input)
    SummaryModuleId.EXPERIMENT_CLASSES -> scoreExperimentClasses(input)
    SummaryModuleId.WEEKLY_LOAD -> scoreWeeklyLoad(input)
    SummaryModuleId.SEMESTER_COURSES -> scoreSemesterCourses(input)
}

fun partitionSummaryModules(
    input: SummaryModuleSortInput,
    isGraduateClient: Boolean,
    showAllModules: Boolean = false,
): SummaryModulePartition {
    if (showAllModules) {
        val visibleInput = input.copy(showExperimentClass = true)
        val modules = SummaryModuleId.entries.map { id ->
            val module = scoreSummaryModule(id, visibleInput)
            if (isGraduateClient && id.requiresUndergrad) {
                module.copy(
                    tier = CarouselPriorityTier.P4_EMPTY,
                    score = id.baseWeight - 30,
                    tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
                    headline = "研究生账号不支持",
                    metricText = "不可用",
                    isInteractive = false,
                    isUnavailable = true,
                )
            } else {
                module
            }
        }.sortedWith(SummaryModuleComparator)
        return SummaryModulePartition(carouselModules = modules, bentoModules = modules)
    }

    val candidates = SummaryModuleId.entries
        .filterNot { isGraduateClient && it.requiresUndergrad }
        .filterNot { it == SummaryModuleId.IN_PROGRESS_COURSE && (input.isHoliday || !input.hasInProgressCourse) }
        .filterNot {
            it == SummaryModuleId.EXPERIMENT_CLASSES &&
                (input.isHoliday || !input.showExperimentClass || input.extendCount <= 0)
        }
        .map { id -> scoreSummaryModule(id, input) }
        .sortedWith(SummaryModuleComparator)

    val capacity = if (isGraduateClient) 3 else 4
    if (input.isHoliday) {
        val nonEmpty = candidates.filter { it.tier != CarouselPriorityTier.P4_EMPTY }
        return if (nonEmpty.size < 3) {
            SummaryModulePartition(
                carouselModules = emptyList(),
                bentoModules = nonEmpty,
            )
        } else {
            SummaryModulePartition(
                carouselModules = nonEmpty.take(capacity),
                bentoModules = nonEmpty.drop(capacity),
            )
        }
    }

    val top = candidates.take(capacity)
    val bottom = candidates.drop(capacity).filterNot {
        it.tier == CarouselPriorityTier.P4_EMPTY &&
            (
                it.id == SummaryModuleId.UNREAD_NOTICES ||
                    it.id == SummaryModuleId.COMPLETED_EXAMS ||
                    it.id == SummaryModuleId.UPCOMING_EXAMS
                )
    }
    return SummaryModulePartition(
        carouselModules = top,
        bentoModules = bottom,
    )
}

fun desiredCarouselLargeCount(innerWidth: Dp): Int = when {
    innerWidth < 528.dp -> 2
    innerWidth < 836.dp -> 3
    else -> 4
}

fun computeEqualWidthCarouselItemWidth(
    innerWidth: Dp,
    largeCount: Int,
    itemSpacing: Dp = 8.dp,
    targetSmallWidth: Dp = 52.dp,
): Dp {
    require(largeCount > 0) { "largeCount must be positive" }
    return ((innerWidth - targetSmallWidth - itemSpacing * largeCount) / largeCount)
        .coerceAtLeast(116.dp)
}

private fun scoreInProgressCourse(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.IN_PROGRESS_COURSE
    if (input.isHoliday || !input.hasInProgressCourse) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 30,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "正在进行",
            headline = "暂无课程",
            metricText = "0 分钟",
            isInteractive = false,
        )
    }
    return RankedSummaryModule(
        id = id,
        tier = CarouselPriorityTier.P1_ACTIVE,
        score = id.baseWeight + 35,
        tone = CarouselCardTone.PRIMARY_CONTAINER,
        category = "正在进行",
        headline = input.inProgressHeadline.ifBlank { "当前课程" },
        metricText = "${input.inProgressRemainingMinutes.coerceAtLeast(1)} 分钟",
        isInteractive = true,
        badges = input.inProgressBadges,
    )
}

private fun scoreUpcomingExams(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.UPCOMING_EXAMS
    val nearestMinutes = input.nearestExamMinutes
    if (input.examCount30d <= 0 || nearestMinutes == null) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 30,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "近期考试",
            headline = "未来 30 天",
            metricText = "0 场",
            isInteractive = true,
        )
    }

    val (tier, bonus, tone) = when {
        nearestMinutes <= 24 * 60 -> Triple(
            CarouselPriorityTier.P0_CRITICAL,
            60,
            CarouselCardTone.ERROR_CONTAINER,
        )

        nearestMinutes <= 48 * 60 -> Triple(
            CarouselPriorityTier.P0_CRITICAL,
            50,
            CarouselCardTone.ERROR_CONTAINER,
        )

        nearestMinutes <= 168 * 60 -> Triple(
            CarouselPriorityTier.P1_ACTIVE,
            35,
            CarouselCardTone.TERTIARY_CONTAINER,
        )

        else -> Triple(
            CarouselPriorityTier.P2_UPCOMING,
            15,
            CarouselCardTone.SECONDARY_CONTAINER,
        )
    }

    val metricText = when {
        nearestMinutes <= 0 -> "即将开考"
        nearestMinutes < 60 -> "$nearestMinutes 分钟"
        nearestMinutes < 24 * 60 -> "${nearestMinutes / 60} 小时"
        else -> "${nearestMinutes / (24 * 60)} 天"
    }

    return RankedSummaryModule(
        id = id,
        tier = tier,
        score = id.baseWeight + bonus,
        tone = tone,
        category = "近期考试",
        headline = input.nearestExamTitle.ifBlank { "未来 30 天" },
        metricText = metricText,
        isInteractive = true,
    )
}

private fun scoreTodayRemaining(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.TODAY_REMAINING
    if (input.isHoliday || input.todayRemainingCount <= 0) {
        val hasTodayCourses = !input.isHoliday && input.todayTotalCount > 0
        val headline = if (hasTodayCourses) "共 ${input.todayTotalCount} 节" else "今日无课"
        val metricText = if (hasTodayCourses && !input.hasInProgressCourse) "已结课" else "0 节"
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 18,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "今日剩余",
            headline = headline,
            metricText = metricText,
            isInteractive = false,
        )
    }

    val (tier, bonus, tone) = when {
        !input.hasInProgressCourse &&
            input.minutesToNextClass != null &&
            input.minutesToNextClass <= 60 -> Triple(
            CarouselPriorityTier.P1_ACTIVE,
            40,
            CarouselCardTone.PRIMARY_CONTAINER,
        )

        !input.hasInProgressCourse -> Triple(
            CarouselPriorityTier.P2_UPCOMING,
            22,
            CarouselCardTone.SURFACE_CONTAINER_HIGH,
        )

        else -> Triple(
            CarouselPriorityTier.P3_PASSIVE,
            10,
            CarouselCardTone.SURFACE_CONTAINER_HIGH,
        )
    }

    return RankedSummaryModule(
        id = id,
        tier = tier,
        score = id.baseWeight + bonus,
        tone = tone,
        category = "今日剩余",
        headline = input.nextTodayClassHeadline.ifBlank { "共 ${input.todayTotalCount} 节" },
        metricText = "${input.todayRemainingCount} 节",
        isInteractive = true,
    )
}

private fun scoreTomorrowCourses(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.TOMORROW_COURSES
    if (input.isHoliday || input.tomorrowCount <= 0) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 25,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "明日课程",
            headline = "明日无课",
            metricText = "0 节",
            isInteractive = false,
        )
    }

    val todayFinished = !input.hasInProgressCourse && input.todayRemainingCount <= 0
    val (tier, bonus, tone) = when {
        todayFinished && input.hour >= 18 -> Triple(
            CarouselPriorityTier.P1_ACTIVE,
            (if (input.hasTomorrowEarlyClassBefore9) 30 else 20) + 15,
            CarouselCardTone.PRIMARY_CONTAINER,
        )

        todayFinished -> Triple(
            CarouselPriorityTier.P2_UPCOMING,
            10,
            CarouselCardTone.SURFACE_CONTAINER_HIGH,
        )

        else -> Triple(
            CarouselPriorityTier.P3_PASSIVE,
            if (input.hasTomorrowEarlyClassBefore9) 5 else 0,
            CarouselCardTone.SURFACE_CONTAINER_HIGH,
        )
    }

    return RankedSummaryModule(
        id = id,
        tier = tier,
        score = id.baseWeight + bonus,
        tone = tone,
        category = "明日课程",
        headline = input.firstTomorrowClassHeadline.ifBlank { "明日有课" },
        metricText = "${input.tomorrowCount} 节",
        isInteractive = true,
    )
}

private fun scoreTermProgress(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.TERM_PROGRESS
    if (input.isHoliday) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P2_UPCOMING,
            score = id.baseWeight + 25,
            tone = CarouselCardTone.SECONDARY_CONTAINER,
            category = "学期进度",
            headline = if (input.isBeforeTerm) "准备开学吧" else "享受假期吧",
            metricText = if (input.isBeforeTerm) "未开学" else "假期中",
            isInteractive = false,
        )
    }

    if (input.totalWeeks <= 0) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 30,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "学期进度",
            headline = "暂无校历",
            metricText = "--",
            isInteractive = false,
        )
    }

    val isFinalTwoWeeks = input.weekNumber >= input.totalWeeks - 2
    val isNearHoliday = input.daysToNextHoliday != null && input.daysToNextHoliday in 0..7
    val bonus = when {
        isFinalTwoWeeks -> 22
        isNearHoliday -> 18
        else -> 12
    }
    val tone = if (isFinalTwoWeeks) {
        CarouselCardTone.PRIMARY_CONTAINER
    } else {
        CarouselCardTone.SECONDARY_CONTAINER
    }

    return RankedSummaryModule(
        id = id,
        tier = CarouselPriorityTier.P2_UPCOMING,
        score = id.baseWeight + bonus,
        tone = tone,
        category = "学期进度",
        headline = "第 ${input.weekNumber} / ${input.totalWeeks} 周",
        metricText = "${(input.termProgressPercent.coerceIn(0f, 1f) * 100f).toFixed(1)}%",
        isInteractive = false,
    )
}

private fun scoreUnreadNotices(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.UNREAD_NOTICES
    if (input.unreadNoticeCount <= 0) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 30,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "教务通知",
            headline = "全部已读",
            metricText = "0 条",
            isInteractive = true,
        )
    }

    val bonus = if (input.unreadNoticeCount >= 3) 28 else 18
    return RankedSummaryModule(
        id = id,
        tier = CarouselPriorityTier.P2_UPCOMING,
        score = id.baseWeight + bonus,
        tone = CarouselCardTone.TERTIARY_CONTAINER,
        category = "教务通知",
        headline = input.latestUnreadNoticeTitle.ifBlank { "未读通知" },
        metricText = "${input.unreadNoticeCount} 条",
        isInteractive = true,
    )
}

private fun scoreCompletedExams(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.COMPLETED_EXAMS
    if (input.termExamCount <= 0) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 30,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "已出成绩",
            headline = "本学期",
            metricText = "0 科",
            isInteractive = true,
        )
    }

    if (input.hasRecentGradeWithin7d) {
        val bonus = 30 + if (input.hasFailedExam) 10 else 0
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P2_UPCOMING,
            score = id.baseWeight + bonus,
            tone = CarouselCardTone.PRIMARY_CONTAINER,
            category = "已出成绩",
            headline = input.latestExamName.ifBlank { "本学期" },
            metricText = "${input.termExamCount} 科",
            isInteractive = true,
        )
    }

    return RankedSummaryModule(
        id = id,
        tier = CarouselPriorityTier.P3_PASSIVE,
        score = id.baseWeight + 10,
        tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
        category = "已出成绩",
        headline = input.latestExamName.ifBlank { "本学期" },
        metricText = "${input.termExamCount} 科",
        isInteractive = true,
    )
}

private fun scoreExperimentClasses(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.EXPERIMENT_CLASSES
    if (input.isHoliday || !input.showExperimentClass || input.extendCount <= 0) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 30,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "本周实验课",
            headline = "暂无实验课",
            metricText = "0 项",
            isInteractive = false,
        )
    }

    return RankedSummaryModule(
        id = id,
        tier = CarouselPriorityTier.P2_UPCOMING,
        score = id.baseWeight + 18,
        tone = CarouselCardTone.SECONDARY_CONTAINER,
        category = "本周实验课",
        headline = input.firstExtendName.ifBlank { "本周实验" },
        metricText = "${input.extendCount} 项",
        isInteractive = true,
    )
}

private fun scoreWeeklyLoad(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.WEEKLY_LOAD
    if (input.isHoliday || input.weekTotalCount <= 0) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 25,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "本周课时",
            headline = "本周无课",
            metricText = "0 节",
            isInteractive = true,
        )
    }

    val bonus = when {
        input.weekRemainingCount >= 10 -> 12
        input.weekRemainingCount in 1..9 -> 6
        else -> 0
    }
    return RankedSummaryModule(
        id = id,
        tier = CarouselPriorityTier.P3_PASSIVE,
        score = id.baseWeight + bonus,
        tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
        category = "本周课时",
        headline = "本周共 ${input.weekTotalCount} 节",
        metricText = if (input.weekRemainingCount > 0) "剩 ${input.weekRemainingCount} 节" else "已结课",
        isInteractive = true,
    )
}

private fun scoreSemesterCourses(input: SummaryModuleSortInput): RankedSummaryModule {
    val id = SummaryModuleId.SEMESTER_COURSES
    if (input.semesterCourseCount <= 0) {
        return RankedSummaryModule(
            id = id,
            tier = CarouselPriorityTier.P4_EMPTY,
            score = id.baseWeight - 20,
            tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
            category = "本学期课程",
            headline = "暂无课程",
            metricText = "0 门",
            isInteractive = true,
        )
    }

    return RankedSummaryModule(
        id = id,
        tier = CarouselPriorityTier.P3_PASSIVE,
        score = id.baseWeight + 5,
        tone = CarouselCardTone.SURFACE_CONTAINER_HIGH,
        category = "本学期课程",
        headline = "共 ${formatSemesterCredits(input.semesterTotalCredits)} 学分",
        metricText = "${input.semesterCourseCount} 门",
        isInteractive = true,
    )
}

fun formatSemesterCredits(credits: Double): String =
    credits.toFixed(2).trimEnd('0').trimEnd('.')

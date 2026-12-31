package top.kagg886.eoa.pages.main.home.summary.content

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.until
import org.orbitmvi.orbit.compose.collectAsState
import org.orbitmvi.orbit.syntax.Syntax
import top.kagg886.backend.config.AppLoginPropertiesMMKV
import top.kagg886.backend.config.AppSyncMMKV
import top.kagg886.backend.database.AppDatabase
import top.kagg886.backend.database.dao.CourseAndExamNotification
import top.kagg886.backend.database.dao.CourseAndRecord
import top.kagg886.backend.database.dao.CourseEntity
import top.kagg886.backend.database.dao.CourseExtendEntity
import top.kagg886.backend.database.dao.ExamEntity
import top.kagg886.backend.database.dao.SystemNoticeEntity
import top.kagg886.eoa.LocalNavController
import top.kagg886.eoa.pages.main.MainRouteViewState
import top.kagg886.eoa.pages.main.MainRouteViewState.Empty.toViewModelKey
import top.kagg886.eoa.pages.main.home.EOAHomeModule
import top.kagg886.eoa.pages.main.home.course.detail.CourseDetailRoute
import top.kagg886.eoa.pages.main.home.summary.SummaryRoute
import top.kagg886.eoa.pages.main.home.summary.TodayClass
import top.kagg886.eoa.pages.main.home.summary.buildDayTimeline
import top.kagg886.eoa.pages.main.home.summary.computeRemainingMinutesToEnd
import top.kagg886.eoa.pages.main.home.summary.content.components.RankedSummaryModule
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryModuleId
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryModuleSortInput
import top.kagg886.eoa.pages.main.home.summary.content.components.partitionSummaryModules
import top.kagg886.eoa.pages.main.home.summary.filterUpcomingExamsWithin30Days
import top.kagg886.eoa.pages.main.home.summary.formatCourseFocusTitle
import top.kagg886.eoa.pages.main.home.summary.formatTimeHm
import top.kagg886.eoa.pages.main.home.summary.formatUpcomingExamCountdown
import top.kagg886.eoa.pages.main.mainViewModelOrNull
import top.kagg886.eoa.pages.rootViewModel
import top.kagg886.eoa.util.BaseViewModel
import top.kagg886.eoa.util.SnackBarType
import top.kagg886.eoa.util.intent
import top.kagg886.sylu_eoa.api.v2.bean.ExamStatus
import top.kagg886.sylu_eoa.api.v2.bean.SchoolCalender
import top.kagg886.util.calculateWeekNumber
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

const val GRADUATE_CLIENT_ID = "top.kagg886.sylu_eoa.api.graduate.EOAGraduateClientProvider"

@Composable
fun summaryViewModelOrNull(): SummaryModel? {
    val owner = LocalLifecycleOwner.current
    val nav = LocalNavController.current
    val cached = remember(owner) { arrayOfNulls<SummaryModel>(1) }
    val mainViewModel = mainViewModelOrNull() ?: return cached[0]
    val syncState by mainViewModel.collectAsState()
    val rootState by rootViewModel().collectAsState()
    val parentEntry = remember(nav, owner) {
        runCatching { nav.getBackStackEntry(SummaryRoute) }.getOrNull()
    }
    if (parentEntry == null || !parentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.CREATED)) {
        return cached[0]
    }

    val vm = viewModel(parentEntry, key = "summary-${syncState.toViewModelKey()}") {
        SummaryModel(
            syncState = syncState,
            database = mainViewModel.database,
            showHolidayCourseFlow = rootState.showHolidayCourse,
            showExperimentClassFlow = rootState.showExperimentClass,
        )
    }
    cached[0] = vm
    return vm
}

class SummaryModel(
    private val syncState: MainRouteViewState,
    database: AppDatabase,
    private val showHolidayCourseFlow: StateFlow<Boolean>,
    private val showExperimentClassFlow: StateFlow<Boolean>,
) : BaseViewModel<SummaryState, SummarySideEffect>(
    name = "SummaryModel",
    initial = SummaryState.Loading,
) {
    private val courseDao = database.courseDao()
    private val courseRecordDao = database.courseRecordDao()
    private val courseExtendDao = database.courseExtendDao()
    private val examNotificationDao = database.examNotificationDao()
    private val examDao = database.examDao()
    private val noticeDao = database.noticeDao()

    override suspend fun Syntax<SummaryState, SummarySideEffect>.init() {
        when (syncState) {
            is MainRouteViewState.SyncFailed -> {
                if (syncState.haveDirtyData) {
                    observeSummaryData()
                } else {
                    reduce { SummaryState.Failed(syncState.message) }
                }
            }

            is MainRouteViewState.SyncProcess -> {
                if (syncState.haveDirtyData) {
                    observeSummaryData()
                } else {
                    reduce { SummaryState.Loading }
                }
            }

            is MainRouteViewState.SyncSuccess -> {
                observeSummaryData()
            }

            MainRouteViewState.Empty -> {
                if (AppSyncMMKV.calender != null) {
                    observeSummaryData()
                } else {
                    reduce { SummaryState.Loading }
                }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeSummaryData() = intent("summary-observe") {
        val calendar = AppSyncMMKV.calender
        if (calendar == null) {
            reduce { SummaryState.Failed("缺少校历信息，请重新同步") }
            return@intent
        }

        val timeZone = TimeZone.currentSystemDefault()
        val term = AppSyncMMKV.picker?.default?.asTerm()
        val yearCode = term?.xnm?.ifEmpty { null }
        val xqmCode = term?.xqm?.ifEmpty { null }

        val academicFlow = combine(
            examNotificationDao.getAllWithCourseFlow(),
            examDao.allFlow(yearCode = yearCode, xqmCode = xqmCode),
            noticeDao.allFlow(includeAll = false),
            AppLoginPropertiesMMKV.clientIdFlow,
        ) { examNotifications, termExams, unreadNotices, clientId ->
            AcademicSnapshot(
                examNotifications = examNotifications,
                termExams = termExams,
                unreadNotices = unreadNotices,
                isGraduateClient = clientId == GRADUATE_CLIENT_ID,
            )
        }

        dayBoundaryFlow(timeZone)
            .flatMapLatest { today ->
                val (isAfterEnd, isBeforeTerm, currentWeek) = calendar.calculateWeekNumber(today)
                val isHoliday = isAfterEnd || isBeforeTerm || currentWeek == -1

                val courseRecordsFlow: Flow<List<CourseAndRecord>> = if (isHoliday) {
                    flowOf(emptyList())
                } else {
                    val todayStart = today.atTime(0, 0)
                    val tomorrowEnd = today.plus(2, DateTimeUnit.DAY).atTime(0, 0)
                    val weekStart = calendar.start.plus(currentWeek - 1, DateTimeUnit.WEEK).atTime(0, 0)
                    val weekEnd = calendar.start.plus(currentWeek, DateTimeUnit.WEEK).atTime(0, 0)
                    courseRecordDao.getCoursesWithRecordInfoFlow(
                        start = minOf(weekStart, todayStart),
                        end = maxOf(weekEnd, tomorrowEnd),
                    )
                }

                val courseExtendFlow: Flow<List<CourseExtendEntity>> = if (isHoliday) {
                    flowOf(emptyList())
                } else {
                    courseExtendDao.allFlow(currentWeek)
                }

                val scheduleFlow = combine(
                    courseRecordsFlow,
                    courseExtendFlow,
                    courseDao.allFlow(),
                    showHolidayCourseFlow,
                    showExperimentClassFlow,
                ) { records, extendClasses, allCourses, showHolidayCourse, showExperimentClass ->
                    ScheduleSnapshot(
                        records = records,
                        extendClasses = extendClasses,
                        allCourses = allCourses,
                        showHolidayCourse = showHolidayCourse,
                        showExperimentClass = showExperimentClass,
                    )
                }

                combine(
                    scheduleFlow,
                    academicFlow,
                    minuteClockFlow(),
                ) { schedule, academic, now ->
                    buildSummarySuccessState(
                        now = now,
                        timeZone = timeZone,
                        calendar = calendar,
                        records = schedule.records,
                        extendClasses = schedule.extendClasses,
                        allCourses = schedule.allCourses,
                        examNotifications = academic.examNotifications,
                        termExams = academic.termExams,
                        unreadNotices = academic.unreadNotices,
                        showHolidayCourse = schedule.showHolidayCourse,
                        showExperimentClass = schedule.showExperimentClass,
                        isGraduateClient = academic.isGraduateClient,
                    )
                }
            }
            .flowOn(Dispatchers.IO)
            .distinctUntilChanged()
            .collect { nextState ->
                reduce { nextState }
            }
    }

    fun onModuleClicked(module: RankedSummaryModule) =
        intent("summary-module-click-${module.id.name.lowercase()}") {
            if (!module.isInteractive) return@intent

            when (module.id) {
                SummaryModuleId.IN_PROGRESS_COURSE -> {
                    val current = (state as? SummaryState.Success)?.inProgressCourse?.course ?: return@intent
                    emitCourseNavigation(course = current, fromOverlay = false)
                }

                SummaryModuleId.UPCOMING_EXAMS -> {
                    postSideEffect(SummarySideEffect.NavigateToOverlay(SummaryOverlayTarget.UPCOMING_EXAMS))
                }

                SummaryModuleId.TODAY_REMAINING -> {
                    postSideEffect(SummarySideEffect.NavigateToOverlay(SummaryOverlayTarget.TODAY_REMAINING))
                }

                SummaryModuleId.TOMORROW_COURSES -> {
                    postSideEffect(SummarySideEffect.NavigateToOverlay(SummaryOverlayTarget.TOMORROW_COURSES))
                }

                SummaryModuleId.TERM_PROGRESS -> Unit

                SummaryModuleId.UNREAD_NOTICES -> {
                    postSideEffect(SummarySideEffect.NavigateToOverlay(SummaryOverlayTarget.SYSTEM_NOTICE))
                }

                SummaryModuleId.COMPLETED_EXAMS -> {
                    postSideEffect(SummarySideEffect.NavigateToModule(EOAHomeModule.EXAM))
                }

                SummaryModuleId.EXPERIMENT_CLASSES -> {
                    postSideEffect(SummarySideEffect.NavigateToOverlay(SummaryOverlayTarget.EXPERIMENT_CLASSES))
                }

                SummaryModuleId.WEEKLY_LOAD -> {
                    postSideEffect(SummarySideEffect.NavigateToModule(EOAHomeModule.COURSE))
                }

                SummaryModuleId.SEMESTER_COURSES -> {
                    postSideEffect(SummarySideEffect.NavigateToCourseManage)
                }
            }
        }

    fun openOverlay(target: SummaryOverlayTarget) =
        intent("summary-open-overlay-${target.name.lowercase()}") {
            postSideEffect(SummarySideEffect.NavigateToOverlay(target))
        }

    fun redirectToCourse(course: TodayClass, fromOverlay: Boolean = false) = intent(
        when (course) {
            is TodayClass.Single -> "summary-course-click-${course.recordId}"
            is TodayClass.Conflict -> "summary-conflict-click-${course.date.first}"
        }
    ) {
        emitCourseNavigation(course = course, fromOverlay = fromOverlay)
    }

    fun redirectToExamCourse(courseId: Long) = intent("summary-exam-course-click-$courseId") {
        val recordId = withContext(Dispatchers.IO) {
            courseRecordDao.getByCourseId(courseId).firstOrNull()?.id
        }
        if (recordId == null) {
            postSideEffect(
                SummarySideEffect.Toast(
                    type = SnackBarType.Info,
                    message = "未找到该考试对应的课程记录",
                )
            )
            return@intent
        }
        postSideEffect(
            SummarySideEffect.NavigateToCourseInfo(
                CourseDetailRoute(recordId = recordId)
            )
        )
    }

    fun redirectToExamDetail(examId: Long) = intent("summary-exam-detail-$examId") {
        postSideEffect(SummarySideEffect.NavigateToExamDetail(examId))
    }

    fun redirectToModule(module: EOAHomeModule) =
        intent("summary-module-nav-${module.name.lowercase()}") {
            if (module == EOAHomeModule.SUMMARY) return@intent
            postSideEffect(SummarySideEffect.NavigateToModule(module))
        }

    fun redirectToCourseManage() = intent("summary-course-manage") {
        postSideEffect(SummarySideEffect.NavigateToCourseManage)
    }

    fun redirectToExportIcs() = intent("summary-export-ics") {
        postSideEffect(SummarySideEffect.NavigateToExportIcs)
    }

    fun redirectToExportCalendar() = intent("summary-export-calendar") {
        postSideEffect(SummarySideEffect.NavigateToExportCalendar)
    }

    fun redirectToExamStatistic() = intent("summary-exam-statistic") {
        val term = AppSyncMMKV.picker?.default?.asTerm()
        postSideEffect(
            SummarySideEffect.NavigateToExamStatistic(
                year = term?.xnm.orEmpty(),
                term = term?.xqm.orEmpty(),
            )
        )
    }

    fun redirectToSyncSettings() = intent("summary-sync-settings") {
        postSideEffect(SummarySideEffect.NavigateToSyncSettings)
    }

    fun redirectToQuickAction(action: SummaryQuickAction) =
        intent("summary-quick-action-${action.name.lowercase()}") {
            when (action) {
                SummaryQuickAction.COURSE_MANAGE -> {
                    postSideEffect(SummarySideEffect.NavigateToCourseManage)
                }

                SummaryQuickAction.EXPORT_ICS -> {
                    postSideEffect(SummarySideEffect.NavigateToExportIcs)
                }

                SummaryQuickAction.EXPORT_CALENDAR -> {
                    postSideEffect(SummarySideEffect.NavigateToExportCalendar)
                }

                SummaryQuickAction.EXAM_STATISTIC -> {
                    val term = AppSyncMMKV.picker?.default?.asTerm()
                    postSideEffect(
                        SummarySideEffect.NavigateToExamStatistic(
                            year = term?.xnm.orEmpty(),
                            term = term?.xqm.orEmpty(),
                        )
                    )
                }

                SummaryQuickAction.SECOND_CLASS -> {
                    postSideEffect(SummarySideEffect.NavigateToModule(EOAHomeModule.SECOND))
                }

                SummaryQuickAction.FITNESS -> {
                    postSideEffect(SummarySideEffect.NavigateToModule(EOAHomeModule.GYM))
                }

                SummaryQuickAction.LINKS -> {
                    postSideEffect(SummarySideEffect.NavigateToModule(EOAHomeModule.LINK))
                }

                SummaryQuickAction.SYNC_SETTINGS -> {
                    postSideEffect(SummarySideEffect.NavigateToSyncSettings)
                }
            }
        }

    private suspend fun Syntax<SummaryState, SummarySideEffect>.emitCourseNavigation(
        course: TodayClass,
        fromOverlay: Boolean,
    ) {
        when (course) {
            is TodayClass.Single -> {
                val route = if (fromOverlay) {
                    CourseDetailRoute(recordId = course.recordId)
                } else {
                    CourseDetailRoute(
                        recordId = course.recordId,
                        source = "summary",
                        startTime = course.date.first,
                        endTime = course.date.second,
                    )
                }
                postSideEffect(SummarySideEffect.NavigateToCourseInfo(route))
            }

            is TodayClass.Conflict -> {
                postSideEffect(
                    SummarySideEffect.NavigateToConflictInfo(
                        startTime = course.date.first,
                        endTime = course.date.second,
                    )
                )
            }
        }
    }
}

private data class ScheduleSnapshot(
    val records: List<CourseAndRecord>,
    val extendClasses: List<CourseExtendEntity>,
    val allCourses: List<CourseEntity>,
    val showHolidayCourse: Boolean,
    val showExperimentClass: Boolean,
)

private data class AcademicSnapshot(
    val examNotifications: List<CourseAndExamNotification>,
    val termExams: List<ExamEntity>,
    val unreadNotices: List<SystemNoticeEntity>,
    val isGraduateClient: Boolean,
)

private fun dayBoundaryFlow(timeZone: TimeZone): Flow<LocalDate> = flow {
    while (true) {
        val now = Clock.System.now()
        val today = now.toLocalDateTime(timeZone).date
        emit(today)
        val nextMidnight = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone)
        val waitDuration = (nextMidnight - now).coerceAtLeast(1.seconds)
        delay(waitDuration)
    }
}.distinctUntilChanged()

private fun minuteClockFlow(): Flow<Instant> = flow {
    while (true) {
        val now = Clock.System.now()
        emit(now)
        val millisIntoMinute = now.toEpochMilliseconds() % 60_000L
        val waitMillis = (60_000L - millisIntoMinute).coerceAtLeast(1_000L)
        delay(waitMillis)
    }
}

data class InProgressCourseHighlight(
    val course: TodayClass,
    val remainingMinutesToEnd: Int,
    val isDegree: Boolean,
    val isExam: Boolean,
) {
    val badges: List<String>
        get() = buildList(2) {
            if (isDegree) add("学位")
            if (isExam) add("考试")
        }
}

data class UpcomingExamItem(
    val id: String,
    val courseId: Long,
    val courseName: String,
    val examName: String,
    val displayTitle: String,
    val room: String,
    val isRetake: Boolean,
    val startTime: Instant,
    val endTime: Instant,
    val countdownText: String,
    val remainingMinutes: Int,
) {
    val isUrgent: Boolean get() = remainingMinutes <= 48 * 60
    val isWithinWeek: Boolean get() = remainingMinutes <= 7 * 24 * 60
}

data class SemesterCoursesSummary(
    val totalCount: Int,
    val totalCredits: Double,
    val degreeCourseCount: Int,
    val previewCourses: List<CourseEntity>,
)

data class TermMeta(
    val currentWeek: Int,
    val totalWeeks: Int,
    val progress: Float,
    val isHoliday: Boolean,
    val isBeforeTerm: Boolean,
    val daysToNextHoliday: Int?,
    val nextHolidayDate: LocalDate? = null,
)

enum class SummaryOverlayTarget {
    UPCOMING_EXAMS,
    TODAY_REMAINING,
    TOMORROW_COURSES,
    EXPERIMENT_CLASSES,
    SYSTEM_NOTICE,
}

enum class SummaryQuickAction {
    COURSE_MANAGE,
    EXPORT_ICS,
    EXPORT_CALENDAR,
    EXAM_STATISTIC,
    SECOND_CLASS,
    FITNESS,
    LINKS,
    SYNC_SETTINGS,
}

sealed interface SummaryState {
    data object Loading : SummaryState

    data class Success(
        val isGraduateClient: Boolean,
        val isHolidayMode: Boolean,
        val holidayMessage: String?,
        val carouselModules: List<RankedSummaryModule>,
        val bentoModules: List<RankedSummaryModule>,
        val inProgressCourse: InProgressCourseHighlight?,
        val todayRemainingPlan: List<TodayClass>,
        val todayTotalCount: Int,
        val tomorrowPlan: List<TodayClass>,
        val weeklyTotalCount: Int,
        val weeklyRemainingCount: Int,
        val semesterCoursesSummary: SemesterCoursesSummary,
        val termMeta: TermMeta,
        val extendClass: List<CourseExtendEntity>,
        val upcomingExams: List<UpcomingExamItem>,
        val recentExams: List<ExamEntity>,
        val unreadNoticeCount: Int,
        val latestUnreadNoticeTitle: String = "",
    ) : SummaryState

    data class Failed(val msg: String) : SummaryState
}

sealed interface SummarySideEffect {
    data class NavigateToCourseInfo(val route: CourseDetailRoute) : SummarySideEffect
    data class NavigateToConflictInfo(
        val startTime: LocalDateTime,
        val endTime: LocalDateTime,
    ) : SummarySideEffect

    data class NavigateToExamDetail(val examId: Long) : SummarySideEffect
    data class NavigateToExamStatistic(val year: String, val term: String) : SummarySideEffect
    data class NavigateToModule(val module: EOAHomeModule) : SummarySideEffect
    data class NavigateToOverlay(val target: SummaryOverlayTarget) : SummarySideEffect
    data object NavigateToCourseManage : SummarySideEffect
    data object NavigateToExportIcs : SummarySideEffect
    data object NavigateToExportCalendar : SummarySideEffect
    data object NavigateToSyncSettings : SummarySideEffect
    data class Toast(val type: SnackBarType, val message: String) : SummarySideEffect
}

fun summarizeSemesterCourses(courses: List<CourseEntity>): SemesterCoursesSummary {
    val degreeCourses = courses.filter { it.isDegreeRequired }
    val preview = (degreeCourses + courses.filterNot { it.isDegreeRequired }).take(2)
    return SemesterCoursesSummary(
        totalCount = courses.size,
        totalCredits = courses.sumOf { it.credits.toDouble() },
        degreeCourseCount = degreeCourses.size,
        previewCourses = preview,
    )
}

fun buildSummarySuccessState(
    now: Instant,
    timeZone: TimeZone,
    calendar: SchoolCalender,
    records: List<CourseAndRecord>,
    extendClasses: List<CourseExtendEntity>,
    allCourses: List<CourseEntity>,
    examNotifications: List<CourseAndExamNotification>,
    termExams: List<ExamEntity>,
    unreadNotices: List<SystemNoticeEntity>,
    showHolidayCourse: Boolean,
    showExperimentClass: Boolean,
    isGraduateClient: Boolean,
): SummaryState.Success {
    val localNow = now.toLocalDateTime(timeZone)
    val today = localNow.date
    val (isAfterEnd, isBeforeTerm, rawWeek) = calendar.calculateWeekNumber(today)
    val isHolidayMode = isAfterEnd || isBeforeTerm || rawWeek == -1
    val holidayMessage = when {
        isBeforeTerm -> "准备开学吧！"
        isAfterEnd -> "享受假期吧！"
        else -> null
    }

    val totalWeeks = calendar.count().coerceAtLeast(0)
    val totalDays = calendar.start.until(calendar.end, DateTimeUnit.DAY).toInt().coerceAtLeast(1)
    val elapsedDays = calendar.start.until(today, DateTimeUnit.DAY).toInt()
    val termProgress = when {
        isBeforeTerm -> 0f
        isAfterEnd -> 1f
        else -> (elapsedDays.toFloat() / totalDays.toFloat()).coerceIn(0f, 1f)
    }
    val nextHolidayDate = calendar.holidays.filter { it >= today }.minOrNull()
    val daysToNextHoliday = nextHolidayDate?.let { today.until(it, DateTimeUnit.DAY).toInt() }
    val termMeta = TermMeta(
        currentWeek = if (isHolidayMode) -1 else rawWeek,
        totalWeeks = totalWeeks,
        progress = termProgress,
        isHoliday = isHolidayMode,
        isBeforeTerm = isBeforeTerm,
        daysToNextHoliday = daysToNextHoliday,
        nextHolidayDate = nextHolidayDate,
    )

    val inProgressCourse: InProgressCourseHighlight?
    val todayRemainingPlan: List<TodayClass>
    val todayTotalCount: Int
    val tomorrowPlan: List<TodayClass>
    val weeklyTotalCount: Int
    val weeklyRemainingCount: Int
    val effectiveExtendClass: List<CourseExtendEntity>

    if (isHolidayMode) {
        inProgressCourse = null
        todayRemainingPlan = emptyList()
        todayTotalCount = 0
        tomorrowPlan = emptyList()
        weeklyTotalCount = 0
        weeklyRemainingCount = 0
        effectiveExtendClass = emptyList()
    } else {
        val todayStart = today.atTime(0, 0)
        val todayEnd = today.plus(1, DateTimeUnit.DAY).atTime(0, 0)
        val tomorrowStart = todayEnd
        val tomorrowEnd = today.plus(2, DateTimeUnit.DAY).atTime(0, 0)
        val weekStart = calendar.start.plus(rawWeek - 1, DateTimeUnit.WEEK).atTime(0, 0)
        val weekEnd = calendar.start.plus(rawWeek, DateTimeUnit.WEEK).atTime(0, 0)

        val todayTimeline = buildDayTimeline(
            records = records.filter { it.startTime < todayEnd && it.endTime > todayStart },
            holidays = calendar.holidays,
            showHolidayCourse = showHolidayCourse,
            now = now,
            timeZone = timeZone,
        )
        val activeCourse = todayTimeline.firstOrNull { item ->
            val start = item.date.first.toInstant(timeZone)
            val end = item.date.second.toInstant(timeZone)
            now >= start && now < end
        }
        inProgressCourse = activeCourse?.let { item ->
            InProgressCourseHighlight(
                course = item,
                remainingMinutesToEnd = computeRemainingMinutesToEnd(item.date.second, now, timeZone),
                isDegree = when (item) {
                    is TodayClass.Single -> item.isDegreeProgram
                    is TodayClass.Conflict -> item.data.any { it.isDegreeProgram }
                },
                isExam = when (item) {
                    is TodayClass.Single -> item.isExamine
                    is TodayClass.Conflict -> item.data.any { it.isExamine }
                },
            )
        }
        todayRemainingPlan = todayTimeline.filter { item ->
            item.date.first.toInstant(timeZone) > now
        }
        todayTotalCount = todayTimeline.size

        tomorrowPlan = buildDayTimeline(
            records = records.filter { it.startTime < tomorrowEnd && it.endTime > tomorrowStart },
            holidays = calendar.holidays,
            showHolidayCourse = showHolidayCourse,
            now = null,
            timeZone = timeZone,
        )

        val weeklyTimeline = buildDayTimeline(
            records = records.filter { it.startTime < weekEnd && it.endTime > weekStart },
            holidays = calendar.holidays,
            showHolidayCourse = showHolidayCourse,
            now = now,
            timeZone = timeZone,
        )
        weeklyTotalCount = weeklyTimeline.size
        weeklyRemainingCount = weeklyTimeline.count { it.date.second.toInstant(timeZone) > now }
        effectiveExtendClass = extendClasses
    }

    val upcomingExams = filterUpcomingExamsWithin30Days(examNotifications, now).map { item ->
        val baseTitle = item.course.name.ifBlank { item.notification.examName }
        val displayTitle = if (item.notification.isRetake && !baseTitle.contains("重修")) {
            "${baseTitle}（重修）"
        } else {
            baseTitle
        }
        val remainingMinutes = ((item.notification.startTime - now).inWholeMilliseconds.coerceAtLeast(0L) / 60_000L).toInt()
        UpcomingExamItem(
            id = item.notification.id,
            courseId = item.notification.courseId,
            courseName = item.course.name,
            examName = item.notification.examName,
            displayTitle = displayTitle,
            room = item.notification.room.ifBlank { "待定" },
            isRetake = item.notification.isRetake,
            startTime = item.notification.startTime,
            endTime = item.notification.endTime,
            countdownText = formatUpcomingExamCountdown(item.notification.startTime, now, timeZone),
            remainingMinutes = remainingMinutes,
        )
    }

    val sortedRecentExams = termExams.sortedByDescending { it.submitTime }
    val sevenDaysAgo = now - 7.days
    val recentWithin7d = sortedRecentExams.filter { it.submitTime.toInstant(timeZone) >= sevenDaysAgo }

    val unreadOnly = unreadNotices.filter { !it.isRead }.sortedByDescending { it.time }
    val unreadNoticeCount = unreadOnly.size
    val latestUnreadNoticeTitle = unreadOnly.firstOrNull()?.title.orEmpty()

    val semesterCoursesSummary = summarizeSemesterCourses(allCourses)

    val nextTodayClass = todayRemainingPlan.firstOrNull()
    val minutesToNextClass = nextTodayClass?.let { item ->
        val diffMillis = (item.date.first.toInstant(timeZone) - now).inWholeMilliseconds.coerceAtLeast(0L)
        ((diffMillis + 59_999L) / 60_000L).toInt()
    }
    val nextTodayClassHeadline = nextTodayClass?.let {
        "${formatTimeHm(it.date.first.time)} ${formatCourseFocusTitle(it)}"
    }.orEmpty()

    val firstTomorrowClass = tomorrowPlan.firstOrNull()
    val hasTomorrowEarlyClassBefore9 = firstTomorrowClass?.let {
        it.date.first.time < LocalTime(9, 0)
    } == true
    val firstTomorrowClassHeadline = firstTomorrowClass?.let {
        "${formatTimeHm(it.date.first.time)} ${formatCourseFocusTitle(it)}"
    }.orEmpty()

    val sortInput = SummaryModuleSortInput(
        hour = localNow.hour,
        isHoliday = isHolidayMode,
        isBeforeTerm = isBeforeTerm,
        showExperimentClass = showExperimentClass,
        hasInProgressCourse = inProgressCourse != null,
        inProgressHeadline = inProgressCourse?.let { formatCourseFocusTitle(it.course) }.orEmpty(),
        inProgressRemainingMinutes = inProgressCourse?.remainingMinutesToEnd ?: 0,
        inProgressBadges = inProgressCourse?.badges.orEmpty(),
        examCount30d = upcomingExams.size,
        nearestExamMinutes = upcomingExams.firstOrNull()?.remainingMinutes,
        nearestExamTitle = upcomingExams.firstOrNull()?.displayTitle.orEmpty(),
        todayTotalCount = todayTotalCount,
        todayRemainingCount = todayRemainingPlan.size,
        minutesToNextClass = minutesToNextClass,
        nextTodayClassHeadline = nextTodayClassHeadline,
        tomorrowCount = tomorrowPlan.size,
        hasTomorrowEarlyClassBefore9 = hasTomorrowEarlyClassBefore9,
        firstTomorrowClassHeadline = firstTomorrowClassHeadline,
        weekNumber = termMeta.currentWeek,
        totalWeeks = termMeta.totalWeeks,
        termProgressPercent = termMeta.progress,
        daysToNextHoliday = termMeta.daysToNextHoliday,
        unreadNoticeCount = unreadNoticeCount,
        latestUnreadNoticeTitle = latestUnreadNoticeTitle,
        termExamCount = sortedRecentExams.size,
        hasRecentGradeWithin7d = recentWithin7d.isNotEmpty(),
        hasFailedExam = recentWithin7d.any { it.status == ExamStatus.FAILED },
        latestExamName = sortedRecentExams.firstOrNull()?.name.orEmpty(),
        extendCount = effectiveExtendClass.size,
        firstExtendName = effectiveExtendClass.firstOrNull()?.name.orEmpty(),
        weekTotalCount = weeklyTotalCount,
        weekRemainingCount = weeklyRemainingCount,
        semesterCourseCount = semesterCoursesSummary.totalCount,
        semesterTotalCredits = semesterCoursesSummary.totalCredits,
    )

    val partition = partitionSummaryModules(
        input = sortInput,
        isGraduateClient = isGraduateClient,
    )

    return SummaryState.Success(
        isGraduateClient = isGraduateClient,
        isHolidayMode = isHolidayMode,
        holidayMessage = holidayMessage,
        carouselModules = partition.carouselModules,
        bentoModules = partition.bentoModules,
        inProgressCourse = inProgressCourse,
        todayRemainingPlan = todayRemainingPlan,
        todayTotalCount = todayTotalCount,
        tomorrowPlan = tomorrowPlan,
        weeklyTotalCount = weeklyTotalCount,
        weeklyRemainingCount = weeklyRemainingCount,
        semesterCoursesSummary = semesterCoursesSummary,
        termMeta = termMeta,
        extendClass = effectiveExtendClass,
        upcomingExams = upcomingExams,
        recentExams = sortedRecentExams,
        unreadNoticeCount = unreadNoticeCount,
        latestUnreadNoticeTitle = latestUnreadNoticeTitle,
    )
}

package top.kagg886.eoa.pages.main.home.course.detail

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import top.kagg886.eoa.util.BaseViewModel
import kotlinx.datetime.*
import org.orbitmvi.orbit.syntax.Syntax
import top.kagg886.backend.config.AppSyncMMKV
import top.kagg886.backend.database.AppDatabase
import top.kagg886.backend.database.dao.CourseAndRecord
import top.kagg886.eoa.pages.main.MainRouteViewState
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

class CourseDetailViewModel(
    private val recordId: Long,
    private val syncState: MainRouteViewState,
    database: AppDatabase,
    private val showHolidayCourseFlow: MutableStateFlow<Boolean>,
) : BaseViewModel<CourseDetailState, CourseDetailSideEffect>(
    name = "CourseDetailViewModel",
    initial = CourseDetailState.Loading
) {
    private val courseRecordDao = database.courseRecordDao()
    private val courseDao = database.courseDao()
    private val examNotificationDao = database.examNotificationDao()

    override suspend fun Syntax<CourseDetailState, CourseDetailSideEffect>.init() {
        if (syncState is MainRouteViewState.SyncFailed) {
            // 非首次同步则展示脏数据
            if (syncState.haveDirtyData) {
                setDataUnsafe()
                return
            }
            // 否则提示同步失败
            reduce {
                CourseDetailState.Failed(syncState.message)
            }
            return
        }

        // 正在同步则展示加载中
        if (syncState is MainRouteViewState.SyncProcess) {
            // 如果有脏数据则展示
            if (syncState.haveDirtyData) {
                setDataUnsafe()
                return
            }
            // 否则展示加载中
            reduce {
                CourseDetailState.Loading
            }
            return
        }

        // 同步成功则展示数据
        if (syncState is MainRouteViewState.SyncSuccess) {
            setDataUnsafe()
            return
        }
    }


    fun setDataUnsafe() = intent {
        //因为配置了删除课程时级联删除记录，所以我们无需过滤xnm和xqm。
        val calendar = AppSyncMMKV.calender!!
        //获取课程实体
        //可能会出现用户停留在旧课程页面但新同步已经完成，此时不能再用路由的id。因此需要回退router。
        val record = courseRecordDao.getById(recordId) ?: run {
            postSideEffect(CourseDetailSideEffect.ShowToast("课程数据已更新，请重新进入此页面"))
            delay(3.seconds)
            postSideEffect(CourseDetailSideEffect.NavigateBack)
            return@intent
        }
        val course = record.courseId?.let { courseDao.getById(it) } ?: run {
            postSideEffect(CourseDetailSideEffect.ShowToast("课程数据已更新，请重新进入此页面"))
            delay(3.seconds)
            postSideEffect(CourseDetailSideEffect.NavigateBack)
            return@intent
        }

        combine(
            courseRecordDao.getByCourseIdFlow(course.id!!).flowOn(Dispatchers.IO),
            examNotificationDao.getByCourseIdFlow(course.id!!).flowOn(Dispatchers.IO),
            showHolidayCourseFlow,
        ) { plans, notifications, showHolidayCourse ->
            Triple(plans, notifications, showHolidayCourse)
        }.collect { [plans, notifications, showHolidayCourse] ->
            //获取该课程在本学期的进度
            val progress = with(plans.indexOfFirst { it.id == recordId }) {
                when {
                    this == -1 -> null
                    this == plans.size - 1 -> 1f
                    else -> this / (plans.size - 1f)
                }
            }
            val timeZone = TimeZone.currentSystemDefault()
            val now = Clock.System.now()
            val current = now.toLocalDateTime(timeZone)
            val end = minOf(
                calendar.end.atStartOfDayIn(timeZone) + 1.days,
                (now + 30.days).toLocalDateTime(timeZone).date.atStartOfDayIn(timeZone),
            )
            val upcomingNotifications = notifications
                .filter { it.startTime > now && it.endTime < end }
                .mapNotNull { notification ->
                    val examTimeText = formatExamNotificationTime(
                        startTime = notification.startTime,
                        now = now,
                        timeZone = timeZone,
                    ) ?: return@mapNotNull null

                    ExamNotificationItemBean(
                        id = notification.id,
                        courseName = course.name,
                        room = notification.room.ifBlank { "待定" },
                        examTimeText = examTimeText,
                    )
                }
            reduce {
                val base = CourseAndRecord(course, record)
                CourseDetailState.Success(
                    entity = base,
                    records = plans
                        //过滤法定节假日当天的所有课程
                        .filter { (it.startTime.date !in calendar.holidays) || showHolidayCourse }
                        .map {
                            val now = CourseAndRecord(course, it)
                            CourseRecordAndProgress(
                                id = now.recordId!!,
                                courseId = now.courseId!!,
                                isUserAdded = now.isRecordUserAdded,
                                progressStatus = when {
                                    current < now.startTime -> CourseRecordAndProgress.ProgressStatus.NotStarted
                                    current > now.endTime -> CourseRecordAndProgress.ProgressStatus.Completed
                                    else -> CourseRecordAndProgress.ProgressStatus.InProgress
                                },
                                start = now.startTime,
                                end = now.endTime,
                                classroomName = now.classroomName,
                                teacherName = now.teacherName,
                                hasClassroomChanges = now.classroomName != base.classroomName,
                                hasTeacherChanges = now.teacherName != base.teacherName,
                            )
                        },
                    notifications = upcomingNotifications,
                    progress = progress,
                )
            }
        }
    }
}

sealed interface CourseDetailState {
    data class Success(
        val entity: CourseAndRecord,
        val records: List<CourseRecordAndProgress>,
        val notifications: List<ExamNotificationItemBean>,
        val progress: Float?,
    ) : CourseDetailState

    data class Failed(val msg: String) : CourseDetailState
    data object Loading : CourseDetailState
}

sealed interface CourseDetailSideEffect {
    data class ShowToast(val message: String) : CourseDetailSideEffect
    data object NavigateBack : CourseDetailSideEffect
}

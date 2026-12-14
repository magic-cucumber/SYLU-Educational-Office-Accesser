package top.kagg886.eoa.pages.main.home.exam.detail

import kotlinx.coroutines.delay
import top.kagg886.eoa.util.BaseViewModel
import top.kagg886.eoa.util.intent
import org.orbitmvi.orbit.syntax.Syntax
import top.kagg886.backend.config.AppSyncMMKV
import top.kagg886.backend.database.AppDatabase
import top.kagg886.backend.database.dao.ExamEntity
import top.kagg886.eoa.pages.main.MainRouteViewState
import kotlin.time.Duration.Companion.seconds

class ExamDetailViewModel(
    private val recordId: Long,
    private val syncState: MainRouteViewState,
    database: AppDatabase
) : BaseViewModel<ExamDetailState, ExamDetailSideEffect>(
    name = "ExamDetailViewModel",
    initial = ExamDetailState.Loading
) {
    private val examDao = database.examDao()


    override suspend fun Syntax<ExamDetailState, ExamDetailSideEffect>.init() {
        if (syncState is MainRouteViewState.SyncFailed) {
            // 非首次同步则展示脏数据
            if (syncState.haveDirtyData) {
                setDataUnsafe().join()
                return
            }
            // 否则提示同步失败
            reduce {
                ExamDetailState.Failed(syncState.message)
            }
            return
        }

        // 正在同步则展示加载中
        if (syncState is MainRouteViewState.SyncProcess) {
            // 如果有脏数据则展示
            if (syncState.haveDirtyData) {
                setDataUnsafe().join()
                return
            }
            // 否则展示加载中
            reduce {
                ExamDetailState.Loading
            }
            return
        }

        // 同步成功则展示数据
        if (syncState is MainRouteViewState.SyncSuccess) {
            setDataUnsafe().join()
            return
        }
    }

    fun setDataUnsafe() = intent {
        // 可能会出现用户停留在旧考试页面但新同步已经完成，此时不能再用路由的id。因此需要回退router。
        val exam = examDao.getById(recordId) ?: run {
            postSideEffect(ExamDetailSideEffect.ShowToast("考试数据已更新，请重新进入此页面"))
            delay(3.seconds)
            postSideEffect(ExamDetailSideEffect.NavigateBack)
            return@intent
        }

        val terms = AppSyncMMKV.picker!!.list
        val timeline = examDao.getTimeLineByCourseId(exam.courseID)?.map { timeLine ->
            timeLine.copy(
                year = terms.first { it.asTerm().xnm == timeLine.year }.asDisplay().xnm,
                semester = terms.first { it.asTerm().xqm == timeLine.semester }.asDisplay().xqm,
            )
        }

        if (timeline == null) {
            postSideEffect(ExamDetailSideEffect.ShowToast("考试数据已更新，请重新进入此页面"))
            delay(3.seconds)
            postSideEffect(ExamDetailSideEffect.NavigateBack)
            return@intent
        }

        val currentExam = timeline.firstOrNull { it.id == recordId } ?: run {
            postSideEffect(ExamDetailSideEffect.ShowToast("考试数据已更新，请重新进入此页面"))
            delay(3.seconds)
            postSideEffect(ExamDetailSideEffect.NavigateBack)
            return@intent
        }

        reduce {
            ExamDetailState.Success(
                records = currentExam,
                timeline = timeline
            )
        }
    }

    fun navigateToExamDetailRoute(entity: ExamEntity) = intent("exam-timeline-click-${entity.id}") {
        runOn<ExamDetailState.Success> {
            if (entity.id == state.records.id) {
                postSideEffect(ExamDetailSideEffect.ShowToast("当前页面为此考试历程，无需跳转。"))
                return@runOn
            }
            postSideEffect(ExamDetailSideEffect.NavigateToExamDetailRoute(entity.id!!))
        }
    }

}


sealed interface ExamDetailState {
    data class Success(
        val records: ExamEntity,
        val timeline: List<ExamEntity>
    ) : ExamDetailState

    data class Failed(val msg: String) : ExamDetailState
    data object Loading : ExamDetailState
}

sealed interface ExamDetailSideEffect {
    data class ShowToast(val message: String) : ExamDetailSideEffect
    data object NavigateBack : ExamDetailSideEffect
    data class NavigateToExamDetailRoute(val id: Long) : ExamDetailSideEffect
}

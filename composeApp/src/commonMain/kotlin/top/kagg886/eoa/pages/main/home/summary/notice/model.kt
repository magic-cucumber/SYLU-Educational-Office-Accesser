package top.kagg886.eoa.pages.main.home.summary.notice

import androidx.compose.runtime.snapshots.SnapshotStateSet
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import top.kagg886.eoa.util.BaseViewModel
import top.kagg886.eoa.util.intent
import org.orbitmvi.orbit.syntax.Syntax
import org.orbitmvi.orbit.annotation.OrbitExperimental
import top.kagg886.backend.config.AppLoginPropertiesMMKV
import top.kagg886.backend.database.AppDatabase
import top.kagg886.backend.database.dao.SystemNoticeEntity
import top.kagg886.eoa.pages.main.MainRouteViewState
import top.kagg886.eoa.util.SnackBarType
import top.kagg886.sylu_eoa.api.v2.InvalidCredentialsException
import kotlin.time.Duration.Companion.seconds

class SystemNoticeModel(
    private val syncState: MainRouteViewState,
    database: AppDatabase
) : BaseViewModel<SystemNoticeState, SystemNoticeSideEffect>(name = "SystemNoticeModel", initial = SystemNoticeState.Loading) {
    private val noticeDao = database.noticeDao()
    private val includeAllFlow = MutableStateFlow(false)
    private var observeJob: Job? = null

    override suspend fun Syntax<SystemNoticeState, SystemNoticeSideEffect>.init() {
        if (syncState is MainRouteViewState.SyncFailed) {
            // 非首次同步则展示脏数据
            if (syncState.haveDirtyData) {
                observeNotices()
                return
            }
            // 否则提示同步失败
            reduce {
                SystemNoticeState.Failed(syncState.message, false)
            }
            return
        }

        // 正在同步则展示加载中
        if (syncState is MainRouteViewState.SyncProcess) {
            // 如果有脏数据则展示
            if (syncState.haveDirtyData) {
                observeNotices()
                return
            }
            // 否则展示加载中
            reduce {
                SystemNoticeState.Loading
            }
            return
        }

        // 同步成功则展示数据
        if (syncState is MainRouteViewState.SyncSuccess) {
            observeNotices()
            return
        }

        // 空状态时直接设置数据
        if (syncState is MainRouteViewState.Empty) {
            observeNotices()
            return
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeNotices() {
        observeJob?.cancel()
        observeJob = intent("notice-observe") {
            includeAllFlow
                .flatMapLatest { includeAll ->
                    noticeDao.allFlow(includeAll).map { includeAll to it }
                }
                .collect { (includeAll, notices) ->
                    if (notices.isEmpty()) {
                        reduce {
                            SystemNoticeState.FailedButSuccess(
                                msg = "暂无系统通知",
                                includeAll = includeAll
                            )
                        }
                        return@collect
                    }

                    reduce {
                        val prevExpandedIds = (state as? SystemNoticeState.Success)
                            ?.expandableNotices
                            ?.mapTo(mutableSetOf()) { it.id }
                            .orEmpty()
                        val preservedExpanded = SnapshotStateSet<SystemNoticeEntity>().apply {
                            notices.filter { it.id in prevExpandedIds }.forEach { add(it) }
                        }
                        SystemNoticeState.Success(
                            notices = notices,
                            expandableNotices = preservedExpanded,
                            includeAll = includeAll
                        )
                    }
                }
        }
    }

    @OptIn(OrbitExperimental::class)
    fun toggleIncludeAll() = intent("notice-toggle-include-all") {
        runOn<SystemNoticeState.HaveIncludeAllSettings> {
            val next = !state.includeAll
            if (state is SystemNoticeState.Failed) {
                reduce {
                    (state as? SystemNoticeState.Failed)?.copy(includeAll = next) ?: state
                }
            } else {
                includeAllFlow.value = next
                if (observeJob?.isActive != true) {
                    observeNotices()
                }
            }
        }
    }

    @OptIn(OrbitExperimental::class)
    fun toggleExpand(data: SystemNoticeEntity, isExpand: Boolean) = intent("notice-${if (isExpand) "expand" else "collapse"}-${data.id}") {
        runOn<SystemNoticeState.Success> {
            val expand = state.expandableNotices as SnapshotStateSet
            if (isExpand) {
                expand.add(data)
            } else {
                expand.remove(data)
            }
        }
    }


    @OptIn(OrbitExperimental::class)
    fun markAsRead(noticeId: SystemNoticeEntity) = intent("notice-mark-read-${noticeId.id}") {
        runOn<SystemNoticeState.Success> {
            val success = try {
                AppLoginPropertiesMMKV.client.markNoticeReadable(noticeId.id)
            } catch (e: Exception) {
                if (e is InvalidCredentialsException) {
                    postSideEffect(
                        SystemNoticeSideEffect.Toast(
                            type = SnackBarType.Error,
                            message = "登录已失效，请重新登录"
                        )
                    )
                    delay(3.seconds)
                    postSideEffect(SystemNoticeSideEffect.NavigateToLogin)
                    return@runOn
                }
                logger.e("标记通知失败: ${e.message}", e)
                postSideEffect(
                    SystemNoticeSideEffect.Toast(
                        type = SnackBarType.Error,
                        message = "标记通知失败，请检查日志"
                    )
                )
                false
            }
            if (!success) {
                postSideEffect(
                    SystemNoticeSideEffect.Toast(
                        type = SnackBarType.Warning,
                        message = "由于未知原因，标记通知失败"
                    )
                )
                return@runOn
            }
            noticeDao.markAsRead(noticeId.id)

            reduce {
                state.copy(
                    notices = state.notices.map { if (it.id == noticeId.id) it.copy(isRead = true) else it }
                )
            }

            postSideEffect(
                SystemNoticeSideEffect.Toast(
                    type = SnackBarType.Info,
                    message = "已标记为已读"
                )
            )
        }
    }
}

sealed interface SystemNoticeState {
    /**
     * 初始状态
     */
    data object Loading : SystemNoticeState

    sealed interface HaveIncludeAllSettings : SystemNoticeState {
        val includeAll: Boolean
    }

    /**
     * 同步成功
     */
    data class Success(
        val notices: List<SystemNoticeEntity>,
        val expandableNotices: Set<SystemNoticeEntity>,
        override val includeAll: Boolean,
    ) : SystemNoticeState, HaveIncludeAllSettings

    /**
     * 同步失败
     */
    data class Failed(
        val msg: String,
        override val includeAll: Boolean,
    ) : SystemNoticeState, HaveIncludeAllSettings

    /**
     * 同步成功，但是有情况导致无法显示通知
     * 例如暂无通知
     */
    data class FailedButSuccess(
        val msg: String,
        override val includeAll: Boolean,
    ) : SystemNoticeState, HaveIncludeAllSettings
}

sealed interface SystemNoticeSideEffect {
    data object NavigateToLogin : SystemNoticeSideEffect

    data class Toast(
        val type: SnackBarType,
        val message: String,
    ) : SystemNoticeSideEffect
}

package top.kagg886.eoa.pages.main.settings.feedback

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import okio.Path
import org.orbitmvi.orbit.syntax.Syntax
import top.kagg886.backend.config.AppSyncMMKV
import top.kagg886.crashreporter.client.CrashReporterSession
import top.kagg886.sensitive.CrashReporterPrivacyTransformer
import top.kagg886.eoa.util.BaseViewModel
import top.kagg886.eoa.util.SnackBarType
import top.kagg886.eoa.util.intent
import top.kagg886.report.util.openReportSession
import top.kagg886.report.util.withReportFolder
import kotlin.time.Duration.Companion.seconds

class FeedbackModel : BaseViewModel<FeedbackState, FeedbackSideEffect>(
    name = "FeedbackModel",
    initial = FeedbackState.Loading
) {
    override suspend fun Syntax<FeedbackState, FeedbackSideEffect>.init() {
        val profile = AppSyncMMKV.profile
        if (profile == null) {
            closeWithError("请等待同步成功后再使用。")
            return
        }
        try {
            val session = openReportSession(profile.avatar)
            addCloseable(session)
            reduce { FeedbackState.Success(session = session) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.e("初始化反馈服务失败", e)
            closeWithError("无法连接反馈服务，请稍后重试")
        }
    }

    private suspend fun Syntax<FeedbackState, FeedbackSideEffect>.closeWithError(message: String) {
        postSideEffect(FeedbackSideEffect.Toast(SnackBarType.Error, message))
        delay(3.seconds)
        postSideEffect(FeedbackSideEffect.Close)
    }

    fun toggleCollectFile() = intent("feedback-toggle-collect-file") {
        runOn<FeedbackState.Success> {
            if (state.isSubmitting) return@runOn
            reduce { state.copy(collectFile = !state.collectFile) }
        }
    }

    fun submit(message: String) = intent("feedback-submit") {
        runOn<FeedbackState.Success> {
            if (state.isSubmitting) return@runOn
            if (message.isBlank()) {
                postSideEffect(
                    FeedbackSideEffect.Toast(
                        SnackBarType.Warning,
                        "反馈内容不能为空"
                    )
                )
                return@runOn
            }

            reduce { state.copy(isSubmitting = true) }

            val message = CrashReporterPrivacyTransformer.transfer(message)
            val func: suspend (String, Path?) -> String = suspend { message, path ->
                state.session.feedback(message, folder = path).await()
            }

            try {
                val url =
                    if (state.collectFile) withReportFolder("用户反馈:\n$message") { func(message, it) } else func(
                        message,
                        null,
                    )
                postSideEffect(
                    FeedbackSideEffect.Toast(
                        SnackBarType.Success,
                        "反馈已提交，请收藏即将打开的链接。"
                    )
                )
                delay(3.seconds)
                postSideEffect(FeedbackSideEffect.OpenUrl(url))
                postSideEffect(FeedbackSideEffect.Close)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.e("提交反馈失败: ${e.message}", e)
                postSideEffect(
                    FeedbackSideEffect.Toast(
                        SnackBarType.Error,
                        e.message ?: "提交反馈失败，请稍后重试"
                    )
                )
            } finally {
                reduce {
                    state.copy(isSubmitting = false)
                }
            }
        }
    }
}

sealed interface FeedbackState {
    data object Loading : FeedbackState
    data class Success(val collectFile: Boolean = true, val isSubmitting: Boolean = false, val session: CrashReporterSession) : FeedbackState
}

sealed interface FeedbackSideEffect {
    data class Toast(val type: SnackBarType, val message: String) : FeedbackSideEffect
    data class OpenUrl(val url: String) : FeedbackSideEffect
    data object Close : FeedbackSideEffect
}

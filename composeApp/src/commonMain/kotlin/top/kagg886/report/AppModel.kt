package top.kagg886.report

import androidx.lifecycle.ViewModel
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import org.orbitmvi.orbit.OrbitContainer
import org.orbitmvi.orbit.OrbitContainerHost
import org.orbitmvi.orbit.viewmodel.orbitContainer
import top.kagg886.backend.config.AppInitializeMMKV
import top.kagg886.backend.config.AppSettingsMMKV
import top.kagg886.backend.config.AppSyncMMKV
import top.kagg886.sensitive.CrashReporterPrivacyTransformer
import top.kagg886.report.util.openReportSession
import top.kagg886.report.util.withReportFolder
import top.kagg886.crashreporter.client.CrashReporterActionProgress as Progress

class AppModel(private val crash: String) : ViewModel(),
    OrbitContainerHost<AppModelState, AppModelState, Unit> {
    private val logger = Logger.withTag("CrashAppModel")

    override val container: OrbitContainer<AppModelState, AppModelState, Unit> =
        orbitContainer(AppModelState.Initializing) {
            CrashReporterPrivacyTransformer.init(AppInitializeMMKV.sensitives)
            val handle = CrashReporterPrivacyTransformer.addSensitiveWordsChangeListener {
                AppInitializeMMKV.sensitives = it
            }
            addCloseable(object : AutoCloseable {
                override fun close() {
                    CrashReporterPrivacyTransformer.removeSensitiveWordsChangeListener(handle)
                }
            })


            val profile = AppSyncMMKV.profile
            if (profile == null || !AppSettingsMMKV.enableCrashReport) {
                reduce { AppModelState.CrashManually }
                return@orbitContainer
            }

            val progress = MutableStateFlow<Float?>(null)
            val label = MutableStateFlow("正在连接服务...")
            val success = MutableStateFlow(false)
            reduce { AppModelState.CrashAutoUpload(progress, label, success) }

            try {
                openReportSession(profile.avatar).use { session ->
                    label.value = "正在收集问题信息..."
                    withReportFolder(crash) { folder ->
                        val task = session.upload(folder)
                        task.collect { step ->
                            label.value = when (step) {
                                Progress.Pending -> "正在准备报告..."
                                Progress.Compressing -> "正在压缩报告..."
                                Progress.Encrypting -> "正在加密报告..."
                                Progress.RequestingToken -> "正在申请上传凭证..."
                                Progress.Submitting, is Progress.Uploading -> "正在提交问题信息..."
                                Progress.Completed, is Progress.Failed -> return@collect
                            }
                            if (step is Progress.Uploading) {
                                progress.value = step.total?.takeIf { it > 0 }?.let {
                                    (step.sent.toFloat() / it).coerceIn(0f, 1f)
                                }
                            }
                        }
                        task.await()
                    }
                }
                label.value = "问题信息已提交，请重新启动应用。"
                success.value = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.e("自动上报失败", e)
                reduce { AppModelState.CrashManually }
            }
        }
}

sealed interface AppModelState {
    data object Initializing : AppModelState
    data object CrashManually : AppModelState
    data class CrashAutoUpload(
        val progress: MutableStateFlow<Float?>,
        val label: MutableStateFlow<String>,
        val success: MutableStateFlow<Boolean>
    ) : AppModelState
}

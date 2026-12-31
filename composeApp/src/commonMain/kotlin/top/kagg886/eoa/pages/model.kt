package top.kagg886.eoa.pages

import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import co.touchlab.kermit.Severity
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.encodeURLParameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import org.orbitmvi.orbit.syntax.Syntax
import top.kagg886.backend.config.AppGymMMKV
import top.kagg886.backend.config.AppInitializeMMKV
import top.kagg886.backend.config.AppLoginPropertiesMMKV
import top.kagg886.backend.config.AppSecondClassMMKV
import top.kagg886.backend.config.AppSettingsMMKV
import top.kagg886.backend.config.AppSettingsMMKVType
import top.kagg886.backend.config.AppSyncMMKV
import top.kagg886.backend.database.AppDatabase
import top.kagg886.backend.database.dao.AppLog
import top.kagg886.sensitive.CrashReporterPrivacyTransformer
import top.kagg886.eoa.LocalDatabase
import top.kagg886.eoa.LocalGlobalViewModelStoreOwner
import top.kagg886.eoa.config.BuildConfig
import top.kagg886.eoa.pages.main.home.EOAHomeModule
import top.kagg886.eoa.pages.update.detail.UpdateInfo
import top.kagg886.eoa.util.BaseViewModel
import top.kagg886.eoa.util.SnackBarType
import top.kagg886.eoa.util.intent
import top.kagg886.util.asKtorLogger
import top.kagg886.util.http.HttpClient
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

@Composable
fun rootViewModel(): RootViewModel {
    val scope = LocalGlobalViewModelStoreOwner.current
    val db = LocalDatabase.current
    return viewModel(scope) {
        RootViewModel(db)
    }
}

class RootViewModel(private val database: AppDatabase) :
    BaseViewModel<RootState, RootEffect>(name = "RootViewModel", initial = RootState()) {
    private val client = HttpClient {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                }
            )

            json(
                Json {
                    ignoreUnknownKeys = true
                },
                contentType = ContentType.Text.Plain
            )
        }

        install(Logging) {
            logger = this@RootViewModel.logger.asKtorLogger
            level = LogLevel.ALL
        }


        install(HttpTimeout) {
            requestTimeoutMillis = 10.seconds.inWholeMilliseconds
        }
    }

    override fun onCleared() {
        super.onCleared()
        client.close()
    }

    val appLogDao = database.appLogDao()

    override suspend fun Syntax<RootState, RootEffect>.init() {
        CrashReporterPrivacyTransformer.init(AppInitializeMMKV.sensitives)
        val handle = CrashReporterPrivacyTransformer.addSensitiveWordsChangeListener {
            AppInitializeMMKV.sensitives = it
            intent {
                state.sensitive.emit(it.values.flatten().distinct().sorted())
            }
        }
        addCloseable(object : AutoCloseable {
            override fun close() {
                CrashReporterPrivacyTransformer.removeSensitiveWordsChangeListener(handle)
            }
        })

        AppLoginPropertiesMMKV.username.takeIf { it.isNotEmpty() }?.let {
            CrashReporterPrivacyTransformer.addSensitiveWords(it, "account:login:bootstrap")
        }
        AppLoginPropertiesMMKV.password.takeIf { it.isNotEmpty() }?.let {
            CrashReporterPrivacyTransformer.addSensitiveWords(it, "account:login:bootstrap")
        }

        AppSyncMMKV.profile?.let { profile ->
            profile.name.takeIf { it.isNotEmpty() }?.let {
                CrashReporterPrivacyTransformer.addSensitiveWords(it, "account:profile:bootstrap")
            }
            profile.id.takeIf { it.isNotEmpty() }?.let {
                CrashReporterPrivacyTransformer.addSensitiveWords(it, "account:profile:bootstrap")
            }
            profile.phone.takeIf { it.isNotEmpty() }?.let {
                CrashReporterPrivacyTransformer.addSensitiveWords(it, "account:profile:bootstrap")
            }
            profile.email.takeIf { it.isNotEmpty() }?.let {
                CrashReporterPrivacyTransformer.addSensitiveWords(it, "account:profile:bootstrap")
            }
        }

        AppSecondClassMMKV.vpnPassword.takeIf { it.isNotEmpty() }?.let {
            CrashReporterPrivacyTransformer.addSensitiveWords(it, "account:second-class:bootstrap")
        }
        AppSecondClassMMKV.twPassword.takeIf { it.isNotEmpty() }?.let { twPassword ->
            CrashReporterPrivacyTransformer.addSensitiveWords(twPassword, "account:second-class:bootstrap")
            CrashReporterPrivacyTransformer.addSensitiveWords(
                twPassword.encodeURLParameter(),
                "account:second-class:bootstrap"
            )
        }

        AppGymMMKV.password.takeIf { it.isNotEmpty() }?.let { password ->
            CrashReporterPrivacyTransformer.addSensitiveWords(password, "account:gym:bootstrap")
            CrashReporterPrivacyTransformer.addSensitiveWords(
                password.encodeUtf8().md5().hex(),
                "account:gym:bootstrap"
            )
        }

        database.llmProviderDao().all().forEach { provider ->
            val source = "llm:provider:${provider.uuid}"
            provider.modelKey.takeIf { it.isNotEmpty() }?.let {
                CrashReporterPrivacyTransformer.addSensitiveWords(it, source)
            }
            provider.baseUrl.takeIf { it.isNotEmpty() }?.let {
                CrashReporterPrivacyTransformer.addSensitiveWords(it, source)
            }
        }

        val currentVersion = "${BuildConfig.APP_VERSION_NAME}:${BuildConfig.APP_VERSION_CODE}"
        if (currentVersion != AppInitializeMMKV.currentVersion) {
            appLogDao.clear()
            logger.i("版本不一致，清空log。")
            AppInitializeMMKV.currentVersion = currentVersion
        } else {
            val count = appLogDao.clear((Clock.System.now() - 1.days).toEpochMilliseconds())
            logger.i("清理了 $count 条数据。")
        }

        viewModelScope.launch {
            state.theme.collect {
                AppSettingsMMKV.theme = it
            }
        }

        viewModelScope.launch {
            state.showHolidayCourse.collect {
                AppSettingsMMKV.showHolidayCourse = it
            }
        }

        viewModelScope.launch {
            state.module
                .combine(AppLoginPropertiesMMKV.clientIdFlow) { module, id -> module to id }
                .collect { (it, clientId) ->
                    fun List<EOAHomeModule>.minusIllegalModule() = minus(
                        when (clientId) {
                            "top.kagg886.sylu_eoa.api.graduate.EOAGraduateClientProvider" -> setOf(
                                EOAHomeModule.GPA, EOAHomeModule.SECOND, EOAHomeModule.EXAM, EOAHomeModule.GYM,
                            )

                            else -> setOf()
                        }
                    )

                    state.allowModule.emit(EOAHomeModule.entries.minusIllegalModule())

                    val changed = it.minusIllegalModule()
                    if (changed != it) {
                        state.module.emit(changed)
                        return@collect
                    }
                    AppSettingsMMKV.homeModule = it
                }
        }

        viewModelScope.launch {
            state.color.collect {
                AppSettingsMMKV.color = it.toArgb()
            }
        }

        viewModelScope.launch {
            state.systemWidgetRadius.collect {
                AppSettingsMMKV.systemWidgetRadius = it
            }
        }

        viewModelScope.launch {
            state.showExperimentClass.collect {
                AppSettingsMMKV.showExperimentClass = it
            }
        }

        viewModelScope.launch {
            state.hideWeekendCourse.collect {
                AppSettingsMMKV.hideWeekendCourse = it
            }
        }

        viewModelScope.launch {
            state.showAllSummaryCards.collect {
                AppSettingsMMKV.showAllSummaryCards = it
            }
        }

        viewModelScope.launch {
            state.enableCrashReport.collect {
                AppSettingsMMKV.enableCrashReport = it
            }
        }

        viewModelScope.launch {
            state.enableAI.collect {
                AppSettingsMMKV.enableAI = it
            }
        }

        viewModelScope.launch {
            state.syncDuration.collect {
                AppSettingsMMKV.syncDuration = it
            }
        }

        viewModelScope.launch {
            state.animationSpeed.collect {
                AppSettingsMMKV.animationSpeed = it
            }
        }

        viewModelScope.launch {
            AppInitializeMMKV.initializeFlow.collect {
                if (!it) {
                    return@collect
                }
                checkUpdate()
                checkAnnouncement()
            }
        }

    }
    fun postNewColorSetting(color: Color) = intent("setting-update-theme-color") {
        state.color.value = color
    }

    fun postShowHolidayCourse(bool: Boolean) = intent("setting-show-holiday-course-$bool") {
        state.showHolidayCourse.value = bool
    }

    fun postNewThemeSetting(theme: AppSettingsMMKVType.AppTheme) = intent("setting-theme-${theme.name.lowercase()}") {
        state.theme.value = theme
    }

    fun postEOAModuleSetting(module: List<EOAHomeModule>) =
        intent("setting-home-modules-${module.joinToString("-") { it.name.lowercase() }}") {
            state.module.value = module
        }

    fun postSyncTimeSetting(time: Duration) = intent {
        state.syncDuration.value = time
    }

    fun postSystemWidgetRadiusSetting(enabled: Boolean) = intent("setting-widget-radius-$enabled") {
        state.systemWidgetRadius.value = enabled
    }

    fun postShowExperimentClassSetting(enabled: Boolean) = intent("setting-show-experiment-class-$enabled") {
        state.showExperimentClass.value = enabled
    }

    fun postHideWeekendCourseSetting(enabled: Boolean) = intent("setting-hide-weekend-course-$enabled") {
        state.hideWeekendCourse.value = enabled
    }

    fun postShowAllSummaryCards(enabled: Boolean) = intent("setting-show-all-summary-cards-$enabled") {
        state.showAllSummaryCards.value = enabled
    }

    fun postEnableCrashReportSetting(enabled: Boolean) = intent("setting-enable-crash-report-$enabled") {
        state.enableCrashReport.value = enabled
    }

    fun postEnableAISetting(enabled: Boolean) = intent("setting-enable-ai-$enabled") {
        state.enableAI.value = enabled
    }

    fun postAnimationSpeed(speed: Float) = intent {
        state.animationSpeed.value = speed
    }

    fun log(severity: Severity, tag: String, message: String, throwable: Throwable?) = intent {
        appLogDao.insert(
            AppLog(
                tag = tag,
                level = severity,
                message = message,
                time = Clock.System.now(),
                stacktrace = throwable?.stackTraceToString()
            )
        )
    }


    fun checkUpdate(silent: Boolean = true) = intent("check-update-${if (silent) "silent" else "manual"}") {
        val info = try {
            client.get("https://${BuildConfig.MESSAGE_GITEE_HOST}/api/v5/repos/kagg886/sylu-educational-office-accesser/releases/latest")
                .body<UpdateInfo>()
        } catch (e: Exception) {
            logger.w("检查更新失败", e)
            postSideEffect(RootEffect.Toast(SnackBarType.Error, "检查更新失败，请检查网络连接。"))
            return@intent
        }
        if (info.name != BuildConfig.APP_VERSION_NAME) {
            postSideEffect(RootEffect.NavigateToUpdatePage(info))
        } else if (!silent) {
            postSideEffect(RootEffect.Toast(SnackBarType.Success, "已是最新版本"))
        }
    }

    fun checkAnnouncement() = intent("check-announcement") {
        val latest = try {
            client.get("https://${BuildConfig.MESSAGE_GITEE_HOST}/kagg886/sylu-educational-office-accesser/raw/master-4.0/runtime/broadcast.md")
                .bodyAsBytes().decodeToString()
        } catch (e: Exception) {
            logger.w("检查公告失败", e)
            return@intent
        }

        val exists = AppInitializeMMKV.announce

        if (latest != exists) {
            AppInitializeMMKV.announce = latest
            postSideEffect(RootEffect.NavigateToAnnouncePage(latest))
        }
    }
}

data class RootState(
    val color: MutableStateFlow<Color> = MutableStateFlow(Color(AppSettingsMMKV.color)),
    val theme: MutableStateFlow<AppSettingsMMKVType.AppTheme> = MutableStateFlow(AppSettingsMMKV.theme),
    val showHolidayCourse: MutableStateFlow<Boolean> = MutableStateFlow(AppSettingsMMKV.showHolidayCourse),
    val module: MutableStateFlow<List<EOAHomeModule>> = MutableStateFlow(AppSettingsMMKV.homeModule),
    val allowModule: MutableStateFlow<List<EOAHomeModule>> = MutableStateFlow(EOAHomeModule.entries),
    val syncDuration: MutableStateFlow<Duration> = MutableStateFlow(AppSettingsMMKV.syncDuration),
    val systemWidgetRadius: MutableStateFlow<Boolean> = MutableStateFlow(AppSettingsMMKV.systemWidgetRadius),
    val showExperimentClass: MutableStateFlow<Boolean> = MutableStateFlow(AppSettingsMMKV.showExperimentClass),
    val hideWeekendCourse: MutableStateFlow<Boolean> = MutableStateFlow(AppSettingsMMKV.hideWeekendCourse),
    val enableAI: MutableStateFlow<Boolean> = MutableStateFlow(AppSettingsMMKV.enableAI),
    val showAllSummaryCards: MutableStateFlow<Boolean> = MutableStateFlow(AppSettingsMMKV.showAllSummaryCards),
    val enableCrashReport: MutableStateFlow<Boolean> = MutableStateFlow(AppSettingsMMKV.enableCrashReport),
    val animationSpeed: MutableStateFlow<Float> = MutableStateFlow(AppSettingsMMKV.animationSpeed),
    val sensitive: MutableStateFlow<List<String>> = MutableStateFlow(AppInitializeMMKV.sensitives.values.flatten().distinct().sorted()),
)

sealed interface RootEffect {
    data class Toast(val type: SnackBarType, val msg: String) : RootEffect
    data class NavigateToUpdatePage(val data: UpdateInfo) : RootEffect
    data class NavigateToAnnouncePage(val data: String) : RootEffect
}

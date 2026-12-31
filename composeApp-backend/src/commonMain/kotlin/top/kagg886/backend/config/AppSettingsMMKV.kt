package top.kagg886.backend.config

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import top.kagg886.mkmb.MMKV
import top.kagg886.mkmb.MMKVMode
import top.kagg886.mkmb.mmkvWithID
import top.kagg886.util.DurationAsMillsSerializer
import top.kagg886.util.boolean
import top.kagg886.util.float
import top.kagg886.util.json
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

object AppSettingsMMKV : MMKV by MMKV.mmkvWithID("app-settings", mode = MMKVMode.MULTI_PROCESS), AppSettingsMMKVType {
    /**
     * 内置的预设主题色
     */
    val presetsColor: Map<String, Int> = mapOf(
        "赤铁红" to 0xffc80815.toInt(),
        "高松橙" to 0xffff5522.toInt(),
        "贝斯黄" to 0xffffdd88.toInt(),
        "风祝绿" to 0xff1af04f.toInt(),
        "拉格蓝" to 0xff7691d9.toInt(),
    )

    override var theme: AppSettingsMMKVType.AppTheme by json(
        "theme",
        AppSettingsMMKVType.AppTheme.SystemDefault
    )
    override var color: Int by json("color", 0xffff8899.toInt())

    override var showHolidayCourse: Boolean by boolean("show-holiday-course", false)

    override var systemWidgetRadius: Boolean by boolean("system-widget-radius", true)

    override var showExperimentClass: Boolean by boolean("show-experiment-class", true)

    override var hideWeekendCourse: Boolean by boolean("hide-weekend-course", true)

    override var showAllSummaryCards: Boolean by boolean("show-all-summary-cards", false)

    override var enableCrashReport: Boolean by boolean("enable-crash-report", false)

    override var enableAI: Boolean by boolean("enable-ai", false)

    override var animationSpeed: Float by float("animation-speed", 1f)

    override var syncDuration: Duration by json("duration", 7.days, Json {
        serializersModule = SerializersModule {
            contextual(Duration::class, DurationAsMillsSerializer)
        }
    })

    override var homeModule: List<EOAHomeModule> by json(
        "home-module", listOf(
            EOAHomeModule.SUMMARY,
            EOAHomeModule.COURSE,
            EOAHomeModule.EXAM,
        )
    )
}

sealed interface AppSettingsMMKVType {
    var color: Int
    var theme: AppTheme
    var showHolidayCourse: Boolean

    var systemWidgetRadius: Boolean

    var showExperimentClass: Boolean

    var hideWeekendCourse: Boolean

    var showAllSummaryCards: Boolean
    var enableCrashReport: Boolean

    var enableAI: Boolean

    var animationSpeed: Float

    var homeModule: List<EOAHomeModule>

    var syncDuration: Duration

    /**
     * 需要@Serializable支持
     * 使得iOS程序不崩溃
     */
    @Serializable
    enum class AppTheme {
        Light,
        SystemDefault,
        Dark;
    }
}

package top.kagg886.backend.config

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import top.kagg886.eoa.config.BuildConfig
import top.kagg886.mkmb.MMKV
import top.kagg886.mkmb.MMKVMode
import top.kagg886.mkmb.mmkvWithID
import top.kagg886.util.boolean
import top.kagg886.util.json
import top.kagg886.util.jsonOrNull
import top.kagg886.util.string

object AppInitializeMMKV :
    MMKV by MMKV.mmkvWithID("initialize-setting", mode = MMKVMode.MULTI_PROCESS),
    AppInitializeMMKVType {
    private var _initialize: Boolean by boolean("initialize", false)
    override var initialize: Boolean
        get() = _initialize
        set(value) {
            _initialize = value
            initializeFlow.value = value
        }

    //TODO workaround
    val initializeFlow: StateFlow<Boolean>
        field: MutableStateFlow<Boolean> = MutableStateFlow(initialize)

    override var sensitives: Map<String, Set<String>> by json("sensitives", emptyMap())
    override var currentVersion: String by string("current-app-version", "")
    override var calendarId: String by string("calendarId", "")
    override var size: Pair<Int, Int> by json("size", 800 to 600)
    override var offset: Pair<Int, Int>? by jsonOrNull("offset")
    override var announce: String by string("announce", "")
    override var link: List<Link> by json("link", listOf())

    override var tutorialSummary: Boolean by boolean("tutorial-summary-v2", true)
    override var tutorialCourseList: Boolean by boolean("tutorial-course-list", true)
    override var tutorialCourseManage: Boolean by boolean("tutorial-course-manage", true)
    override var tutorialExamList: Boolean by boolean("tutorial-exam-list", true)
    override var tutorialGymList: Boolean by boolean("tutorial-gym-list", true)
    override var tutorialSecondClassLogin: Boolean by boolean("tutorial-second-class-login", true)
    override var tutorialAISettings: Boolean by boolean("tutorial-ai-settings", true)
}

sealed interface AppInitializeMMKVType {
    var sensitives: Map<String, Set<String>>
    var initialize: Boolean
    var currentVersion: String
    var calendarId: String
    var size: Pair<Int, Int>
    var offset: Pair<Int, Int>?

    var announce: String
    var link: List<Link>

    var tutorialSummary: Boolean
    var tutorialCourseList: Boolean
    var tutorialCourseManage: Boolean
    var tutorialExamList: Boolean
    var tutorialGymList: Boolean
    var tutorialSecondClassLogin: Boolean
    var tutorialAISettings: Boolean


}

package top.kagg886.sylu_eoa.api.html

import com.fleeksoft.ksoup.nodes.Document
import com.fleeksoft.ksoup.select.Elements
import io.ktor.client.call.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.cookies.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.datetime.DateTimeUnit
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.toByteString
import top.kagg886.sylu_eoa.api.html.config.BuildConfig
import top.kagg886.sylu_eoa.api.html.util.*
import top.kagg886.sylu_eoa.api.v2.*
import top.kagg886.sylu_eoa.api.v2.bean.*
import top.kagg886.util.asKtorLogger
import top.kagg886.util.http.HttpClient
import kotlin.collections.flatMap
import kotlin.properties.Delegates
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

internal class EOAHTMLClient : EOAClient {
    override val urlConfig: EOAClientUrlConfig = EOAClientUrlConfig(
        forgetPasswordUrl = "https://jxw.${BuildConfig.MESSAGE_API_ENDPOINT}/pwdmgr/retake/index.zf",
        examStatusUrl = "https://jxw.${BuildConfig.MESSAGE_API_ENDPOINT}/xsxy/xsxyqk_cxXsxyqkIndex.html?gnmkdm=N105515&layout=default"
    )
    private var storage by Delegates.notNull<StorageCookieStorage>()
    override var username by Delegates.notNull<String>()
    override var password by Delegates.notNull<String>()

    override var captchaHandler: (suspend (ByteArray) -> String)? = null

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    //懒加载，因为client需要在init之后才能使用
    private val client by lazy {
        HttpClient {
            defaultRequest { url("https://jxw.${BuildConfig.MESSAGE_API_ENDPOINT}") }

            install(ContentNegotiation) {
                json(json)

                serialization(ContentType.Text.Html, HtmlFormat)
            }

            install(Logging) {
                logger = kermit.asKtorLogger
                level = LogLevel.ALL
                sanitizeHeader("---hidden---") { header ->
                    when {
                        header.equals(HttpHeaders.Cookie, ignoreCase = true) -> true
                        header.equals(HttpHeaders.SetCookie, ignoreCase = true) -> true
                        else -> false
                    }
                }
            }

            install(HttpCookies) {
                storage = this@EOAHTMLClient.storage
            }

            install(HttpTimeout) {
                requestTimeoutMillis = 30.seconds.inWholeMilliseconds
            }

            install(SuspendableHttpRequestRetry) {
                retryOnExceptionIf { req, cause ->
                    val url = req.url.build().fullPath
                    //登出接口不需要retry
                    if (url.startsWith("/logout")) {
                        return@retryOnExceptionIf false
                    }

                    if (url.startsWith("/xtgl/login_getPublicKey.html")) {
                        return@retryOnExceptionIf false
                    }

                    //登录接口下放在业务端处理
                    if (url.startsWith("/xtgl/login_slogin.html")) {
                        return@retryOnExceptionIf false
                    }
                    cause !is InvalidCredentialsException && cause !is RetryLimitException
                }
                retryIf { _, resp ->
                    //除此之外全部redirect到登录页面的均需要重发
                    if (resp.headers[HttpHeaders.Location] == "/xtgl/login_slogin.html") {
                        return@retryIf true
                    }

                    //可能json api会返回这个值
                    if (resp.status.value == 901) {
                        return@retryIf true
                    }

                    false
                }
                exponentialDelay()
                maxRetries = 3

                modifyRequest { req ->
                    kermit.d("Retry request: ${req.url.build().fullPath}, $retryCount / $maxRetries")
                    //重新登录。每次 Ktor retry 只尝试一次，重试次数交给 HttpRequestRetry 控制。
                    val cookie = try {
                        internalLogin(captchaHandler = captchaHandler)
                        storage.get(req.url.build())
                    } catch (e: Exception) {
                        //同样这里需要throw，否则未登录异常会被忽略
                        if (e is InvalidCredentialsException) {
                            throw e
                        }
                        kermit.d("Retry request: ${req.url.build().fullPath} failed.", e)
                        throw if (retryCount >= maxRetries) RetryLimitException(e) else e
                    }

                    if (cookie.isEmpty()) {
                        throw RetryLimitException(this.cause)
                    }

                    //清空原请求cookie
                    req.clearCookie()
                    //设置新cookie
                    for (c in cookie) {
                        req.cookie(c)
                    }
                }
            }

            install(RequestMergePlugin)
        }
    }

    override suspend fun login() =
        internalLogin(null, captchaHandler)

    @OptIn(ExperimentalTime::class)
    private suspend fun internalLogin(
        captcha: String? = null,
        captchaHandler: (suspend (ByteArray) -> String)? = null
    ) {
        if (username.isBlank() || password.isBlank()) {
            throw BadCredentialsException()
        }
        @Serializable
        data class RSAReturn(
            val modulus: String, val exponent: String
        )

        val rsaReturn = client.get(
            "xtgl/login_getPublicKey.html?time=${
                Clock.System.now().toEpochMilliseconds()
            }"
        )
            .body<RSAReturn>()


        val encryptPass = RSA.encrypt(password, rsaReturn.exponent, rsaReturn.modulus)

        val status = client.submitForm(
            url = "xtgl/login_slogin.html",
            formParameters = Parameters.build {
                append("yhm", username)
                append("mm", encryptPass)
                captcha?.let { append("yzm", it) }
            }
        )

        if (status.status == HttpStatusCode.Found) {
            return
        }

        val (_, message) = status.body<Document>().checkLogin()

        if (message == "验证码输入错误！") {
            val captcha = client.get("kaptcha").body<ByteArray>().let {
                captchaHandler?.invoke(it) ?: throw NeedCaptchaException()
            }
            internalLogin(captcha, captchaHandler)
            return
        }
        if (message.isUserNameAndPasswordInvalid()) {
            throw BadCredentialsException()
        }
        throw UnknownException(message)
    }

    override suspend fun logout() {
        client.get("/logout")
        //下次登录时需要抛出异常
        username = ""
        password = ""
    }

    override suspend fun getUserProfile(): UserProfile {
        val document =
            client.get("xsxxxggl/xsgrxxwh_cxXsgrxx.html?gnmkdm=N100801&layout=default&su=$username")
                .body<Document>()
        val avt = document.getElementsByTag("img")[0].attr("src")

        val img: ByteArray = client.get(avt).body()
        val ele: Elements = document.getElementsByClass("form-control-static")
        return UserProfile(
            ele[1].text(),
            ele[14].text(),
            ele[15].text(),
            img,
            ele[26].text(),
            ele[27].text(),
            ele[7].text(),
            ele[10].text(),
            ele[24].text()
        )
    }

    override suspend fun getSchoolCalender(): SchoolCalender {
        val document =
            client.post("xtgl/index_cxAreaSix.html?localeKey=zh_CN&gnmkdm=index&su=$username")
                .body<Document>()

        val (startDateString, endDateString) = document.getElementsByAttribute("colspan")[0].text()
            .let {
                val l = it.indexOf("(")
                val r = it.indexOf(")")

                it.substring(l + 1, r).split("至").toList()
            }

        val holidays = run<List<LocalDate>> {
            //<input type="hidden" name="rcStr" value="50F498B8A1F53A40E0630200050A7683!one!中秋!one!2026-09-25!one!2026-09-27!two!50F498B8A1F63A40E0630200050A7683!one!国庆!one!2026-10-01!one!2026-10-07!two!50F498B8A1F43A40E0630200050A7683!one!元旦!one!2027-01-01!one!2027-01-01!two!" id="rcStr"/>
            val rcStr =
                document.getElementsByAttribute("name").find { it.attr("name") == "rcStr" }?.value()
                    ?: return@run emptyList()

            rcStr.split("!two!")
                .dropLast(1)
                .map {
                    val fields = it.split("!one!")
                    LocalDate.parse(fields[2])..LocalDate.parse(fields[3])
                }
                .flatMap { it.toList() }
        }


        return SchoolCalender(
            start = LocalDate.parse(startDateString),
            end = LocalDate.parse(endDateString),
            holidays = holidays
        )
    }

    override suspend fun getAllAvailableTerms(): TermResult {
        val termPickers = mutableListOf<TermPicker>()

        var defaultYearName: String? = null
        var defaultYearNameVal: String? = null
        var defaultYearCode: String? = null
        var defaultYearCodeVal: String? = null

        val document =
            client.get("cjcx/cjcx_cxDgXscj.html?gnmkdm=N305005&layout=default&su=$username")
                .body<Document>()

        val tempYearNameMap = mutableMapOf<String, String>()
        val tempYearCodeMap = mutableMapOf<String, String>()

        for (e in document.getElementById("xnm")!!.getElementsByTag("option")) {
            if (e.attr("selected") == "selected") {
                defaultYearName = e.text()
                defaultYearNameVal = e.attr("value")
            }
            tempYearNameMap[e.text()] = e.attr("value")
        }

        for (e in document.getElementById("xqm")!!.getElementsByTag("option")) {
            if (e.attr("selected") != "") {
                defaultYearCode = e.text()
                defaultYearCodeVal = e.attr("value")
            }
            tempYearCodeMap[e.text()] = e.attr("value")
        }

        tempYearNameMap.forEach a@{ name ->
            tempYearCodeMap.forEach b@{ code ->
                if (code.value.isBlank()) { //过滤学期名为 全部(空)的情况
                    return@b
                }
                termPickers.add(TermPicker(Pair(name.key, name.value), Pair(code.key, code.value)))
            }
        }

        return TermResult(
            termPickers,
            TermPicker(
                Pair(defaultYearName!!, defaultYearNameVal!!),
                Pair(defaultYearCode!!, defaultYearCodeVal!!)
            )
        )
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun getExamList(picker: TermPicker): List<ExamItem> {

        @Serializable
        data class ExamListReturn(
            val items: List<ExamItem>
        )

        val document = client.submitForm(
            url = "cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005&su=$username",
            formParameters = Parameters.build {
                this["xnm"] = picker.asTerm().xnm
                this["xqm"] = picker.asTerm().xqm
                this["_search"] = "false"
                this["nd"] = "${Clock.System.now().toEpochMilliseconds()}"
                this["queryModel.showCount"] = "5000"
                this["queryModel.currentPage"] = "1"
                this["time"] = "2"
            }
        ).body<ExamListReturn>()

        return document.items
    }

    override suspend fun getExamInfo(examItem: ExamItem): List<List<String>> {
        val tr = client.submitForm(
            url = "cjcx/cjcx_cxCjxqGjh.html?gnmkdm=N305005&su=$username",
            formParameters = Parameters.build {
                this["jxb_id"] = examItem.detailsID
                this["xnm"] = examItem.year
                this["xqm"] = examItem.semester
                this["kcmc"] = examItem.name
            }
        ).body<Document>().getElementsByTag("tr")

        val rtn = mutableListOf<List<String>>()
        for (j in 1..<tr.size) {
            val trs = mutableListOf<String>()
            tr[j].getElementsByTag("td").run {
                trs.add(text())
            }
            rtn.add(trs)
        }

        return rtn
    }

    override suspend fun getExamExportSink(term: Term, config: ExamExportOptions): ByteArray {
        val resp = client.submitForm(
            url = "/cjcx/cjcx_dcListByXs.html",
            formParameters = Parameters.build {
                append("gnmkdmKey", "N305005")
                append("sessionUserKey", username)
                append("xnm", term.xnm)
                append("xqm", term.xqm)
                append("dcclbh", "JW_N305005_XSCXCJ")
                append("exportModel.exportWjgs", config.format.toString().uppercase())
                config.select.map { it.toFormValue() }.forEach {
                    append("exportModel.selectCol", it)
                }
            }
        )
        if (!resp.contentType().toString().contains("application/vnd.ms-excel")) {
            throw IllegalStateException("系统出错")
        }

        return resp.body<ByteArray>()
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun getExamNotifications(picker: TermPicker): List<ExamNotification> {
        @Serializable
        data class InternalExamNotification(
            @SerialName("sjbh") val id: String = "",
            @SerialName("xnm") val year: String = "",
            @SerialName("xqm") val semester: String = "",
            @SerialName("kch") val courseId: String = "",
            @SerialName("kcmc") val name: String,
            @SerialName("ksmc") val examName: String = "",
            @SerialName("kkxy") val college: String = "",
            @SerialName("xf") val credit: String = "",
            @SerialName("cdmc") val room: String = "",
            @SerialName("cdbh") val roomCode: String = "",
            @SerialName("cxbj") val retakeFlag: String = "否",
            @SerialName("kssj") val examTime: String,
        )

        @Serializable
        data class InternalExamNotificationReturn(
            val items: List<InternalExamNotification> = emptyList(),
        )

        val now = Clock.System.now().toEpochMilliseconds().toString()
        val doc = client.submitForm(
            url = "kwgl/kscx_cxXsksxxIndex.html?doType=query&gnmkdm=N358105",
            formParameters = Parameters.build {
                this["xnm"] = picker.asTerm().xnm
                this["xqm"] = picker.asTerm().xqm
                this["ksmcdmb_id"] = ""
                this["kch"] = ""
                this["kc"] = ""
                this["ksrq"] = ""
                this["kkbm_id"] = ""
                this["_search"] = "false"
                this["nd"] = now
                this["queryModel.showCount"] = "1000"
                this["queryModel.currentPage"] = "1"
                this["queryModel.sortName"] = " "
                this["queryModel.sortOrder"] = "asc"
                this["time"] = now
            }
        ).body<InternalExamNotificationReturn>()

        val examTimeZone = TimeZone.of("Asia/Shanghai")
        return doc.items.map { item ->
            val date = LocalDate.parse(item.examTime.substringBefore("("))
            (val start = first, val end = second) = item.examTime.substringAfter("(")
                .substringBefore(")")
                .split("-")
                .let { it[0] to it[1] }
            ExamNotification(
                id = item.id.ifBlank { item.toString().encodeToByteArray().toByteString().md5().hex() },
                year = item.year,
                semester = item.semester,
                courseId = item.courseId,
                name = item.name,
                examName = item.examName,
                college = item.college,
                credit = item.credit,
                room = item.room.ifBlank { item.roomCode },
                isRetake = item.retakeFlag == "是",
                startTime = date.atTime(LocalTime.parse(start)).toInstant(examTimeZone),
                endTime = date.atTime(LocalTime.parse(end)).toInstant(examTimeZone),
            )
        }
    }

    override suspend fun getClassTable(picker: TermPicker, firstDay: LocalDate): ClassReturn {
        @Serializable
        data class InternalClassTable(
            @SerialName("kch_id")
            val id: String,
            //名字
            @SerialName("kcmc") val name: String,
            //老师名字
            @SerialName("xm") val teacher: String,
            //房间
            @SerialName("cdmc") val room: String,
            //第几周有课
            @SerialName("zcd") val weekEachLesson: String,
            //节数
            @SerialName("jcs") val lesson: String,
            //星期几 1 2 3 4 5 6 7
            @SerialName("xqj") val dayInWeek: String,

            //学分
            @SerialName("xf") val score: String,

            //考察形式（考查，考试）
            @SerialName("khfsmc") val classType: String,

            @SerialName("zyhxkcbj") private val _degreeProgram: String,
        ) {
            val isDegreeProgram by lazy {
                _degreeProgram == "是"
            }

            //1-2节
            val rangeEveryDay by lazy {
                val ls = lesson.split("-")
                ((ls[0]).toInt()..(ls[1]).toInt()).toList()
            }

            //7周,9-11周(单),12-16周,第1周 一定大于1。
            val rangeAllTerm by lazy {
                weekEachLesson.convertToWeekNumberArray()
            }
        }

        @Serializable
        data class InternalClassExtend(
            @SerialName("qsjsz") private val weekEachLesson: String,
            @SerialName("jsxm") val teacher: String,
            @SerialName("kcmc") val name: String,
            @SerialName("sfsjk") private val _otherClassFlag: String,
        ) {
            val rangeAllTerm by lazy {
                weekEachLesson.convertToWeekNumberArray()
            }

            val isOther by lazy {
                _otherClassFlag != "1"
            }
        }

        @Serializable
        data class InternalClassReturn(
            val kbList: List<InternalClassTable>,
            val sjkList: List<InternalClassExtend>,
        )

        val doc = client.submitForm(
            "kbcx/xskbcx_cxXsgrkb.html?gnmkdm=ssss&su=$username",
            formParameters = Parameters.build {
                this["xnm"] = picker.asTerm().xnm
                this["xqm"] = picker.asTerm().xqm
                this["kzlx"] = "ck"
                this["xsdm"] = ""
            }
        ).body<InternalClassReturn>()

        data class LessonSlot(val number: Int, val table: ClassTable, val courseId: String)

        data class CourseKey(
            val date: LocalDate,
            val courseId: String,
            val name: String,
            val teacher: String,
            val room: String,
        )

        val lessonSlots = doc.kbList.flatMap { i ->
            val tableId = i.toString().encodeToByteArray().toByteString().md5().hex()
            i.rangeAllTerm.flatMap { weekNumber ->
                val date = firstDay.plus(weekNumber - 1, DateTimeUnit.WEEK)
                    .plus(i.dayInWeek.toInt() - 1, DateTimeUnit.DAY)

                i.rangeEveryDay.map { lessonNumber ->
                    val [startTime, endTime] = getTimeByLessonNumber(lessonNumber)
                    val table = ClassTable(
                        id = tableId,
                        name = i.name,
                        teacher = i.teacher,
                        room = i.room,
                        score = i.score,
                        classType = i.classType,
                        isDegreeProgram = i.isDegreeProgram,
                        startTime = date.atTime(startTime),
                        endTime = date.atTime(endTime),
                    )
                    LessonSlot(lessonNumber, table, courseId = i.id)
                }
            }
        }

        val groups = lessonSlots.groupBy { slot ->
            val table = slot.table
            CourseKey(table.startTime.date, slot.courseId, table.name, table.teacher, table.room)
        }
        val tables = buildList {
            for (group in groups.values) {
                val slots = group.sortedBy { it.number }
                var start = 0
                for ([index, slot] in slots.withIndex()) {
                    // 只看节次是否连续，跨午休也合并，重复节次不拆分。
                    val next = slots.getOrNull(index + 1)
                    if (next != null && next.number <= slot.number + 1) continue

                    add(slots[start].table.copy(endTime = slot.table.endTime))
                    start = index + 1
                }
            }
        }

        val extend = doc.sjkList.map {
            ClassExtend(
                teacher = it.teacher,
                name = it.name,
                isOther = it.isOther,
                ranges = it.rangeAllTerm
            )
        }

        return ClassReturn(
            extend, tables
        )

//        return ClassReturn(
//            extend = doc.sjkList,
//            tables = doc.kbList
//        )
    }

    override suspend fun getDayPeriod(): Map<Int, Pair<LocalTime, LocalTime>> = mapOf(
        1 to (LocalTime.parse("08:00") to LocalTime.parse("08:45")),
        2 to (LocalTime.parse("08:55") to LocalTime.parse("09:40")),
        3 to (LocalTime.parse("10:00") to LocalTime.parse("10:45")),
        4 to (LocalTime.parse("10:55") to LocalTime.parse("11:40")),
        5 to (LocalTime.parse("13:00") to LocalTime.parse("13:45")),
        6 to (LocalTime.parse("13:55") to LocalTime.parse("14:40")),
        7 to (LocalTime.parse("14:50") to LocalTime.parse("15:35")),
        8 to (LocalTime.parse("15:45") to LocalTime.parse("16:30")),
        9 to (LocalTime.parse("16:40") to LocalTime.parse("17:25")),
        10 to (LocalTime.parse("17:35") to LocalTime.parse("18:20")),
        11 to (LocalTime.parse("19:30") to LocalTime.parse("20:15")),
        12 to (LocalTime.parse("20:25") to LocalTime.parse("21:10")),
    )

    @OptIn(ExperimentalTime::class)
    override suspend fun getGPAScores(): List<GPAScoreSummary> {
        @Serializable
        data class GPAScoreSummaryReturn(
            val items: List<GPAScoreSummary>
        )

        val doc = client.submitForm(
            url = "xmfzgl/xshdfzcx_cxXshdfzcxIndex.html?doType=query&gnmkdm=N4780&su=$username",
            formParameters = Parameters.build {
                this["queryModel.showCount"] = "5000"
                this["queryModel.currentPage"] = "1"
                this["_search"] = "false"
                this["nd"] = "${Clock.System.now().toEpochMilliseconds()}"
                this["time"] = "2"
            }
        ).body<GPAScoreSummaryReturn>()

        return doc.items
    }

    override suspend fun getGPAScoreList(summary: GPAScoreSummary): List<GPAScore> {
        @Serializable
        data class GPAListReturn(
            val items: List<GPAScore>
        )

        val doc = client.submitForm(
            url = "xmfzgl/xshdfzcx_cxXmfzqr.html?gnmkdm=N4780&su=$username",
            formParameters = Parameters.build {
                this["xmlbmc"] = summary.name
            }
        ).body<GPAListReturn>()
        return doc.items
    }

    @OptIn(ExperimentalTime::class)
    override suspend fun getNotice(hasRead: Boolean): List<SystemNotice> {
        @Serializable
        data class SystemNoticeReturn(
            val items: List<SystemNotice>
        )

        val doc = client.submitForm(
            url = "xtgl/index_cxDbsy.html?doType=query",
            formParameters = Parameters.build {
                this["flag"] = "1"
                this["sfyy"] = if (hasRead) "2" else "1"
                this["_search"] = "false"
                this["nd"] = "${Clock.System.now().toEpochMilliseconds()}"

                this["queryModel.showCount"] = "5000"
                this["queryModel.currentPage"] = "1"
                this["queryModel.sortName"] = "cjsj"
                this["queryModel.sortOrder"] = "desc"
                this["time"] = "${Clock.System.now().toEpochMilliseconds()}" //原实现为随机值
            }
        ).body<SystemNoticeReturn>()

        return doc.items
    }

    override suspend fun markNoticeReadable(noticeId: String): Boolean {
        val data = client.submitForm(
            url = "/xtgl/index_cxXxdlztgx.html",
            formParameters = Parameters.build {
                this["zjxx"] = noticeId
            }
        ).body<String>()

        return data.contains("操作成功")
    }

    override fun init(storage: Storage) {
        this.storage = StorageCookieStorage(storage)
    }
}

/**
 *
 * 同步 [Storage] 和 [CookiesStorage] 的存储器
 * 用于存储 [Cookie]
 *
 * 当 [get] 时, 会先从 [CookiesStorage] 中获取, 如果没有, 则从 [Storage] 中获取
 * 当 [addCookie] 时, 会先添加到 [CookiesStorage] 中, 然后再添加到 [Storage] 中
 *
 * 这样可以保证 [CookiesStorage] 中的 [Cookie] 是最新的, 而 [Storage] 中的 [Cookie] 是过期的
 *
 * @param storages 存储
 * @param cookies 存储
 * @author kagg886
 */
private class StorageCookieStorage(
    private val storages: Storage,
    private val cookies: CookiesStorage = AcceptAllCookiesStorage()
) : Storage by storages, CookiesStorage by cookies {
    private val list: MutableMap<String, List<Cookie>> = storages.get()?.let {
        runCatching { Json.decodeFromString<MutableMap<String, List<Cookie>>>(it) }.getOrNull()
    } ?: mutableMapOf()

    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) {
        cookies.addCookie(requestUrl, cookie)
        list[requestUrl.host] = cookies.get(requestUrl)
        storages.set(Json.encodeToString(list))
    }

    override suspend fun get(requestUrl: Url): List<Cookie> {
        return cookies.get(requestUrl).ifEmpty {
            list[requestUrl.host] ?: emptyList()
        }
    }
}

private fun String.convertToWeekNumberArray() = replace("周", "").split(",").map {
    val a = it.substring(0, it.length)
    if (!a.contains("-")) {
        //可能是 第1周 的 格式
        return@map listOf(a.toIntOrNull() ?: a.substring(1).toInt())
    }
    val range = a.split("-")

    var end = range[1]
    var step = 1
    if (end.contains("(")) {
        step = 2
        end = end.substring(0, end.indexOf("("))
    }
    (range[0].toInt()..end.toInt() step step).toList()
}.flatten()

private fun getTimeByLessonNumber(dt: Int): Pair<LocalTime, LocalTime> {
    return when (dt) {
        1 -> LocalTime.parse("08:00") to LocalTime.parse("08:45")
        2 -> LocalTime.parse("08:55") to LocalTime.parse("09:40")
        3 -> LocalTime.parse("10:00") to LocalTime.parse("10:45")
        4 -> LocalTime.parse("10:55") to LocalTime.parse("11:40")
        5 -> LocalTime.parse("13:00") to LocalTime.parse("13:45")
        6 -> LocalTime.parse("13:55") to LocalTime.parse("14:40")
        7 -> LocalTime.parse("14:50") to LocalTime.parse("15:35")
        8 -> LocalTime.parse("15:45") to LocalTime.parse("16:30")
        9 -> LocalTime.parse("16:40") to LocalTime.parse("17:25")
        10 -> LocalTime.parse("17:35") to LocalTime.parse("18:20")
        11 -> LocalTime.parse("19:30") to LocalTime.parse("20:15")
        12 -> LocalTime.parse("20:25") to LocalTime.parse("21:10")
        else -> throw IllegalStateException("no this class")
    }
}


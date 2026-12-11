package top.kagg886.eoa.pages.main.home.exam.list.content

import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import top.kagg886.sylu_eoa.api.v2.bean.ExamStatus
import top.kagg886.util.ChinaDateFormater
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

data class YearSelectBean(
    val yearDisplay: String,
    val yearCode: String
) {
    override fun equals(other: Any?): Boolean =
        if (other !is YearSelectBean) false else yearDisplay == other.yearDisplay && yearCode == other.yearCode

    override fun hashCode(): Int {
        var result = yearDisplay.hashCode()
        result = 31 * result + yearCode.hashCode()
        return result
    }
}

data class TermSelectBean(
    val semesterDisplay: String,
    val semesterCode: String
)

data class ExamNotificationItemBean(
    val id: String,
    val courseName: String,
    val room: String,
    val examTimeText: String,
)

enum class PassFilter {
    ALL, //全部
    PASS, //过
    NOT_PASS, //挂
    RE_PASS, //补
}

enum class DegreeFilter {
    ALL, //全部
    ONLY_DEGREE, //仅学位课
    NO_DEGREE, //仅非学位课
}


fun PassFilter.toExamStatus(): ExamStatus? = when (this) {
    PassFilter.ALL -> null
    PassFilter.PASS -> ExamStatus.SUCCESS
    PassFilter.NOT_PASS -> ExamStatus.FAILED
    PassFilter.RE_PASS -> ExamStatus.RE_SUCCESS
}

fun DegreeFilter.toQuery(): Boolean? = when (this) {
    DegreeFilter.ALL -> null
    DegreeFilter.ONLY_DEGREE -> true
    DegreeFilter.NO_DEGREE -> false
}

fun formatExamNotificationTime(
    startTime: Instant,
    now: Instant = Clock.System.now(),
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String? {
    val remaining = startTime - now
    if (remaining >= 7.days) {
        return startTime.toLocalDateTime(timeZone).format(ChinaDateFormater)
    }

    val totalMinutes = remaining.inWholeMinutes
    if (totalMinutes <= 0L) {
        return null
    }

    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val minutes = totalMinutes % 60

    val parts = buildList(3) {
        if (days > 0L) add("${days}天")
        if (hours > 0L) add("${hours}小时")
        if (minutes > 0L) add("${minutes}分钟")
    }
    return parts.take(2).joinToString(separator = "", postfix = "后")
}

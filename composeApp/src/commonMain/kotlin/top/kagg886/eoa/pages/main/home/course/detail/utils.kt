package top.kagg886.eoa.pages.main.home.course.detail

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toLocalDateTime
import top.kagg886.util.ChinaDateFormater
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

data class CourseRecordAndProgress(
    val id: Long,
    val courseId: Long,
    val isUserAdded: Boolean,

    val progressStatus: ProgressStatus,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val classroomName: String,
    val teacherName: String,
    val hasClassroomChanges: Boolean,
    val hasTeacherChanges: Boolean,
) {
    enum class ProgressStatus {
        NotStarted,
        InProgress,
        Completed,
    }
}

data class ExamNotificationItemBean(
    val id: String,
    val courseName: String,
    val room: String,
    val examTimeText: String,
)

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

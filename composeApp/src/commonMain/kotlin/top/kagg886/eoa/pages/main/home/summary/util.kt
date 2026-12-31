package top.kagg886.eoa.pages.main.home.summary

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.format
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import top.kagg886.backend.database.dao.CourseAndExamNotification
import top.kagg886.backend.database.dao.CourseAndRecord
import top.kagg886.util.ChinaDateFormater
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

sealed interface TodayClass {
    val date: Pair<LocalDateTime, LocalDateTime>
    val progress: Float?

    data class Single(
        val recordId: Long,
        val courseId: Long,
        val name: String,
        val teacher: String,
        val location: String,
        val isDegreeProgram: Boolean,
        val isExamine: Boolean,

        val fullDate: Pair<LocalDateTime, LocalDateTime>,
        override val date: Pair<LocalDateTime, LocalDateTime>,
        override val progress: Float? = null,
    ) : TodayClass

    data class Conflict(
        override val date: Pair<LocalDateTime, LocalDateTime>,
        override val progress: Float? = null,

        val data: List<Single>,
    ) : TodayClass
}

val TodayClass.Single.hasCourseConflict: Boolean
    get() = date != fullDate

private enum class TimelineEventType {
    START,
    END,
}

private data class TimelineSweepState(
    val time: LocalDateTime? = null,
    val active: Set<TodayClass.Single> = emptySet(),
)

/**
 * Pure sweep-line timeline builder that filters holiday courses, splits overlapping
 * intervals into [TodayClass.Single] and [TodayClass.Conflict] segments, and optionally
 * computes immutable [TodayClass.progress] at [now].
 */
fun buildDayTimeline(
    records: List<CourseAndRecord>,
    holidays: Collection<LocalDate> = emptyList(),
    showHolidayCourse: Boolean = false,
    now: Instant? = null,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): List<TodayClass> {
    if (records.isEmpty()) return emptyList()
    val holidaySet = holidays as? Set<LocalDate> ?: holidays.toSet()
    val nowMillis = now?.toEpochMilliseconds()

    return records
        .asSequence()
        .filter { record ->
            record.startTime < record.endTime &&
                (showHolidayCourse || record.startTime.date !in holidaySet)
        }
        .mapNotNull { record ->
            val recordId = record.recordId ?: return@mapNotNull null
            val courseId = record.courseId ?: return@mapNotNull null
            TodayClass.Single(
                recordId = recordId,
                courseId = courseId,
                name = record.name,
                teacher = record.teacherName,
                location = record.classroomName,
                isDegreeProgram = record.isDegreeRequired,
                isExamine = record.isExaminable,
                fullDate = record.startTime to record.endTime,
                date = record.startTime to record.endTime,
            )
        }
        .flatMap { course ->
            sequenceOf(
                course.date.first to (TimelineEventType.START to course),
                course.date.second to (TimelineEventType.END to course),
            )
        }
        .groupBy(
            keySelector = { it.first },
            valueTransform = { it.second },
        )
        .entries
        .sortedBy { it.key }
        .asSequence()
        .runningFold(TimelineSweepState()) { state, (time, events) ->
            TimelineSweepState(
                time = time,
                active = buildSet {
                    addAll(state.active)

                    events
                        .asSequence()
                        .filter { it.first == TimelineEventType.END }
                        .map { it.second }
                        .forEach(::remove)

                    events
                        .asSequence()
                        .filter { it.first == TimelineEventType.START }
                        .map { it.second }
                        .forEach(::add)
                },
            )
        }
        .zipWithNext()
        .mapNotNull { (previous, current) ->
            val start = previous.time ?: return@mapNotNull null
            val end = current.time ?: return@mapNotNull null

            previous.active
                .takeIf { it.isNotEmpty() && start < end }
                ?.let { active ->
                    val progress = nowMillis?.let { currentMillis ->
                        val startMillis = start.toInstant(timeZone).toEpochMilliseconds()
                        val endMillis = end.toInstant(timeZone).toEpochMilliseconds()
                        currentMillis
                            .takeIf { it in startMillis..<endMillis }
                            ?.let { (it - startMillis).toFloat() / (endMillis - startMillis).toFloat() }
                    }

                    if (active.size == 1) {
                        active.single().copy(
                            date = start to end,
                            progress = progress,
                        )
                    } else {
                        TodayClass.Conflict(
                            date = start to end,
                            progress = progress,
                            data = active.toList(),
                        )
                    }
                }
        }
        .toList()
}

/**
 * Formats an upcoming exam's start time for Summary's 2-line exam layout:
 * - remaining >= 7 days -> exact date/time `YYYY-MM-DD HH:mm`
 * - remaining < 7 days  -> at most 2 non-zero compact levels (`6d3h`, `3d`, `1h25min`, `2h`, `25min`, min `1min`)
 */
fun formatUpcomingExamCountdown(
    startTime: Instant,
    now: Instant,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val remaining = startTime - now
    if (remaining >= 7.days) {
        return startTime.toLocalDateTime(timeZone).format(ChinaDateFormater)
    }

    val totalMinutes = remaining.inWholeMinutes.coerceAtLeast(0L)
    val days = totalMinutes / (24L * 60L)
    val hours = (totalMinutes % (24L * 60L)) / 60L
    val minutes = totalMinutes % 60L

    return when {
        days > 0L -> if (hours > 0L) "${days}d${hours}h" else "${days}d"
        hours > 0L -> if (minutes > 0L) "${hours}h${minutes}min" else "${hours}h"
        else -> "${minutes.coerceAtLeast(1L)}min"
    }
}

/**
 * Filters exam notifications strictly within the upcoming 30-day window `(now, now + 30d]`,
 * ordered chronologically by `startTime ASC`.
 */
fun filterUpcomingExamsWithin30Days(
    notifications: List<CourseAndExamNotification>,
    now: Instant,
): List<CourseAndExamNotification> {
    val windowEnd = now + 30.days
    return notifications
        .asSequence()
        .filter { it.notification.startTime > now && it.notification.startTime <= windowEnd }
        .sortedBy { it.notification.startTime }
        .toList()
}

fun formatCourseFocusTitle(course: TodayClass): String = when (course) {
    is TodayClass.Single -> course.name
    is TodayClass.Conflict -> {
        val first = course.data.firstOrNull()?.name.orEmpty()
        if (first.isBlank()) "冲突课程 ${course.data.size}门"
        else "$first 等${course.data.size}门"
    }
}

fun formatTimeHm(time: LocalTime): String =
    "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"

fun computeRemainingMinutesToEnd(
    endTime: LocalDateTime,
    now: Instant,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Int {
    val remainingMillis = (endTime.toInstant(timeZone) - now).inWholeMilliseconds.coerceAtLeast(0L)
    return ((remainingMillis + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
}

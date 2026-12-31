package top.kagg886.sylu_eoa.api.test

import kotlinx.coroutines.runBlocking
import kotlinx.datetime.*
import top.kagg886.sylu_eoa.api.v2.bean.SchoolCalender
import top.kagg886.sylu_eoa.api.v2.bean.TERM_ALL_PICKER
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class TestEOAClientTest {
    private val zone = TimeZone.currentSystemDefault()

    @Test
    fun examsFollowCalendarAndPeriods() = runBlocking {
        val calendar = SchoolCalender(
            start = LocalDate(2030, 1, 7),
            end = LocalDate(2030, 2, 25),
            holidays = listOf(LocalDate(2030, 2, 22)),
        )
        val client = TestEOAClient(calendar)
        val periods = client.getDayPeriod()
        val exams = client.getExamNotifications(TERM_ALL_PICKER)
        assertEquals(12, exams.distinctBy { it.courseId }.size)
        val dates = listOf(19, 20, 21, 25).map { LocalDate(2030, 2, it) }
        assertEquals(dates, exams.map { it.startTime.toLocalDateTime(zone).date }.distinct())
        exams.forEachIndexed { index, exam ->
            val first = listOf(1, 5, 9)[index % 3]
            val date = dates[index / 3]
            assertEquals(date.atTime(periods.getValue(first).first), exam.startTime.toLocalDateTime(zone))
            assertEquals(date.atTime(periods.getValue(first + 1).second), exam.endTime.toLocalDateTime(zone))
        }
    }

    @Test
    fun endedTermHasNoUpcomingEvents() = runBlocking {
        val client = TestEOAClient()
        val calendar = client.getSchoolCalender()
        val exams = client.getExamNotifications(TERM_ALL_PICKER)
        assertTrue(exams.isNotEmpty())
        assertTrue(exams.all { it.endTime.toLocalDateTime(zone).date <= calendar.end })
        val classes = client.getClassTable(TERM_ALL_PICKER, calendar.start).tables
        assertEquals(calendar.end, classes.maxOf { it.endTime.date })
        val lecture = classes.first { it.name == "学术前沿讲座" }
        assertEquals(LocalTime(16, 10), lecture.startTime.time)
        assertEquals(LocalTime(17, 30), lecture.endTime.time)
        assertTrue(client.getExamList(TERM_ALL_PICKER).all { it.submitTime.date <= calendar.end })
        val notices = client.getNotice(true) + client.getNotice(false)
        assertTrue(notices.all { it.createTime.date in calendar.start..calendar.end })
    }
}

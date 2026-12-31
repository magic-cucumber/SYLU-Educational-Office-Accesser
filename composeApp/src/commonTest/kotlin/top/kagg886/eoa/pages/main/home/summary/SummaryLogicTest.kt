package top.kagg886.eoa.pages.main.home.summary

import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import top.kagg886.backend.database.dao.CourseAndExamNotification
import top.kagg886.backend.database.dao.CourseAndRecord
import top.kagg886.backend.database.dao.CourseEntity
import top.kagg886.backend.database.dao.CourseExtendEntity
import top.kagg886.backend.database.dao.CourseRecordEntity
import top.kagg886.backend.database.dao.ExamEntity
import top.kagg886.backend.database.dao.ExamNotificationEntity
import top.kagg886.backend.database.dao.SystemNoticeEntity
import top.kagg886.eoa.pages.main.home.summary.content.buildSummarySuccessState
import top.kagg886.eoa.pages.main.home.summary.content.components.CarouselCardTone
import top.kagg886.eoa.pages.main.home.summary.content.components.CarouselPriorityTier
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryModuleId
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryModulePartition
import top.kagg886.eoa.pages.main.home.summary.content.components.SummaryModuleSortInput
import top.kagg886.eoa.pages.main.home.summary.content.components.computeEqualWidthCarouselItemWidth
import top.kagg886.eoa.pages.main.home.summary.content.components.desiredCarouselLargeCount
import top.kagg886.eoa.pages.main.home.summary.content.components.packBentoRows
import top.kagg886.eoa.pages.main.home.summary.content.components.partitionSummaryModules
import top.kagg886.eoa.pages.main.home.summary.content.components.scoreSummaryModule
import top.kagg886.eoa.pages.main.home.summary.content.summarizeSemesterCourses
import top.kagg886.sylu_eoa.api.v2.bean.ExamStatus
import top.kagg886.sylu_eoa.api.v2.bean.SchoolCalender
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class SummaryLogicTest {

    private val utc = TimeZone.UTC

    @Test
    fun showAllKeepsEveryModuleInBothSectionsEvenOnHoliday() {
        for (graduate in listOf(false, true)) {
            val input = SummaryModuleSortInput(isHoliday = true, showExperimentClass = false)
            val result = partitionSummaryModules(input, isGraduateClient = graduate, showAllModules = true)
            val modules = result.carouselModules
            assertEquals(modules, result.bentoModules)
            assertEquals(SummaryModuleId.entries.size, modules.size)
            assertEquals(SummaryModuleId.entries.toSet(), modules.map { it.id }.toSet())
            val current = modules.single { it.id == SummaryModuleId.IN_PROGRESS_COURSE }
            assertEquals("暂无课程", current.headline)
            assertFalse(current.isInteractive)
            for (module in modules) {
                assertEquals(graduate && module.id.requiresUndergrad, module.isUnavailable)
                if (module.isUnavailable) {
                    assertFalse(module.isInteractive)
                    assertEquals("不可用", module.metricText)
                }
            }
        }
    }

    @Test
    fun showAllPreservesRankingAndRevealsHiddenExperimentData() {
        val input = SummaryModuleSortInput(
            hasInProgressCourse = true,
            inProgressHeadline = "数据结构",
            examCount30d = 1,
            nearestExamMinutes = 30,
            showExperimentClass = false,
            extendCount = 2,
            firstExtendName = "电路实验",
        )
        val result = partitionSummaryModules(input, isGraduateClient = false, showAllModules = true)
        assertEquals(result.carouselModules, result.bentoModules)
        assertEquals(SummaryModuleId.UPCOMING_EXAMS, result.carouselModules.first().id)
        assertEquals("数据结构", result.carouselModules[1].headline)
        val experiment = result.bentoModules.single { it.id == SummaryModuleId.EXPERIMENT_CLASSES }
        assertEquals("电路实验", experiment.headline)
        assertEquals("2 项", experiment.metricText)
        assertTrue(experiment.isInteractive)

        val normal = partitionSummaryModules(input, isGraduateClient = false)
        assertDisjointPartition(normal)
        assertTrue((normal.carouselModules + normal.bentoModules).none { it.id == experiment.id })
    }

    private fun assertDisjointPartition(partition: SummaryModulePartition) {
        val topIds = partition.carouselModules.map { it.id }.toSet()
        val bottomIds = partition.bentoModules.map { it.id }.toSet()
        assertEquals(
            partition.carouselModules.size,
            topIds.size,
            "Duplicate module ids inside carouselModules",
        )
        assertEquals(
            partition.bentoModules.size,
            bottomIds.size,
            "Duplicate module ids inside bentoModules",
        )
        assertTrue(
            topIds.intersect(bottomIds).isEmpty(),
            "TopCarousel and BottomBento must be disjoint, overlap=${topIds.intersect(bottomIds)}",
        )
    }

    private fun makeCourse(
        id: Long,
        name: String,
        credits: Float = 3.0f,
        isDegree: Boolean = true,
        isExam: Boolean = true,
        teacher: String = "张老师",
        room: String = "教C-201",
    ) = CourseEntity(
        id = id,
        name = name,
        teacherName = teacher,
        classroomName = room,
        credits = credits,
        isDegreeRequired = isDegree,
        isExaminable = isExam,
    )

    private fun makeRecord(
        recordId: Long,
        course: CourseEntity,
        start: LocalDateTime,
        end: LocalDateTime,
    ) = CourseAndRecord(
        course = course,
        record = CourseRecordEntity(
            id = recordId,
            courseId = course.id,
            startTime = start,
            endTime = end,
            teacherName = course.teacherName,
            classroomName = course.classroomName,
        ),
    )

    // ==================== 1. All 6 v6 scenarios & disjointness ====================

    @Test
    fun scenario1_undergradWorkdayInProgressAndExamWindow() {
        val input = SummaryModuleSortInput(
            hour = 10,
            isHoliday = false,
            showExperimentClass = true,
            hasInProgressCourse = true,
            inProgressHeadline = "数据结构",
            inProgressRemainingMinutes = 42,
            inProgressBadges = listOf("学位", "考试"),
            examCount30d = 2,
            nearestExamMinutes = 3 * 24 * 60,
            nearestExamTitle = "高等数学",
            todayTotalCount = 3,
            todayRemainingCount = 1,
            minutesToNextClass = 210,
            nextTodayClassHeadline = "14:00 操作系统",
            tomorrowCount = 4,
            hasTomorrowEarlyClassBefore9 = true,
            firstTomorrowClassHeadline = "08:00 大学英语",
            weekNumber = 12,
            totalWeeks = 18,
            termProgressPercent = 0.667f,
            daysToNextHoliday = 2,
            unreadNoticeCount = 2,
            latestUnreadNoticeTitle = "补退选时间调整",
            termExamCount = 6,
            hasRecentGradeWithin7d = false,
            latestExamName = "线性代数",
            extendCount = 2,
            firstExtendName = "数据结构实验",
            weekTotalCount = 14,
            weekRemainingCount = 6,
            semesterCourseCount = 9,
            semesterTotalCredits = 24.5,
        )

        val partition = partitionSummaryModules(input, isGraduateClient = false)
        assertDisjointPartition(partition)

        assertEquals(
            listOf(
                SummaryModuleId.IN_PROGRESS_COURSE,
                SummaryModuleId.UPCOMING_EXAMS,
                SummaryModuleId.TERM_PROGRESS,
                SummaryModuleId.UNREAD_NOTICES,
            ),
            partition.carouselModules.map { it.id },
        )
        assertEquals(
            setOf(
                SummaryModuleId.EXPERIMENT_CLASSES,
                SummaryModuleId.TODAY_REMAINING,
                SummaryModuleId.TOMORROW_COURSES,
                SummaryModuleId.COMPLETED_EXAMS,
                SummaryModuleId.WEEKLY_LOAD,
                SummaryModuleId.SEMESTER_COURSES,
            ),
            partition.bentoModules.map { it.id }.toSet(),
        )

        val inProgress = partition.carouselModules.first()
        assertEquals(CarouselCardTone.PRIMARY_CONTAINER, inProgress.tone)
        assertEquals("42 分钟", inProgress.metricText)
        assertEquals(listOf("学位", "考试"), inProgress.badges)
        assertTrue(inProgress.isInteractive)

        val termCard = partition.carouselModules.first { it.id == SummaryModuleId.TERM_PROGRESS }
        assertFalse(termCard.isInteractive)
        assertEquals("66.7%", termCard.metricText)
    }

    @Test
    fun scenario2_undergradEveningFinishedAndEarlyTomorrow() {
        val input = SummaryModuleSortInput(
            hour = 20,
            isHoliday = false,
            showExperimentClass = true,
            hasInProgressCourse = false,
            examCount30d = 2,
            nearestExamMinutes = 3 * 24 * 60,
            nearestExamTitle = "高等数学",
            todayTotalCount = 4,
            todayRemainingCount = 0,
            tomorrowCount = 4,
            hasTomorrowEarlyClassBefore9 = true,
            firstTomorrowClassHeadline = "08:00 大学英语",
            weekNumber = 12,
            totalWeeks = 18,
            termProgressPercent = 0.667f,
            daysToNextHoliday = null,
            unreadNoticeCount = 1,
            latestUnreadNoticeTitle = "放假通知",
            termExamCount = 6,
            hasRecentGradeWithin7d = true,
            hasFailedExam = false,
            latestExamName = "线性代数",
            extendCount = 2,
            firstExtendName = "数据结构实验",
            weekTotalCount = 14,
            weekRemainingCount = 6,
            semesterCourseCount = 9,
            semesterTotalCredits = 24.5,
        )

        val partition = partitionSummaryModules(input, isGraduateClient = false)
        assertDisjointPartition(partition)

        val allIds = (partition.carouselModules + partition.bentoModules).map { it.id }
        assertFalse(SummaryModuleId.IN_PROGRESS_COURSE in allIds)

        assertEquals(
            listOf(
                SummaryModuleId.UPCOMING_EXAMS,
                SummaryModuleId.TOMORROW_COURSES,
                SummaryModuleId.COMPLETED_EXAMS,
                SummaryModuleId.UNREAD_NOTICES,
            ),
            partition.carouselModules.map { it.id },
        )

        val tomorrow = partition.carouselModules.first { it.id == SummaryModuleId.TOMORROW_COURSES }
        assertEquals(CarouselPriorityTier.P1_ACTIVE, tomorrow.tier)
        assertEquals(90, tomorrow.score)
        assertEquals(CarouselCardTone.PRIMARY_CONTAINER, tomorrow.tone)
        assertTrue(tomorrow.isInteractive)

        val todayRemaining = partition.bentoModules.first { it.id == SummaryModuleId.TODAY_REMAINING }
        assertEquals("已结课", todayRemaining.metricText)
        assertEquals("共 4 节", todayRemaining.headline)
        assertFalse(todayRemaining.isInteractive)

        val termProgress = partition.bentoModules.first { it.id == SummaryModuleId.TERM_PROGRESS }
        assertFalse(termProgress.isInteractive)
    }

    @Test
    fun scenario3_undergradCriticalExam20hNextClass30mFailedGrade4Unread() {
        val input = SummaryModuleSortInput(
            hour = 13,
            isHoliday = false,
            showExperimentClass = false,
            hasInProgressCourse = false,
            examCount30d = 1,
            nearestExamMinutes = 20 * 60,
            nearestExamTitle = "离散数学",
            todayTotalCount = 2,
            todayRemainingCount = 1,
            minutesToNextClass = 30,
            nextTodayClassHeadline = "14:00 编译原理",
            tomorrowCount = 2,
            weekNumber = 10,
            totalWeeks = 18,
            termProgressPercent = 0.55f,
            unreadNoticeCount = 4,
            latestUnreadNoticeTitle = "考场调整",
            termExamCount = 3,
            hasRecentGradeWithin7d = true,
            hasFailedExam = true,
            latestExamName = "概率论",
            weekTotalCount = 12,
            weekRemainingCount = 5,
            semesterCourseCount = 8,
            semesterTotalCredits = 22.0,
        )

        val partition = partitionSummaryModules(input, isGraduateClient = false)
        assertDisjointPartition(partition)

        assertEquals(
            listOf(
                SummaryModuleId.UPCOMING_EXAMS,
                SummaryModuleId.TODAY_REMAINING,
                SummaryModuleId.COMPLETED_EXAMS,
                SummaryModuleId.UNREAD_NOTICES,
            ),
            partition.carouselModules.map { it.id },
        )
        assertEquals(CarouselPriorityTier.P0_CRITICAL, partition.carouselModules[0].tier)
        assertEquals(115, partition.carouselModules[0].score)
        assertEquals(CarouselCardTone.ERROR_CONTAINER, partition.carouselModules[0].tone)
        assertEquals("20 小时", partition.carouselModules[0].metricText)

        assertEquals(CarouselPriorityTier.P1_ACTIVE, partition.carouselModules[1].tier)
        assertEquals(88, partition.carouselModules[1].score)
        assertEquals(CarouselCardTone.PRIMARY_CONTAINER, partition.carouselModules[1].tone)

        assertEquals(75, partition.carouselModules[2].score)
        assertEquals(CarouselCardTone.PRIMARY_CONTAINER, partition.carouselModules[2].tone)

        assertEquals(68, partition.carouselModules[3].score)
        assertEquals(CarouselCardTone.TERTIARY_CONTAINER, partition.carouselModules[3].tone)

        val allIds = (partition.carouselModules + partition.bentoModules).map { it.id }
        assertFalse(SummaryModuleId.EXPERIMENT_CLASSES in allIds)
    }

    @Test
    fun scenario4_undergradStartOfTermFiltersEmptySecondaryFromBottom() {
        val input = SummaryModuleSortInput(
            hour = 9,
            isHoliday = false,
            showExperimentClass = true,
            hasInProgressCourse = false,
            examCount30d = 0,
            todayTotalCount = 2,
            todayRemainingCount = 2,
            minutesToNextClass = 90,
            nextTodayClassHeadline = "10:30 计算机网络",
            tomorrowCount = 3,
            hasTomorrowEarlyClassBefore9 = true,
            firstTomorrowClassHeadline = "08:00 高等数学",
            weekNumber = 2,
            totalWeeks = 18,
            termProgressPercent = 0.10f,
            unreadNoticeCount = 0,
            termExamCount = 0,
            extendCount = 1,
            firstExtendName = "物理实验",
            weekTotalCount = 14,
            weekRemainingCount = 10,
            semesterCourseCount = 9,
            semesterTotalCredits = 24.0,
        )

        val partition = partitionSummaryModules(input, isGraduateClient = false)
        assertDisjointPartition(partition)

        assertEquals(
            listOf(
                SummaryModuleId.TODAY_REMAINING,
                SummaryModuleId.TERM_PROGRESS,
                SummaryModuleId.EXPERIMENT_CLASSES,
                SummaryModuleId.TOMORROW_COURSES,
            ),
            partition.carouselModules.map { it.id },
        )
        assertEquals(
            listOf(
                SummaryModuleId.WEEKLY_LOAD,
                SummaryModuleId.SEMESTER_COURSES,
            ),
            partition.bentoModules.map { it.id },
        )
    }

    @Test
    fun scenario5_holidayModeUndergradAndGraduate() {
        val undergradHoliday = SummaryModuleSortInput(
            hour = 14,
            isHoliday = true,
            isBeforeTerm = false,
            showExperimentClass = true,
            hasInProgressCourse = true, // must be ignored in holiday
            extendCount = 2, // must be ignored in holiday
            unreadNoticeCount = 1,
            latestUnreadNoticeTitle = "开学注册通知",
            termExamCount = 6,
            latestExamName = "数据结构",
            semesterCourseCount = 9,
            semesterTotalCredits = 24.5,
        )
        val undergradPart = partitionSummaryModules(undergradHoliday, isGraduateClient = false)
        assertDisjointPartition(undergradPart)
        assertEquals(
            listOf(
                SummaryModuleId.TERM_PROGRESS,
                SummaryModuleId.UNREAD_NOTICES,
                SummaryModuleId.COMPLETED_EXAMS,
                SummaryModuleId.SEMESTER_COURSES,
            ),
            undergradPart.carouselModules.map { it.id },
        )
        assertTrue(undergradPart.bentoModules.isEmpty())
        assertEquals("享受假期吧", undergradPart.carouselModules[0].headline)
        assertEquals("假期中", undergradPart.carouselModules[0].metricText)

        // Before-term wording check
        val beforeTermCard = scoreSummaryModule(
            SummaryModuleId.TERM_PROGRESS,
            undergradHoliday.copy(isBeforeTerm = true),
        )
        assertEquals("准备开学吧", beforeTermCard.headline)
        assertEquals("未开学", beforeTermCard.metricText)
        assertFalse(beforeTermCard.isInteractive)

        // Graduate holiday with only 2 non-empty modules (< 3) hides carousel
        val gradHoliday = SummaryModuleSortInput(
            hour = 14,
            isHoliday = true,
            isBeforeTerm = false,
            unreadNoticeCount = 5, // undergrad-only, filtered out
            termExamCount = 6, // undergrad-only, filtered out
            semesterCourseCount = 5,
            semesterTotalCredits = 12.0,
        )
        val gradPart = partitionSummaryModules(gradHoliday, isGraduateClient = true)
        assertDisjointPartition(gradPart)
        assertTrue(gradPart.carouselModules.isEmpty())
        assertEquals(
            listOf(SummaryModuleId.TERM_PROGRESS, SummaryModuleId.SEMESTER_COURSES),
            gradPart.bentoModules.map { it.id },
        )
    }

    @Test
    fun scenario6_graduateWorkdayInProgressVsEveningFinished() {
        val baseGrad = SummaryModuleSortInput(
            isHoliday = false,
            showExperimentClass = true,
            examCount30d = 2,
            nearestExamMinutes = 10 * 60, // undergrad-only, must never appear
            unreadNoticeCount = 3, // undergrad-only, must never appear
            termExamCount = 4, // undergrad-only, must never appear
            extendCount = 2, // undergrad-only, must never appear
            tomorrowCount = 4,
            hasTomorrowEarlyClassBefore9 = true,
            firstTomorrowClassHeadline = "08:00 矩阵分析",
            weekNumber = 8,
            totalWeeks = 18,
            termProgressPercent = 0.44f,
            weekTotalCount = 10,
            weekRemainingCount = 6,
            semesterCourseCount = 5,
            semesterTotalCredits = 14.0,
        )

        // 10:15 in progress -> 3 + 3
        val inProgressPart = partitionSummaryModules(
            baseGrad.copy(
                hour = 10,
                hasInProgressCourse = true,
                inProgressHeadline = "机器学习",
                inProgressRemainingMinutes = 35,
                todayTotalCount = 2,
                todayRemainingCount = 1,
                nextTodayClassHeadline = "14:00 数值分析",
            ),
            isGraduateClient = true,
        )
        assertDisjointPartition(inProgressPart)
        assertEquals(
            listOf(
                SummaryModuleId.IN_PROGRESS_COURSE,
                SummaryModuleId.TERM_PROGRESS,
                SummaryModuleId.TODAY_REMAINING,
            ),
            inProgressPart.carouselModules.map { it.id },
        )
        assertEquals(
            listOf(
                SummaryModuleId.TOMORROW_COURSES,
                SummaryModuleId.WEEKLY_LOAD,
                SummaryModuleId.SEMESTER_COURSES,
            ),
            inProgressPart.bentoModules.map { it.id },
        )
        assertTrue((inProgressPart.carouselModules + inProgressPart.bentoModules).none { it.id.requiresUndergrad })

        // 20:30 finished -> 3 + 2
        val eveningPart = partitionSummaryModules(
            baseGrad.copy(
                hour = 20,
                hasInProgressCourse = false,
                todayTotalCount = 4,
                todayRemainingCount = 0,
            ),
            isGraduateClient = true,
        )
        assertDisjointPartition(eveningPart)
        assertEquals(
            listOf(
                SummaryModuleId.TOMORROW_COURSES,
                SummaryModuleId.TERM_PROGRESS,
                SummaryModuleId.WEEKLY_LOAD,
            ),
            eveningPart.carouselModules.map { it.id },
        )
        assertEquals(
            listOf(
                SummaryModuleId.SEMESTER_COURSES,
                SummaryModuleId.TODAY_REMAINING,
            ),
            eveningPart.bentoModules.map { it.id },
        )
        val finishedCard = eveningPart.bentoModules.last()
        assertEquals("已结课", finishedCard.metricText)
        assertFalse(finishedCard.isInteractive)
    }

    // ==================== 2. isInteractive, anti-jitter, exam <1h & conflict headline ====================

    @Test
    fun interactiveFlagsAndBucketStability() {
        // TERM_PROGRESS is never interactive across states
        listOf(
            SummaryModuleSortInput(weekNumber = 5, totalWeeks = 18, termProgressPercent = 0.25f),
            SummaryModuleSortInput(weekNumber = 17, totalWeeks = 18, termProgressPercent = 0.94f),
            SummaryModuleSortInput(isHoliday = true),
            SummaryModuleSortInput(totalWeeks = 0),
        ).forEach { input ->
            assertFalse(scoreSummaryModule(SummaryModuleId.TERM_PROGRESS, input).isInteractive)
        }

        // TODAY_REMAINING: 0 classes / finished / last class in progress => false; remaining > 0 => true
        val noClassToday = scoreSummaryModule(
            SummaryModuleId.TODAY_REMAINING,
            SummaryModuleSortInput(todayTotalCount = 0, todayRemainingCount = 0),
        )
        assertFalse(noClassToday.isInteractive)
        assertEquals("0 节", noClassToday.metricText)
        assertEquals("今日无课", noClassToday.headline)

        val lastClassInProgress = scoreSummaryModule(
            SummaryModuleId.TODAY_REMAINING,
            SummaryModuleSortInput(hasInProgressCourse = true, todayTotalCount = 2, todayRemainingCount = 0),
        )
        assertFalse(lastClassInProgress.isInteractive)
        assertEquals("0 节", lastClassInProgress.metricText)

        val hasRemaining = scoreSummaryModule(
            SummaryModuleId.TODAY_REMAINING,
            SummaryModuleSortInput(todayTotalCount = 2, todayRemainingCount = 1, minutesToNextClass = 45),
        )
        assertTrue(hasRemaining.isInteractive)

        // TOMORROW_COURSES: 0 => false, >0 => true
        assertFalse(
            scoreSummaryModule(
                SummaryModuleId.TOMORROW_COURSES,
                SummaryModuleSortInput(tomorrowCount = 0),
            ).isInteractive,
        )
        assertTrue(
            scoreSummaryModule(
                SummaryModuleId.TOMORROW_COURSES,
                SummaryModuleSortInput(tomorrowCount = 2),
            ).isInteractive,
        )

        // Discrete bucket anti-jitter: same score within 49..168h exam bucket
        val exam72h = scoreSummaryModule(
            SummaryModuleId.UPCOMING_EXAMS,
            SummaryModuleSortInput(examCount30d = 1, nearestExamMinutes = 72 * 60),
        )
        val exam60h = scoreSummaryModule(
            SummaryModuleId.UPCOMING_EXAMS,
            SummaryModuleSortInput(examCount30d = 1, nearestExamMinutes = 60 * 60),
        )
        assertEquals(exam72h.tier, exam60h.tier)
        assertEquals(exam72h.score, exam60h.score)

        // < 1h exam wording
        val exam45m = scoreSummaryModule(
            SummaryModuleId.UPCOMING_EXAMS,
            SummaryModuleSortInput(examCount30d = 1, nearestExamMinutes = 45, nearestExamTitle = "软件工程"),
        )
        assertEquals("45 分钟", exam45m.metricText)
        assertEquals(CarouselCardTone.ERROR_CONTAINER, exam45m.tone)

        val examNow = scoreSummaryModule(
            SummaryModuleId.UPCOMING_EXAMS,
            SummaryModuleSortInput(examCount30d = 1, nearestExamMinutes = 0, nearestExamTitle = "软件工程"),
        )
        assertEquals("即将开考", examNow.metricText)
    }

    // ==================== 3. Geometry helpers ====================

    @Test
    fun carouselGeometryInvariants() {
        assertEquals(2, desiredCarouselLargeCount(328.dp))
        assertEquals(2, desiredCarouselLargeCount(527.dp))
        assertEquals(3, desiredCarouselLargeCount(528.dp))
        assertEquals(3, desiredCarouselLargeCount(656.dp))
        assertEquals(3, desiredCarouselLargeCount(835.dp))
        assertEquals(4, desiredCarouselLargeCount(836.dp))
        assertEquals(4, desiredCarouselLargeCount(1216.dp))

        val cases = listOf(
            328.dp to 2, // 360dp viewport - 2*16dp padding => 130.0dp
            358.dp to 2, // 390dp viewport - 2*16dp padding => 145.0dp
            380.dp to 2, // 412dp viewport - 2*16dp padding => 156.0dp
            656.dp to 3, // 720dp viewport - 2*32dp padding => 193.33dp
            960.dp to 4, // 1024dp viewport - 2*32dp padding => 219.0dp
        )
        for ((innerWidth, largeCount) in cases) {
            val pref = computeEqualWidthCarouselItemWidth(
                innerWidth = innerWidth,
                largeCount = largeCount,
                itemSpacing = 8.dp,
                targetSmallWidth = 52.dp,
            )
            val reconstructed = pref.value * largeCount + 52f + 8f * largeCount
            assertTrue(
                abs(reconstructed - innerWidth.value) < 0.01f,
                "Expected L*pref + 52 + L*8 == ${innerWidth.value}, got $reconstructed",
            )
        }

        // Exact check for 360dp phone
        assertEquals(130f, computeEqualWidthCarouselItemWidth(328.dp, 2).value, 0.001f)
        // Minimum clamp at 116dp
        assertEquals(116f, computeEqualWidthCarouselItemWidth(200.dp, 2).value, 0.001f)
    }

    @Test
    fun packBentoRowsSupportsMixedTablet4ColAndPhone2Col() {
        val emptyInput = SummaryModuleSortInput()
        val weekly = scoreSummaryModule(SummaryModuleId.WEEKLY_LOAD, emptyInput) // span 1
        val semester = scoreSummaryModule(SummaryModuleId.SEMESTER_COURSES, emptyInput) // span 2
        val upcoming = scoreSummaryModule(SummaryModuleId.UPCOMING_EXAMS, emptyInput) // span 2
        val completed = scoreSummaryModule(SummaryModuleId.COMPLETED_EXAMS, emptyInput) // span 2
        val experiment = scoreSummaryModule(SummaryModuleId.EXPERIMENT_CLASSES, emptyInput) // span 1
        val notices = scoreSummaryModule(SummaryModuleId.UNREAD_NOTICES, emptyInput) // span 1

        // Tablet (4 cols): 1 small (1/4) + 1 large (1/2) share one row
        val tabletMixed = packBentoRows(listOf(weekly, semester), columns = 4)
        assertEquals(1, tabletMixed.size)
        assertEquals(listOf(SummaryModuleId.WEEKLY_LOAD to 1, SummaryModuleId.SEMESTER_COURSES to 2), tabletMixed[0].map { it.module.id to it.span })

        // Tablet (4 cols): single large card keeps span 2 (1/2 width)
        val tabletSingleLarge = packBentoRows(listOf(semester), columns = 4)
        assertEquals(1, tabletSingleLarge.size)
        assertEquals(listOf(SummaryModuleId.SEMESTER_COURSES to 2), tabletSingleLarge[0].map { it.module.id to it.span })

        // Tablet (4 cols): mixed packing fills 4-col rows without unnecessary gaps
        val tabletFull = packBentoRows(listOf(notices, completed, upcoming, experiment, weekly, semester), columns = 4)
        assertEquals(3, tabletFull.size)
        assertEquals(
            listOf(SummaryModuleId.UNREAD_NOTICES to 1, SummaryModuleId.COMPLETED_EXAMS to 2, SummaryModuleId.EXPERIMENT_CLASSES to 1),
            tabletFull[0].map { it.module.id to it.span },
        )
        assertEquals(
            listOf(SummaryModuleId.UPCOMING_EXAMS to 2, SummaryModuleId.WEEKLY_LOAD to 1),
            tabletFull[1].map { it.module.id to it.span },
        )
        assertEquals(
            listOf(SummaryModuleId.SEMESTER_COURSES to 2),
            tabletFull[2].map { it.module.id to it.span },
        )

        // Phone (2 cols): small + large split into 2 rows, two smalls pair together across a large card
        val phoneMixed = packBentoRows(listOf(weekly, semester, experiment), columns = 2)
        assertEquals(2, phoneMixed.size)
        assertEquals(listOf(SummaryModuleId.WEEKLY_LOAD to 1, SummaryModuleId.EXPERIMENT_CLASSES to 1), phoneMixed[0].map { it.module.id to it.span })
        assertEquals(listOf(SummaryModuleId.SEMESTER_COURSES to 2), phoneMixed[1].map { it.module.id to it.span })
    }

    // ==================== 4. formatUpcomingExamCountdown all boundaries ====================

    @Test
    fun formatUpcomingExamCountdownAllBoundaries() {
        val baseNow = LocalDateTime(2027, 1, 4, 9, 0).toInstant(utc)

        // Exactly 7 days -> exact date/time YYYY-MM-DD HH:mm
        assertEquals(
            "2027-01-11 09:00",
            formatUpcomingExamCountdown(baseNow + 7.days, baseNow, utc),
        )
        // > 7 days -> exact date/time
        assertEquals(
            "2027-01-15 14:30",
            formatUpcomingExamCountdown(
                LocalDateTime(2027, 1, 15, 14, 30).toInstant(utc),
                baseNow,
                utc,
            ),
        )
        // 6d 3h 45m -> max 2 levels: 6d3h
        assertEquals(
            "6d3h",
            formatUpcomingExamCountdown(baseNow + 6.days + 3.hours + 45.minutes, baseNow, utc),
        )
        // 3d 0h 0m -> 3d
        assertEquals(
            "3d",
            formatUpcomingExamCountdown(baseNow + 3.days, baseNow, utc),
        )
        // 3d 0h 25m -> hours is 0, compact top-2 day/hour => 3d
        assertEquals(
            "3d",
            formatUpcomingExamCountdown(baseNow + 3.days + 25.minutes, baseNow, utc),
        )
        // 1h 25m -> 1h25min
        assertEquals(
            "1h25min",
            formatUpcomingExamCountdown(baseNow + 1.hours + 25.minutes, baseNow, utc),
        )
        // 2h 0m -> 2h
        assertEquals(
            "2h",
            formatUpcomingExamCountdown(baseNow + 2.hours, baseNow, utc),
        )
        // 25m -> 25min
        assertEquals(
            "25min",
            formatUpcomingExamCountdown(baseNow + 25.minutes, baseNow, utc),
        )
        // 30s / 0m / negative -> min 1min
        assertEquals("1min", formatUpcomingExamCountdown(baseNow + 30.seconds, baseNow, utc))
        assertEquals("1min", formatUpcomingExamCountdown(baseNow, baseNow, utc))
        assertEquals("1min", formatUpcomingExamCountdown(baseNow - 5.minutes, baseNow, utc))
    }

    // ==================== 5. buildDayTimeline conflict splitting, holidays & progress ====================

    @Test
    fun buildDayTimelineSplitsConflictsFiltersHolidaysAndComputesProgress() {
        val day = LocalDate(2026, 12, 30)
        val c1 = makeCourse(1L, "数据结构")
        val c2 = makeCourse(2L, "操作系统")
        val c3 = makeCourse(3L, "计算机网络")

        val records = listOf(
            makeRecord(10L, c1, LocalDateTime(2026, 12, 30, 8, 0), LocalDateTime(2026, 12, 30, 9, 40)),
            makeRecord(11L, c2, LocalDateTime(2026, 12, 30, 8, 55), LocalDateTime(2026, 12, 30, 10, 45)),
            makeRecord(12L, c3, LocalDateTime(2026, 12, 30, 8, 55), LocalDateTime(2026, 12, 30, 9, 40)),
        )

        // Holiday filtering
        val hiddenOnHoliday = buildDayTimeline(
            records = records,
            holidays = setOf(day),
            showHolidayCourse = false,
            now = null,
            timeZone = utc,
        )
        assertTrue(hiddenOnHoliday.isEmpty())

        // With showHolidayCourse = true & now inside the 3-way conflict (09:17:30 => progress = 0.5)
        val nowMidConflict = LocalDateTime(2026, 12, 30, 9, 17, 30).toInstant(utc)
        val timeline = buildDayTimeline(
            records = records,
            holidays = setOf(day),
            showHolidayCourse = true,
            now = nowMidConflict,
            timeZone = utc,
        )

        assertEquals(3, timeline.size)

        val seg0 = timeline[0] as TodayClass.Single
        assertEquals("数据结构", seg0.name)
        assertEquals(LocalDateTime(2026, 12, 30, 8, 0) to LocalDateTime(2026, 12, 30, 8, 55), seg0.date)
        assertTrue(seg0.hasCourseConflict)
        assertNull(seg0.progress)

        val seg1 = timeline[1] as TodayClass.Conflict
        assertEquals(LocalDateTime(2026, 12, 30, 8, 55) to LocalDateTime(2026, 12, 30, 9, 40), seg1.date)
        assertEquals(3, seg1.data.size)
        assertNotNull(seg1.progress)
        assertEquals(0.5f, seg1.progress, 0.001f)
        assertEquals("数据结构 等3门", formatCourseFocusTitle(seg1))

        val seg2 = timeline[2] as TodayClass.Single
        assertEquals("操作系统", seg2.name)
        assertEquals(LocalDateTime(2026, 12, 30, 9, 40) to LocalDateTime(2026, 12, 30, 10, 45), seg2.date)
        assertTrue(seg2.hasCourseConflict)
        assertNull(seg2.progress)

        // Exact end boundary -> progress must be null
        val exactEndTimeline = buildDayTimeline(
            records = listOf(records[0]),
            now = LocalDateTime(2026, 12, 30, 9, 40).toInstant(utc),
            timeZone = utc,
        )
        assertEquals(1, exactEndTimeline.size)
        assertNull(exactEndTimeline[0].progress)
    }

    // ==================== 6. End-to-end buildSummarySuccessState invariants ====================

    @Test
    fun buildSummarySuccessStateInProgressAndRemainingAreStrictlyDisjoint() {
        val calendar = SchoolCalender(
            start = LocalDate(2026, 9, 7),
            end = LocalDate(2027, 1, 10),
            holidays = listOf(LocalDate(2027, 1, 1)),
        )
        val now = LocalDateTime(2026, 12, 30, 10, 58).toInstant(utc)

        val cPast = makeCourse(1L, "大学英语", credits = 2.5f, isDegree = false, isExam = true)
        val cActive = makeCourse(2L, "数据结构", credits = 4.0f, isDegree = true, isExam = true)
        val cNext = makeCourse(3L, "操作系统", credits = 3.5f, isDegree = true, isExam = false)
        val cTomorrow = makeCourse(4L, "线性代数", credits = 3.0f, isDegree = true, isExam = true)

        val records = listOf(
            makeRecord(101L, cPast, LocalDateTime(2026, 12, 30, 8, 0), LocalDateTime(2026, 12, 30, 9, 40)),
            makeRecord(102L, cActive, LocalDateTime(2026, 12, 30, 10, 0), LocalDateTime(2026, 12, 30, 11, 40)),
            makeRecord(103L, cNext, LocalDateTime(2026, 12, 30, 14, 0), LocalDateTime(2026, 12, 30, 15, 40)),
            makeRecord(104L, cTomorrow, LocalDateTime(2026, 12, 31, 8, 0), LocalDateTime(2026, 12, 31, 9, 40)),
        )

        val examNotifications = listOf(
            // Past exam -> filtered out
            CourseAndExamNotification(
                course = cPast,
                notification = ExamNotificationEntity(
                    id = "past",
                    courseId = 1L,
                    year = "2026",
                    semester = "1",
                    examName = "期末考试",
                    room = "A101",
                    isRetake = false,
                    startTime = now - 2.hours,
                    endTime = now,
                ),
            ),
            // Within 30d (3d later, retake)
            CourseAndExamNotification(
                course = cActive,
                notification = ExamNotificationEntity(
                    id = "soon",
                    courseId = 2L,
                    year = "2026",
                    semester = "1",
                    examName = "期末考试",
                    room = "教B-302",
                    isRetake = true,
                    startTime = now + 3.days + 2.hours,
                    endTime = now + 3.days + 4.hours,
                ),
            ),
            // Beyond 30d -> filtered out
            CourseAndExamNotification(
                course = cNext,
                notification = ExamNotificationEntity(
                    id = "far",
                    courseId = 3L,
                    year = "2026",
                    semester = "1",
                    examName = "期末考试",
                    room = "教C-105",
                    isRetake = false,
                    startTime = now + 35.days,
                    endTime = now + 35.days + 2.hours,
                ),
            ),
        )

        val exams = listOf(
            ExamEntity(
                id = 1L,
                year = "2026",
                semester = "1",
                courseID = "C1",
                detailsID = "D1",
                name = "大学物理",
                teacherName = "李老师",
                credit = 3.0,
                gradePoint = 3.5,
                absoluteScore = "85",
                relateScore = "良好",
                status = ExamStatus.SUCCESS,
                degree = true,
                detail = emptyList(),
                submitTeacherName = "李老师",
                submitTime = LocalDateTime(2026, 12, 10, 12, 0),
            ),
        )

        val notices = listOf(
            SystemNoticeEntity(
                id = "n1",
                title = "期末考试安排",
                content = "请按时参加",
                time = LocalDateTime(2026, 12, 29, 10, 0),
                isRead = false,
            ),
            SystemNoticeEntity(
                id = "n2",
                title = "旧通知",
                content = "已读",
                time = LocalDateTime(2026, 12, 20, 10, 0),
                isRead = true,
            ),
        )

        val extendClasses = listOf(
            CourseExtendEntity(
                id = 1L,
                name = "数据结构实验",
                teacherName = "王老师",
                weekNumber = 17,
                yearCode = "2026",
                semesterCode = "1",
            ),
        )

        val state = buildSummarySuccessState(
            now = now,
            timeZone = utc,
            calendar = calendar,
            records = records,
            extendClasses = extendClasses,
            allCourses = listOf(cPast, cActive, cNext, cTomorrow),
            examNotifications = examNotifications,
            termExams = exams,
            unreadNotices = notices,
            showHolidayCourse = false,
            showExperimentClass = true,
            isGraduateClient = false,
        )

        // Disjointness of TopCarousel and BottomBento
        assertDisjointPartition(
            SummaryModulePartition(state.carouselModules, state.bentoModules),
        )

        // inProgressCourse vs todayRemainingPlan strict disjointness
        val inProgress = assertNotNull(state.inProgressCourse)
        assertEquals(42, inProgress.remainingMinutesToEnd)
        assertTrue(inProgress.isDegree)
        assertTrue(inProgress.isExam)
        assertEquals(listOf("学位", "考试"), inProgress.badges)
        val activeSingle = inProgress.course as TodayClass.Single
        assertEquals(102L, activeSingle.recordId)

        assertEquals(3, state.todayTotalCount)
        assertEquals(1, state.todayRemainingPlan.size)
        val remainingSingle = state.todayRemainingPlan.single() as TodayClass.Single
        assertEquals(103L, remainingSingle.recordId)
        assertTrue(remainingSingle.date.first.toInstant(utc) > now)
        assertFalse(state.todayRemainingPlan.any { (it as? TodayClass.Single)?.recordId == activeSingle.recordId })

        // 30d upcoming exams filtering & retake display title
        assertEquals(1, state.upcomingExams.size)
        assertEquals("数据结构（重修）", state.upcomingExams.single().displayTitle)
        assertEquals("3d2h", state.upcomingExams.single().countdownText)

        // Unread notices count ignores read notices
        assertEquals(1, state.unreadNoticeCount)
        assertEquals("期末考试安排", state.latestUnreadNoticeTitle)

        // Semester courses summary
        val summary = summarizeSemesterCourses(listOf(cPast, cActive, cNext, cTomorrow))
        assertEquals(4, summary.totalCount)
        assertEquals(13.0, summary.totalCredits, 0.001)
        assertEquals(3, summary.degreeCourseCount)
        assertEquals(listOf("数据结构", "操作系统"), summary.previewCourses.map { it.name })
        assertEquals(summary, state.semesterCoursesSummary)

        // Term meta (2026-12-30 -> 2027-01-01 is 2 days)
        assertEquals(2, state.termMeta.daysToNextHoliday)
        assertFalse(state.isHolidayMode)
        assertNull(state.holidayMessage)
    }

    @Test
    fun summarizeSemesterCoursesSortsByDegreeThenCreditsDescThenNameAsc() {
        val nonDegreeHighCredit = makeCourse(1L, "毕业设计", credits = 8.0f, isDegree = false)
        val degreeLowCredit = makeCourse(2L, "线性代数", credits = 3.0f, isDegree = true)
        val degreeTieB = makeCourse(3L, "高等数学B", credits = 4.0f, isDegree = true)
        val degreeTieA = makeCourse(4L, "高等数学A", credits = 4.0f, isDegree = true)
        val degreeHighest = makeCourse(5L, "大学物理", credits = 5.0f, isDegree = true)

        val summary = summarizeSemesterCourses(
            listOf(
                nonDegreeHighCredit,
                degreeLowCredit,
                degreeTieB,
                degreeTieA,
                degreeHighest,
            ),
        )
        assertEquals(5, summary.totalCount)
        assertEquals(24.0, summary.totalCredits, 0.001)
        assertEquals(4, summary.degreeCourseCount)
        assertEquals(
            listOf("大学物理", "高等数学A"),
            summary.previewCourses.map { it.name },
        )

        // When only tied-credit courses exist, lexicographical order decides both preview items
        val tieSummary = summarizeSemesterCourses(
            listOf(
                nonDegreeHighCredit,
                degreeTieB,
                degreeTieA,
            ),
        )
        assertEquals(
            listOf("高等数学A", "高等数学B"),
            tieSummary.previewCourses.map { it.name },
        )

        // When no degree courses exist, sort by credits desc then name asc
        val nonDegreeSummary = summarizeSemesterCourses(
            listOf(
                makeCourse(10L, "体育B", credits = 2.0f, isDegree = false),
                makeCourse(11L, "体育A", credits = 2.0f, isDegree = false),
                makeCourse(12L, "选修课", credits = 1.0f, isDegree = false),
            ),
        )
        assertEquals(0, nonDegreeSummary.degreeCourseCount)
        assertEquals(
            listOf("体育A", "体育B"),
            nonDegreeSummary.previewCourses.map { it.name },
        )
    }
}

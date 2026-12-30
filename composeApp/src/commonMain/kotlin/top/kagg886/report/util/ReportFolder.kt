package top.kagg886.report.util

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import okio.Path
import top.kagg886.backend.config.AppExportMMKV
import top.kagg886.backend.config.AppInitializeMMKV
import top.kagg886.backend.config.AppLoginPropertiesInternalMMKV
import top.kagg886.backend.config.AppSettingsMMKV
import top.kagg886.backend.config.AppSyncMMKV
import top.kagg886.backend.database.dao.*
import top.kagg886.backend.database.databaseBuilder
import top.kagg886.backend.database.databasePath
import top.kagg886.sensitive.CrashReporterPrivacyTransformer.transfer
import top.kagg886.eoa.config.BuildConfig
import top.kagg886.util.Platform
import top.kagg886.util.cachePath
import top.kagg886.util.current
import top.kagg886.util.delete
import top.kagg886.util.mkdirs
import top.kagg886.util.write
import kotlin.uuid.Uuid

internal suspend fun <T> withReportFolder(crash: String, upload: suspend (Path) -> T) = withContext(Dispatchers.IO) {
    val root = cachePath.resolve(Uuid.random().toHexString())
    root.mkdirs()
    try {
        exportDatabase(root.resolve("app.db"))
        root.resolve("summary.txt").write { writeUtf8(transfer(crash)) }
        root.resolve("mmkv.toml").write { writeUtf8(transfer(settingsSnapshot())) }
        root.resolve("platform").write {
            writeUtf8(buildString {
                appendLine("Application Info:")
                appendLine("    Platform: ${Platform.current}")
                appendLine("    Version: ${BuildConfig.APP_VERSION_NAME}(${BuildConfig.APP_VERSION_CODE})")
                appendLine("    Commit ID: ${BuildConfig.GIT_COMMIT_SHA}")
                if (Platform.current is Platform.Android) {
                    appendLine("    Desugaring: ${BuildConfig.APP_DESUGAR_ENABLED}")
                }
            })
        }
        return@withContext upload(root)
    } finally {
        root.delete()
    }
}

private fun settingsSnapshot() = buildString {
    appendLine("[app-settings]")
    appendLine("theme=${AppSettingsMMKV.theme}")
    appendLine("color=${androidx.compose.ui.graphics.Color(AppSettingsMMKV.color)}")
    appendLine("system-widget-radius=${AppSettingsMMKV.systemWidgetRadius}")
    appendLine("show-experiment-class=${AppSettingsMMKV.showExperimentClass}")
    appendLine("hide-weekend-course=${AppSettingsMMKV.hideWeekendCourse}")
    appendLine("animation-speed=${AppSettingsMMKV.animationSpeed}")
    appendLine("duration=${AppSettingsMMKV.syncDuration}")
    appendLine("home-module=${AppSettingsMMKV.homeModule}")

    appendLine()
    appendLine("[initialize-setting]")
    appendLine("initialize=${AppInitializeMMKV.initialize}")
    appendLine("calendarId=${AppInitializeMMKV.calendarId}")
    appendLine("size=${AppInitializeMMKV.size}")
    appendLine("offset=${AppInitializeMMKV.offset}")
    appendLine("announce=${AppInitializeMMKV.announce}")
    appendLine("link=${AppInitializeMMKV.link}")
    appendLine("tutorial-summary=${AppInitializeMMKV.tutorialSummary}")
    appendLine("tutorial-course-list=${AppInitializeMMKV.tutorialCourseList}")
    appendLine("tutorial-course-manage=${AppInitializeMMKV.tutorialCourseManage}")
    appendLine("tutorial-exam-list=${AppInitializeMMKV.tutorialExamList}")
    appendLine("tutorial-gym-list=${AppInitializeMMKV.tutorialGymList}")
    appendLine("tutorial-second-class-login=${AppInitializeMMKV.tutorialSecondClassLogin}")
    appendLine("tutorial-ai-settings=${AppInitializeMMKV.tutorialAISettings}")

    appendLine()
    appendLine("[login-properties]")
    appendLine("client-id=${AppLoginPropertiesInternalMMKV.clientId}")

    appendLine()
    appendLine("[app-sync-config]")
    appendLine("picker=${AppSyncMMKV.picker}")
    appendLine("school-calender=${AppSyncMMKV.calender}")

    appendLine()
    appendLine("[class-export-settings]")
    appendLine("columns=${AppExportMMKV.columns}")
    appendLine("selected=${AppExportMMKV.selected}")
}

private data class ReportDatabaseSnapshot(
    val courses: List<CourseEntity>,
    val courseRecords: List<CourseRecordEntity>,
    val courseExtends: List<CourseExtendEntity>,
    val exams: List<ExamEntity>,
    val examNotifications: List<ExamNotificationEntity>,
    val gpaSummaries: List<GPASummaryEntity>,
    val gpaScores: List<GPAEntity>,
    val secondClassSummaries: List<SecondClassSummaryEntity>,
    val secondClassData: List<SecondClassDataEntity>,
    val gymSummaries: List<GymSummaryEntity>,
    val gymDetails: List<GymDetailEntity>,
    val gymHistories: List<GymEntity>,
    val systemNotices: List<SystemNoticeEntity>,
    val syncOverviews: List<SyncOverviewEntity>,
    val syncCheckpoints: List<SyncCheckpointEntity>,
    val llmProviders: List<LLMProviderEntity>,
)

internal suspend fun exportDatabase(
    path: Path,
    source: Path = databasePath,
) {
    require(path != source)
    val srcDB = databaseBuilder(source).build()
    try {
        val snapshot = srcDB.withReadTransaction {
            val secondClassSummaries = srcDB.secondClassDao().allSummary()
            ReportDatabaseSnapshot(
                courses = srcDB.courseDao().all(),
                courseRecords = srcDB.courseRecordDao().all(),
                courseExtends = srcDB.courseExtendDao().all(),
                exams = srcDB.examDao().all(),
                examNotifications = srcDB.examNotificationDao().all(),
                gpaSummaries = srcDB.gpaSummaryDao().all(),
                gpaScores = srcDB.gpaDao().all(),
                secondClassSummaries = secondClassSummaries,
                secondClassData = secondClassSummaries.flatMap { summary ->
                    srcDB.secondClassDao().allData(summary.id)
                },
                gymSummaries = srcDB.gymSummaryDao().all(),
                gymDetails = srcDB.gymDetailDao().all(),
                gymHistories = srcDB.gymDao().all(),
                systemNotices = srcDB.noticeDao().all(includeAll = true),
                syncOverviews = srcDB.syncRecordDao().allOverviews(),
                syncCheckpoints = srcDB.syncRecordDao().allCheckpoints(),
                llmProviders = srcDB.llmProviderDao().all(),
            )
        }

        val dstDB = databaseBuilder(path).build()
        try {
            dstDB.withWriteTransaction {
                dstDB.courseDao().insertAll(
                    snapshot.courses.map { course ->
                        course.copy(
                            name = transfer(course.name),
                            teacherName = transfer(course.teacherName),
                            classroomName = transfer(course.classroomName),
                        )
                    }
                )
                dstDB.courseExtendDao().insertAll(snapshot.courseExtends.map { course ->
                    course.copy(
                        name = transfer(course.name),
                        teacherName = transfer(course.teacherName),
                    )
                })
                dstDB.courseRecordDao().insertAll(snapshot.courseRecords.map { record ->
                    record.copy(
                        teacherName = record.teacherName?.let { transfer(it) },
                        classroomName = record.classroomName?.let { transfer(it) },
                    )
                })

                snapshot.exams.forEach { exam ->
                    dstDB.examDao().insert(
                        exam.copy(
                            name = transfer(exam.name),
                            teacherName = transfer(exam.teacherName),
                            absoluteScore = transfer(exam.absoluteScore),
                            relateScore = transfer(exam.relateScore),
                            detail = exam.detail.map { row -> row.map { transfer(it) } },
                            submitTeacherName = transfer(exam.submitTeacherName),
                        )
                    )
                }

                dstDB.examNotificationDao().insertAll(snapshot.examNotifications.map { notification ->
                    notification.copy(
                        examName = transfer(notification.examName),
                        room = transfer(notification.room),
                    )
                })

                snapshot.gpaSummaries.forEach { summary ->
                    dstDB.gpaSummaryDao().insert(summary.copy(name = transfer(summary.name)))
                }
                dstDB.gpaDao().insertAll(snapshot.gpaScores.map { score ->
                    score.copy(name = transfer(score.name), score = transfer(score.score))
                })

                snapshot.secondClassSummaries.forEach { summary ->
                    dstDB.secondClassDao().insert(summary)
                }
                dstDB.secondClassDao().insertAll(snapshot.secondClassData.map { item ->
                    item.copy(
                        name = transfer(item.name),
                        sponsor = transfer(item.sponsor),
                        actor = transfer(item.actor),
                    )
                })

                snapshot.gymSummaries.forEach { summary ->
                    dstDB.gymSummaryDao().insert(summary)
                }
                dstDB.gymDetailDao().insertAll(snapshot.gymDetails.map { detail ->
                    detail.copy(
                        name = transfer(detail.name),
                        result = detail.result?.let { transfer(it) },
                        grade = detail.grade?.let { transfer(it) },
                    )
                })
                dstDB.gymDao().insertAll(snapshot.gymHistories.map { history ->
                    history.copy(
                        result = transfer(history.result),
                    )
                })

                snapshot.systemNotices.forEach { notice ->
                    dstDB.noticeDao().insert(
                        notice.copy(
                            title = transfer(notice.title),
                            content = transfer(notice.content),
                        )
                    )
                }

                snapshot.syncOverviews.forEach { overview ->
                    dstDB.syncRecordDao().insertOverview(overview)
                }
                snapshot.syncCheckpoints.forEach { checkpoint ->
                    dstDB.syncRecordDao().upsertCheckpoint(
                        checkpoint.copy(
                            examPayload = null,
                            gpaPayload = null,
                        )
                    )
                }

                snapshot.llmProviders.forEach { provider ->
                    dstDB.llmProviderDao().insert(
                        provider.copy(
                            modelName = transfer(provider.modelName),
                            modelKey = "", // 报告不采集模型密钥。
                            baseUrl = transfer(provider.baseUrl),
                            modelRemark = transfer(provider.modelRemark),
                            modelDescription = transfer(provider.modelDescription),
                        )
                    )
                }
            }

            val logBatch = ArrayList<AppLog>(256)
            srcDB.log().collect { log ->
                logBatch += log.copy(
                    tag = transfer(log.tag),
                    message = transfer(log.message),
                    stacktrace = log.stacktrace?.let { transfer(it) },
                )
                if (logBatch.size >= 256) {
                    val batch = logBatch.toList()
                    logBatch.clear()
                    dstDB.withWriteTransaction {
                        dstDB.appLogDao().insertAll(batch)
                    }
                }
            }
            if (logBatch.isNotEmpty()) {
                dstDB.withWriteTransaction {
                    dstDB.appLogDao().insertAll(logBatch)
                }
            }
        } finally {
            dstDB.close()
        }
    } finally {
        srcDB.close()
    }
}

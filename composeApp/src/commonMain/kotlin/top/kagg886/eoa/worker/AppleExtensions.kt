package top.kagg886.eoa.worker

import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.json.*
import okio.FileSystem
import okio.SYSTEM
import top.kagg886.backend.config.AppLoginPropertiesInternalMMKV
import top.kagg886.backend.config.AppSyncMMKV
import top.kagg886.backend.database.AppDatabase
import top.kagg886.eoa.widget.repository.WidgetRepository
import top.kagg886.util.Platform
import top.kagg886.util.current
import top.kagg886.util.dataPath
import kotlin.time.Clock

private const val coursesFile = "widget_courses.json"
private const val profileFile = "share_profile.json"

// 同步、改课和退出共用同一把锁，防止旧查询在退出后重新写入。
private val extensionLock = Mutex()

private fun writeJson(file: String, value: JsonObject) {
    val tmp = dataPath / "$file.tmp"
    try {
        FileSystem.SYSTEM.write(tmp) { writeUtf8(value.toString()) }
        FileSystem.SYSTEM.atomicMove(tmp, dataPath / file)
    } finally {
        FileSystem.SYSTEM.delete(tmp, mustExist = false)
    }
}

suspend fun clearAppleExtensions() {
    if (Platform.current !is Platform.Apple) return
    withContext(Dispatchers.IO) {
        extensionLock.withLock {
            for (file in listOf(profileFile, coursesFile)) {
                FileSystem.SYSTEM.delete(dataPath / file, mustExist = false)
                FileSystem.SYSTEM.delete(dataPath / "$file.tmp", mustExist = false)
            }
        }
    }
}

suspend fun AppDatabase.updateAppleExtensions(includeProfile: Boolean = false) {
    if (Platform.current !is Platform.Apple) return
    withContext(Dispatchers.IO) {
        extensionLock.withLock {
            try {
                val profile = AppSyncMMKV.profile ?: return@withLock
                if (includeProfile) {
                    writeJson(profileFile, buildJsonObject {
                        put("name", profile.name)
                        put("id", AppLoginPropertiesInternalMMKV.username)
                    })
                }
                val zone = TimeZone.of("Asia/Shanghai")
                val courses = WidgetRepository(this@updateAppleExtensions).getTermCourses(zone)
                writeJson(coursesFile, buildJsonObject {
                    put("reloadTime", Clock.System.now().toEpochMilliseconds())
                    putJsonArray("data") {
                        for (course in courses) {
                            val start = course.date.first.toInstant(zone).toEpochMilliseconds()
                            val end = course.date.second.toInstant(zone).toEpochMilliseconds()
                            val route = if (course.conflict) "conflict/$start/$end" else "profile/${course.recordId}"
                            addJsonObject {
                                put("launchurl", "eoa://course/$route")
                                put("name", course.name)
                                put("teacher", course.teacher)
                                put("room", course.location)
                                put("startTime", start)
                                put("endTime", end)
                            }
                        }
                    }
                })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.withTag("AppleExtensions").e("更新扩展数据失败", e)
            }
        }
    }
}

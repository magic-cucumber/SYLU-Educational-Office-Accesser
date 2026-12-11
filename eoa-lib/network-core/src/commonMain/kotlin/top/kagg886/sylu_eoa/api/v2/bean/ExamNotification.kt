package top.kagg886.sylu_eoa.api.v2.bean

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

/**
 * ================================================
 * Author:     886kagg
 * Created on: 2026/12/11 21:38
 * ================================================
 */
@Serializable
data class ExamNotification(
    // 试卷编号
    val id: String,
    // 学年
    val year: String,
    // 学期
    val semester: String,
    // 课程号
    val courseId: String,
    // 课程名称
    val name: String,
    // 考试名称
    val examName: String,
    // 开课学院
    val college: String,
    // 学分
    val credit: String,
    // 场地名称（考试地点）
    val room: String,
    // 重修标记
    val isRetake: Boolean,
    // 考试开始时间
    val startTime: LocalDateTime,
    // 考试结束时间
    val endTime: LocalDateTime,
)

package top.kagg886.backend.database.dao

import androidx.room3.*
import kotlinx.coroutines.flow.Flow
import top.kagg886.backend.database.converters.TimeConverter
import top.kagg886.sylu_eoa.api.v2.bean.ExamNotification
import kotlin.time.Instant

/**
 * ================================================
 * Author:     886kagg
 * Created on: 2026/12/11 22:01
 * ================================================
 */

@Entity(
    tableName = "exam_notifications",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["courseId"])
    ]
)
@ColumnTypeConverters(TimeConverter::class)
data class ExamNotificationEntity(
    @PrimaryKey val id: String,
    val courseId: Long,
    val year: String,
    val semester: String,
    val examName: String,
    val room: String,
    val isRetake: Boolean,
    val startTime: Instant,
    val endTime: Instant,
)

data class CourseAndExamNotification(
    @Embedded val course: CourseEntity,

    @Embedded(prefix = "notification_")
    val notification: ExamNotificationEntity
)

@Dao
@ColumnTypeConverters(TimeConverter::class)
interface ExamNotificationDao {
    @Query("DELETE FROM exam_notifications")
    suspend fun clear()

    @Query("DELETE FROM exam_notifications WHERE year = :year AND semester = :semester")
    suspend fun clear(year: String, semester: String)

    @Query(
        """
        SELECT * FROM exam_notifications
        WHERE (:year IS NULL OR year = :year)
          AND (:semester IS NULL OR semester = :semester)
        ORDER BY startTime ASC
        """
    )
    suspend fun all(
        year: String? = null,
        semester: String? = null,
    ): List<ExamNotificationEntity>

    @Query(
        """
        SELECT * FROM exam_notifications
        WHERE (:year IS NULL OR year = :year)
          AND (:semester IS NULL OR semester = :semester)
        ORDER BY startTime ASC
        """
    )
    fun allFlow(
        year: String? = null,
        semester: String? = null,
    ): Flow<List<ExamNotificationEntity>>

    @Query("SELECT * FROM exam_notifications WHERE id = :id")
    suspend fun getById(id: String): ExamNotificationEntity?

    @Query("SELECT * FROM exam_notifications WHERE courseId = :courseId ORDER BY startTime ASC")
    suspend fun getByCourseId(courseId: Long): List<ExamNotificationEntity>

    @Query("SELECT * FROM exam_notifications WHERE courseId = :courseId ORDER BY startTime ASC")
    fun getByCourseIdFlow(courseId: Long): Flow<List<ExamNotificationEntity>>

    @Query(
        """
        SELECT
            c.id AS id,
            c.name AS name,
            c.teacherName AS teacherName,
            c.classroomName AS classroomName,
            c.credits AS credits,
            c.isDegreeRequired AS isDegreeRequired,
            c.isExaminable AS isExaminable,
            c.isUserAdded AS isUserAdded,

            en.id AS notification_id,
            en.courseId AS notification_courseId,
            en.year AS notification_year,
            en.semester AS notification_semester,
            en.examName AS notification_examName,
            en.room AS notification_room,
            en.isRetake AS notification_isRetake,
            en.startTime AS notification_startTime,
            en.endTime AS notification_endTime

        FROM courses c
        JOIN exam_notifications en ON en.courseId = c.id
        WHERE (:year IS NULL OR en.year = :year)
          AND (:semester IS NULL OR en.semester = :semester)
          AND (:startTime IS NULL OR en.startTime > :startTime)
          AND (:endTime IS NULL OR en.endTime < :endTime)
        ORDER BY en.startTime ASC
        """
    )
    suspend fun getAllWithCourse(
        year: String? = null,
        semester: String? = null,
        startTime: Instant? = null,
        endTime: Instant? = null,
    ): List<CourseAndExamNotification>

    @Query(
        """
        SELECT
            c.id AS id,
            c.name AS name,
            c.teacherName AS teacherName,
            c.classroomName AS classroomName,
            c.credits AS credits,
            c.isDegreeRequired AS isDegreeRequired,
            c.isExaminable AS isExaminable,
            c.isUserAdded AS isUserAdded,

            en.id AS notification_id,
            en.courseId AS notification_courseId,
            en.year AS notification_year,
            en.semester AS notification_semester,
            en.examName AS notification_examName,
            en.room AS notification_room,
            en.isRetake AS notification_isRetake,
            en.startTime AS notification_startTime,
            en.endTime AS notification_endTime

        FROM courses c
        JOIN exam_notifications en ON en.courseId = c.id
        WHERE (:year IS NULL OR en.year = :year)
          AND (:semester IS NULL OR en.semester = :semester)
          AND (:startTime IS NULL OR en.startTime > :startTime)
          AND (:endTime IS NULL OR en.endTime < :endTime)
        ORDER BY en.startTime ASC
        """
    )
    fun getAllWithCourseFlow(
        year: String? = null,
        semester: String? = null,
        startTime: Instant? = null,
        endTime: Instant? = null,
    ): Flow<List<CourseAndExamNotification>>

    @Query(
        """
        SELECT
            c.id AS id,
            c.name AS name,
            c.teacherName AS teacherName,
            c.classroomName AS classroomName,
            c.credits AS credits,
            c.isDegreeRequired AS isDegreeRequired,
            c.isExaminable AS isExaminable,
            c.isUserAdded AS isUserAdded,

            en.id AS notification_id,
            en.courseId AS notification_courseId,
            en.year AS notification_year,
            en.semester AS notification_semester,
            en.examName AS notification_examName,
            en.room AS notification_room,
            en.isRetake AS notification_isRetake,
            en.startTime AS notification_startTime,
            en.endTime AS notification_endTime

        FROM courses c
        JOIN exam_notifications en ON en.courseId = c.id
        WHERE en.startTime < :end AND en.endTime > :start
        ORDER BY en.startTime ASC
        """
    )
    suspend fun getCoursesWithNotificationInfo(
        start: Instant,
        end: Instant,
    ): List<CourseAndExamNotification>

    @Query(
        """
        SELECT
            c.id AS id,
            c.name AS name,
            c.teacherName AS teacherName,
            c.classroomName AS classroomName,
            c.credits AS credits,
            c.isDegreeRequired AS isDegreeRequired,
            c.isExaminable AS isExaminable,
            c.isUserAdded AS isUserAdded,

            en.id AS notification_id,
            en.courseId AS notification_courseId,
            en.year AS notification_year,
            en.semester AS notification_semester,
            en.examName AS notification_examName,
            en.room AS notification_room,
            en.isRetake AS notification_isRetake,
            en.startTime AS notification_startTime,
            en.endTime AS notification_endTime

        FROM courses c
        JOIN exam_notifications en ON en.courseId = c.id
        WHERE en.startTime < :end AND en.endTime > :start
        ORDER BY en.startTime ASC
        """
    )
    fun getCoursesWithNotificationInfoFlow(
        start: Instant,
        end: Instant,
    ): Flow<List<CourseAndExamNotification>>

    @Query(
        """
        SELECT
            c.id AS id,
            c.name AS name,
            c.teacherName AS teacherName,
            c.classroomName AS classroomName,
            c.credits AS credits,
            c.isDegreeRequired AS isDegreeRequired,
            c.isExaminable AS isExaminable,
            c.isUserAdded AS isUserAdded,

            en.id AS notification_id,
            en.courseId AS notification_courseId,
            en.year AS notification_year,
            en.semester AS notification_semester,
            en.examName AS notification_examName,
            en.room AS notification_room,
            en.isRetake AS notification_isRetake,
            en.startTime AS notification_startTime,
            en.endTime AS notification_endTime

        FROM courses c
        JOIN exam_notifications en ON en.courseId = c.id
        WHERE en.id = :id
        """
    )
    suspend fun getWithCourseById(id: String): CourseAndExamNotification?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: ExamNotificationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<ExamNotificationEntity>)

    @Update
    suspend fun update(item: ExamNotificationEntity)

    @Delete
    suspend fun delete(item: ExamNotificationEntity)
}

fun ExamNotification.toEntity(courseId: Long) = ExamNotificationEntity(
    id = id,
    courseId = courseId,
    year = year,
    semester = semester,
    examName = examName,
    room = room,
    isRetake = isRetake,
    startTime = startTime,
    endTime = endTime,
)

fun ExamNotificationEntity.toItem(course: CourseEntity) = ExamNotification(
    id = id,
    year = year,
    semester = semester,
    courseId = course.id?.toString().orEmpty(),
    name = course.name,
    examName = examName,
    college = "",
    credit = course.credits.toString(),
    room = room,
    isRetake = isRetake,
    startTime = startTime,
    endTime = endTime,
)

fun CourseAndExamNotification.toItem() = notification.toItem(course)


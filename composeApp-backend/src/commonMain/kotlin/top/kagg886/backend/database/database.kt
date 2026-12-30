package top.kagg886.backend.database

import androidx.room3.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import okio.Path
import top.kagg886.eoa.config.BuildConfig
import top.kagg886.backend.database.dao.*
import top.kagg886.backend.database.migrate.MIGRATION_10_11
import top.kagg886.backend.database.migrate.MIGRATION_12_13
import top.kagg886.backend.database.migrate.Migration15To16
import top.kagg886.util.absolutePath
import top.kagg886.util.dataPath

@Database(
    entities = [
        ExamEntity::class,
        ExamNotificationEntity::class,
        GPASummaryEntity::class,
        GPAEntity::class,
        CourseEntity::class,
        CourseExtendEntity::class,
        CourseRecordEntity::class,
        SyncOverviewEntity::class,
        SyncCheckpointEntity::class,
        AppLog::class,
        SystemNoticeEntity::class,
        SecondClassSummaryEntity::class,
        SecondClassDataEntity::class,
        GymSummaryEntity::class,
        GymDetailEntity::class,
        GymEntity::class,
        LLMProviderEntity::class
    ],
    version = BuildConfig.DATABASE_VERSION,
    autoMigrations = [
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 11, to = 12),
        // 低版本Android不支持TRUE/FALSE字面量
        AutoMigration(from = 13, to = 14),
        AutoMigration(from = 14, to = 15),
        AutoMigration(from = 15, to = 16, spec = Migration15To16::class),
        AutoMigration(from = 16, to = 17),
    ]
)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun examDao(): ExamDao
    abstract fun examNotificationDao(): ExamNotificationDao
    abstract fun gpaSummaryDao(): GPASummaryDao
    abstract fun gpaDao(): GPADao
    abstract fun courseDao(): CourseDao
    abstract fun courseExtendDao(): CourseExtendDao
    abstract fun courseRecordDao(): CourseRecordDao
    abstract fun noticeDao(): SystemNoticeDao
    abstract fun secondClassDao(): SecondClassDao
    abstract fun gymDao(): GymDao
    abstract fun gymSummaryDao(): GymSummaryDao
    abstract fun gymDetailDao(): GymDetailDao
    abstract fun llmProviderDao(): LLMProviderDao

    abstract fun syncRecordDao(): SyncRecordDao
    abstract fun appLogDao(): AppLogDao
}

// The Room compiler generates the `actual` implementations.
@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

val databasePath: Path by lazy {
    dataPath.resolve("app.db").absolutePath()
}

expect fun commonDatabaseBuilder(path: Path): RoomDatabase.Builder<AppDatabase>

fun databaseBuilder(path: Path = databasePath): RoomDatabase.Builder<AppDatabase> = commonDatabaseBuilder(path)
    .addMigrations(MIGRATION_10_11)
    .addMigrations(MIGRATION_12_13)
    .setQueryCoroutineContext(Dispatchers.IO)
    .fallbackToDestructiveMigrationOnDowngrade()

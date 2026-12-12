package top.kagg886.backend.database.migrate

import androidx.room3.migration.AutoMigrationSpec
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.async.executeSQL

class Migration15To16 : AutoMigrationSpec {
    // 1. 清除旧检查点和同步记录，让下次全量同步补齐考试通知。
    // 2. iOS侧需要生成供原生模块使用的json文件。
    override suspend fun onPostMigrate(connection: SQLiteConnection) {
        connection.executeSQL("DELETE FROM `sync-checkpoints`")
        connection.executeSQL("DELETE FROM `sync-overviews`")
    }
}

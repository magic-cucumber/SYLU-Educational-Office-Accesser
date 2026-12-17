package top.kagg886.report

import co.touchlab.kermit.Severity
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import top.kagg886.backend.database.dao.AppLog
import top.kagg886.backend.database.dao.log
import top.kagg886.backend.database.databaseBuilder
import top.kagg886.sensitive.CrashReporterPrivacyTransformer
import top.kagg886.report.util.exportDatabase
import top.kagg886.util.delete
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Clock

class ReportFolderTest {
    @Test
    fun masksNetworkLogsBeforeWritingReportAndPreservesSource() = runBlocking {
        val root = Files.createTempDirectory("report-test").toString().toPath()
        val source = root.resolve("source.db")
        val target = root.resolve("app.db")
        val log = AppLog(
            tag = "HTTP user42",
            level = Severity.Info,
            message = "GET /?q=a%20b%2Bc\nform=a+b%2Bc",
            time = Clock.System.now(),
            stacktrace = "failure for user42: a b+c",
        )
        try {
            val db = databaseBuilder(source).build()
            try {
                db.appLogDao().insertAll(List(257) { log })
            } finally {
                db.close()
            }
            with(CrashReporterPrivacyTransformer) {
                addSensitiveWords("user42", "ReportFolderTest")
                addSensitiveWords("a b+c", "ReportFolderTest")
                addSensitiveWords("a%20b%2Bc", "ReportFolderTest")
                addSensitiveWords("a+b%2Bc", "ReportFolderTest")
                try {
                    exportDatabase(target, source)
                } finally {
                    removeSensitiveWords("user42", "ReportFolderTest")
                    removeSensitiveWords("a b+c", "ReportFolderTest")
                    removeSensitiveWords("a%20b%2Bc", "ReportFolderTest")
                    removeSensitiveWords("a+b%2Bc", "ReportFolderTest")
                }
            }
            val report = databaseBuilder(target).build()
            try {
                val rows = report.log().toList()
                assertEquals(257, rows.size)
                rows.forEach {
                    assertEquals("HTTP ******", it.tag)
                    assertEquals("GET /?q=*********\nform=*******", it.message)
                    assertEquals("failure for ******: *****", it.stacktrace)
                }
            } finally {
                report.close()
            }
            val original = databaseBuilder(source).build()
            try {
                assertEquals(log.message, original.log().toList().first().message)
            } finally {
                original.close()
            }
            val bytes = Files.readAllBytes(java.nio.file.Path.of(target.toString())).decodeToString()
            assertFalse(bytes.contains("user42"))
            assertFalse(bytes.contains("a%20b%2Bc"))
        } finally {
            root.delete()
        }
    }
}
